package br.com.estudos.app.data

import android.content.Context
import androidx.room.withTransaction
import br.com.estudos.app.domain.video.YouTubeRef
import br.com.estudos.app.domain.grammar.Difficulty
import br.com.estudos.app.domain.grammar.GMaterial
import br.com.estudos.app.domain.grammar.GModeData
import br.com.estudos.app.domain.grammar.GQuestion
import br.com.estudos.app.domain.grammar.GSet
import br.com.estudos.app.domain.grammar.GrammarFile
import br.com.estudos.app.domain.grammar.GrammarModeKey
import br.com.estudos.app.domain.grammar.GrammarTxt
import br.com.estudos.app.domain.grammar.GrammarValidation
import br.com.estudos.app.domain.grammar.MaterialType
import br.com.estudos.app.domain.grammar.PoolQuestion
import br.com.estudos.app.domain.signs.TextNorm
import kotlinx.coroutines.flow.Flow
import java.util.UUID

enum class GrammarImportPolicy(val label: String, val help: String) {
    ADD_NEW("Adicionar tudo como novo", "Nada existente é alterado; o conteúdo do arquivo entra com identificadores novos."),
    MERGE("Mesclar (pular o que já existe)", "Exercícios e materiais com o mesmo identificador não são importados de novo."),
    REPLACE("Substituir o conteúdo abrangido", "Apaga o material e os exercícios dos modos presentes no arquivo e coloca o conteúdo do arquivo no lugar.")
}

class GrammarImportPreview(
    val file: GrammarFile,
    val existingSetIds: Set<String>,
    val existingMaterialIds: Set<String>,
    /** Exercícios do arquivo com o mesmo nome e dificuldade de outro já existente (possível duplicata). */
    val possibleNameDuplicates: List<String>
)

data class GrammarImportResult(val materials: Int, val sets: Int, val questions: Int, val skipped: Int) {
    fun message(): String {
        val parts = mutableListOf<String>()
        parts.add(plural(materials, "bloco de material", "blocos de material"))
        parts.add(plural(sets, "exercício-base", "exercícios-base"))
        parts.add(plural(questions, "questão", "questões"))
        val base = "Importados: " + parts.joinToString(", ") + "."
        return if (skipped > 0) "$base ${plural(skipped, "item já existente foi pulado", "itens já existentes foram pulados")}." else base
    }
}

class GrammarExport(val text: String, val thumbs: List<Pair<String, String>>)

class GrammarRepository(private val db: AppDatabase, private val appContext: Context? = null) {

    /** Guarda o resumo de uma prática concluída (histórico local). */
    suspend fun recordSession(area: String, title: String, total: Int, correct: Int) {
        db.historyDao().insert(
            PracticeSessionEntity(
                java.util.UUID.randomUUID().toString(), area, title, System.currentTimeMillis(),
                total, correct, (total - correct).coerceAtLeast(0)
            )
        )
    }

    private val g = db.grammarDao()
    private val folders = db.folderDao()

    // ------------------------------------------------------------------ modos
    fun observeModeStats(folderId: String): Flow<List<ModeStats>> = g.observeModeStats(folderId)

    /** Garante que a pasta tenha os dois modos (básico e espacial). */
    suspend fun ensureModes(folderId: String) {
        val now = System.currentTimeMillis()
        for (key in listOf(GrammarModeKey.BASIC, GrammarModeKey.SPACE)) {
            if (g.getMode(folderId, key) == null) {
                g.insertMode(GrammarModeEntity(UUID.randomUUID().toString(), folderId, key, now))
            }
        }
    }

    suspend fun modeId(folderId: String, key: String): String? {
        db.withTransaction { ensureModes(folderId) }
        return g.getMode(folderId, key)?.id
    }

    suspend fun folderName(folderId: String): String = folders.getById(folderId)?.name.orEmpty()

    // ------------------------------------------------------------------ material
    fun observeMaterials(modeId: String): Flow<List<GrammarMaterialEntity>> = g.observeMaterials(modeId)

    suspend fun saveMaterial(modeId: String, id: String?, type: String, title: String, content: String, url: String) {
        val now = System.currentTimeMillis()
        if (id == null) {
            g.insertMaterial(
                GrammarMaterialEntity(
                    UUID.randomUUID().toString(), modeId, type, title.trim(), content.trim(), url.trim(),
                    g.maxMaterialPosition(modeId) + 1, now, now
                )
            )
        } else {
            val existing = g.getMaterials(modeId).firstOrNull { it.id == id } ?: return
            g.updateMaterial(
                existing.copy(type = type, title = title.trim(), content = content.trim(), url = url.trim(), updatedAt = now)
            )
        }
    }

    /** Vídeo do YouTube no material: guarda título, miniatura (nome do arquivo) e se o título foi digitado. */
    suspend fun saveVideoMaterial(modeId: String, id: String?, ref: YouTubeRef, title: String, titleManual: Boolean, thumbFile: String?): String {
        val now = System.currentTimeMillis()
        if (id == null) {
            val newId = UUID.randomUUID().toString()
            g.insertMaterial(
                GrammarMaterialEntity(
                    newId, modeId, "VIDEO", title.trim(), "", ref.canonicalUrl, g.maxMaterialPosition(modeId) + 1, now, now,
                    ref.id, thumbFile.orEmpty(), titleManual, false
                )
            )
            return newId
        }
        val existing = g.getMaterial(id) ?: throw IllegalStateException("Bloco não encontrado.")
        val old = existing.thumbFile
        g.updateMaterial(
            existing.copy(
                title = title.trim(), titleManual = titleManual, thumbFile = thumbFile ?: existing.thumbFile,
                updatedAt = now
            )
        )
        if (thumbFile != null && thumbFile != old) appContext?.let { ThumbCleaner.deleteIfOrphan(it, db, old) }
        return id
    }

    suspend fun getMaterial(id: String): GrammarMaterialEntity? = g.getMaterial(id)

    suspend fun setMaterialFavorite(id: String, favorite: Boolean) = g.setMaterialFavorite(id, favorite)

    suspend fun deleteMaterial(id: String) {
        val existing = g.getMaterial(id)
        g.deleteMaterial(id)
        if (existing != null) appContext?.let { ThumbCleaner.deleteIfOrphan(it, db, existing.thumbFile) }
    }

    suspend fun moveMaterial(modeId: String, id: String, delta: Int) {
        db.withTransaction {
            val list = g.getMaterials(modeId).toMutableList()
            if (swap(list, list.indexOfFirst { it.id == id }, delta)) {
                list.forEachIndexed { i, m -> g.setMaterialPosition(m.id, i) }
            }
        }
    }

    // ------------------------------------------------------------------ exercícios-base
    fun observeSets(modeId: String): Flow<List<GrammarSetWithCount>> = g.observeSetsWithCount(modeId)
    fun observeSet(id: String): Flow<GrammarSetEntity?> = g.observeSet(id)
    suspend fun getSet(id: String): GrammarSetEntity? = g.getSet(id)
    suspend fun getMode(id: String): GrammarModeEntity? = g.getModeById(id)

    /** Cria o exercício-base; se houver quantidade-alvo, já cria essa quantidade de rascunhos. */
    suspend fun createSet(
        modeId: String,
        modeKey: String,
        name: String,
        difficulty: String,
        shuffle: Boolean,
        targetCount: Int?
    ): String {
        val id = UUID.randomUUID().toString()
        db.withTransaction {
            val now = System.currentTimeMillis()
            g.insertSet(
                GrammarSetEntity(id, modeId, name.trim(), difficulty, g.maxSetPosition(modeId) + 1, shuffle, targetCount, now, now)
            )
            val n = (targetCount ?: 0).coerceIn(0, 200)
            if (n > 0) {
                g.insertQuestions(
                    List(n) { i ->
                        GQuestion.empty(UUID.randomUUID().toString(), i, modeKey == GrammarModeKey.SPACE).toEntity(id, now, now)
                    }
                )
            }
        }
        return id
    }

    suspend fun updateSet(id: String, name: String, difficulty: String, shuffle: Boolean, targetCount: Int?) {
        val existing = g.getSet(id) ?: return
        g.updateSet(
            existing.copy(
                name = name.trim(), difficulty = difficulty, shuffleQuestions = shuffle,
                targetCount = targetCount, updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteSet(id: String) = g.deleteSet(id)

    suspend fun moveSet(modeId: String, id: String, delta: Int) {
        db.withTransaction {
            val list = g.getSets(modeId).toMutableList()
            if (swap(list, list.indexOfFirst { it.id == id }, delta)) {
                list.forEachIndexed { i, s -> g.setSetPosition(s.id, i) }
            }
        }
    }

    // ------------------------------------------------------------------ questões
    fun observeQuestions(setId: String): Flow<List<GrammarQuestionEntity>> = g.observeQuestions(setId)
    fun observeQuestionsOfMode(modeId: String): Flow<List<GrammarQuestionEntity>> = g.observeQuestionsOfMode(modeId)
    suspend fun getQuestion(id: String): GQuestion? = g.getQuestion(id)?.let { GQuestion.fromEntity(it) }

    suspend fun saveQuestion(setId: String, q: GQuestion, isNew: Boolean) {
        db.withTransaction {
            val now = System.currentTimeMillis()
            if (isNew) {
                g.insertQuestion(q.toEntity(setId, now, now, g.maxQuestionPosition(setId) + 1))
            } else {
                val existing = g.getQuestion(q.id) ?: throw IllegalStateException("Questão não encontrada.")
                g.updateQuestion(q.toEntity(setId, existing.createdAt, now, existing.position))
            }
        }
    }

    suspend fun addDraftQuestion(setId: String, modeKey: String): String {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        g.insertQuestion(
            GQuestion.empty(id, 0, modeKey == GrammarModeKey.SPACE).toEntity(setId, now, now, g.maxQuestionPosition(setId) + 1)
        )
        return id
    }

    suspend fun deleteQuestion(id: String) = g.deleteQuestion(id)

    suspend fun moveQuestion(setId: String, id: String, delta: Int) {
        db.withTransaction {
            val list = g.getQuestions(setId).toMutableList()
            if (swap(list, list.indexOfFirst { it.id == id }, delta)) {
                list.forEachIndexed { i, q -> g.setQuestionPosition(q.id, i) }
            }
        }
    }

    private fun <T> swap(list: MutableList<T>, index: Int, delta: Int): Boolean {
        val other = index + delta
        if (index < 0 || other !in list.indices) return false
        java.util.Collections.swap(list, index, other)
        return true
    }

    // ------------------------------------------------------------------ prática
    /** Somente questões COMPLETAS entram na prática; rascunhos nunca aparecem. */
    suspend fun poolOfMode(modeId: String): List<PoolQuestion> {
        val mode = g.getModeById(modeId) ?: return emptyList()
        val sets = g.getSets(modeId).associateBy { it.id }
        return g.getQuestionsOfMode(modeId).mapNotNull { e ->
            val set = sets[e.setId] ?: return@mapNotNull null
            val q = GQuestion.fromEntity(e)
            if (GrammarValidation.isComplete(q, mode.modeKey)) PoolQuestion(q, set.name, set.difficulty) else null
        }
    }

    suspend fun poolOfSet(setId: String): List<PoolQuestion> {
        val set = g.getSet(setId) ?: return emptyList()
        val mode = g.getModeById(set.modeId) ?: return emptyList()
        return g.getQuestions(setId).mapNotNull { e ->
            val q = GQuestion.fromEntity(e)
            if (GrammarValidation.isComplete(q, mode.modeKey)) PoolQuestion(q, set.name, set.difficulty) else null
        }
    }

    // ------------------------------------------------------------------ exportação
    suspend fun buildModeData(folderId: String, key: String, withThumbNames: Boolean = false, thumbs: MutableList<Pair<String, String>>? = null): GModeData? {
        val mode = g.getMode(folderId, key) ?: return null
        val materials = g.getMaterials(mode.id).map {
            val entry = if (withThumbNames && it.thumbFile.isNotEmpty()) it.id + ".jpg" else ""
            if (entry.isNotEmpty()) thumbs?.add(entry to it.thumbFile)
            GMaterial(it.id, it.type, it.title, it.content, it.url, it.videoId, entry, it.titleManual, it.favorite)
        }
        val questions = g.getQuestionsOfMode(mode.id).groupBy { it.setId }
        val sets = g.getSets(mode.id).map { s ->
            GSet(
                s.id, s.name, s.difficulty, s.shuffleQuestions, s.targetCount,
                questions[s.id].orEmpty().map { GQuestion.fromEntity(it) }
            )
        }
        return GModeData(key, materials, sets)
    }

    /** Texto TXT da pasta inteira (os dois modos) ou de um modo só. */
    suspend fun exportTxt(folderId: String, onlyMode: String?): String = exportWithThumbs(folderId, onlyMode, false).text

    /** TXT + lista (nome no pacote, nome do arquivo no aparelho) das miniaturas dos vídeos. */
    suspend fun exportWithThumbs(folderId: String, onlyMode: String?, withThumbNames: Boolean = true): GrammarExport {
        val keys = if (onlyMode != null) listOf(onlyMode) else listOf(GrammarModeKey.BASIC, GrammarModeKey.SPACE)
        val thumbs = mutableListOf<Pair<String, String>>()
        val modes = keys.mapNotNull { buildModeData(folderId, it, withThumbNames, thumbs) }
        return GrammarExport(GrammarTxt.write(modes, onlyMode != null, folderName(folderId)), thumbs)
    }

    // ------------------------------------------------------------------ importação
    suspend fun previewImport(folderId: String, file: GrammarFile): GrammarImportPreview {
        val setIds = file.modes.flatMap { m -> m.sets.map { it.id } }
        val matIds = file.modes.flatMap { m -> m.materials.map { it.id } }
        val existingSets = setIds.chunked(500).flatMap { g.existingSetIds(it) }.toSet()
        val existingMats = matIds.chunked(500).flatMap { g.existingMaterialIds(it) }.toSet()
        val possible = mutableListOf<String>()
        for (m in file.modes) {
            val mode = g.getMode(folderId, m.key) ?: continue
            val current = g.getSets(mode.id)
            for (s in m.sets) {
                if (s.id in existingSets) continue
                val same = current.any { TextNorm.normalize(it.name) == TextNorm.normalize(s.name) && it.difficulty == s.difficulty }
                if (same) possible.add("${s.name} (${Difficulty.from(s.difficulty).label})")
            }
        }
        return GrammarImportPreview(file, existingSets, existingMats, possible)
    }

    suspend fun applyImport(folderId: String, file: GrammarFile, policy: GrammarImportPolicy): GrammarImportResult =
        db.withTransaction { insertParsed(folderId, file, policy) }

    /** Sem transação própria (usado também pela importação de ZIP). Sempre garante os modos antes. */
    suspend fun insertParsed(
        folderId: String,
        file: GrammarFile,
        policy: GrammarImportPolicy,
        thumbResolver: ((String) -> String?)? = null
    ): GrammarImportResult {
        ensureModes(folderId)
        var materials = 0
        var sets = 0
        var questions = 0
        var skipped = 0
        val now = System.currentTimeMillis()
        for (data in file.modes) {
            val mode = g.getMode(folderId, data.key) ?: continue
            if (policy == GrammarImportPolicy.REPLACE) {
                g.deleteMaterialsOfMode(mode.id)
                g.deleteSetsOfMode(mode.id)
            }
            val keepIds = policy == GrammarImportPolicy.MERGE
            val existingMats = if (keepIds) data.materials.map { it.id }.chunked(500).flatMap { g.existingMaterialIds(it) }.toSet() else emptySet()
            val existingSets = if (keepIds) data.sets.map { it.id }.chunked(500).flatMap { g.existingSetIds(it) }.toSet() else emptySet()
            var matPos = g.maxMaterialPosition(mode.id) + 1
            for (m in data.materials) {
                if (m.id in existingMats) { skipped++; continue }
                g.insertMaterial(
                    GrammarMaterialEntity(
                        if (keepIds) m.id else UUID.randomUUID().toString(), mode.id, m.type, m.title, m.content, m.url,
                        matPos++, now, now, m.videoId,
                        if (m.thumb.isNotEmpty()) thumbResolver?.invoke(m.thumb).orEmpty() else "",
                        m.titleManual, m.favorite
                    )
                )
                materials++
            }
            var setPos = g.maxSetPosition(mode.id) + 1
            for (s in data.sets) {
                if (s.id in existingSets) { skipped++; continue }
                val setId = if (keepIds) s.id else UUID.randomUUID().toString()
                g.insertSet(GrammarSetEntity(setId, mode.id, s.name, s.difficulty, setPos++, s.shuffle, s.targetCount, now, now))
                val qIds = s.questions.map { it.id }
                val takenQ = if (keepIds) qIds.chunked(500).flatMap { g.existingQuestionIds(it) }.toSet() else emptySet()
                g.insertQuestions(
                    s.questions.mapIndexed { i, q ->
                        val id = if (keepIds && q.id !in takenQ) q.id else UUID.randomUUID().toString()
                        q.copy(id = id).toEntity(setId, now, now, i)
                    }
                )
                sets++
                questions += s.questions.size
            }
        }
        return GrammarImportResult(materials, sets, questions, skipped)
    }

    @Suppress("unused")
    fun typeLabel(type: String): String = MaterialType.from(type).label
}
