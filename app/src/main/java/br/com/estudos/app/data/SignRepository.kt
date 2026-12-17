package br.com.estudos.app.data

import android.content.Context
import androidx.room.withTransaction
import br.com.estudos.app.domain.signs.ClassCodes
import br.com.estudos.app.domain.signs.SignGraph
import br.com.estudos.app.domain.signs.SignMediaNaming
import br.com.estudos.app.domain.signs.SignMeaningRecord
import br.com.estudos.app.domain.signs.SignRecord
import br.com.estudos.app.domain.signs.SignRules
import br.com.estudos.app.domain.signs.SignType
import br.com.estudos.app.domain.signs.SignsFile
import br.com.estudos.app.domain.signs.SignsTxt
import br.com.estudos.app.domain.signs.TextNorm
import br.com.estudos.app.files.MediaFiles
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

/** Foto/vídeo de um sinal em edição (já copiado para o armazenamento do app, mas talvez ainda não salvo). */
data class DraftSignMedia(
    val id: String,
    val fileName: String,
    val originalName: String,
    val type: String,
    val isNew: Boolean
)

data class DraftMeaning(
    val id: String,
    val title: String,
    val definition: String,
    val examples: List<String>,
    val classCodes: List<Int>,
    val notes: String
)

/** Erro de validação com mensagem pronta para o usuário. */
class SignValidationException(message: String) : Exception(message)

enum class ImportAction(val label: String) {
    NEW("Importar como novo"),
    IGNORE("Ignorar"),
    MERGE("Mesclar"),
    REPLACE("Substituir")
}

class ImportMediaSource(
    val exportName: String,
    val type: String,
    val extension: String,
    val sha256: String?,
    val open: () -> InputStream
)

class ImportDecision(
    val record: SignRecord,
    val action: ImportAction,
    val existingId: String?,
    val media: List<ImportMediaSource>
)

data class SignImportResult(
    val added: Int,
    val merged: Int,
    val replaced: Int,
    val ignored: Int,
    val mediaAdded: Int,
    val warnings: List<String>
) {
    fun message(): String {
        val parts = mutableListOf<String>()
        if (added > 0) parts.add(plural(added, "sinal novo", "sinais novos"))
        if (merged > 0) parts.add(plural(merged, "mesclado", "mesclados"))
        if (replaced > 0) parts.add(plural(replaced, "substituído", "substituídos"))
        if (ignored > 0) parts.add(plural(ignored, "ignorado", "ignorados"))
        if (mediaAdded > 0) parts.add(plural(mediaAdded, "mídia copiada", "mídias copiadas"))
        return if (parts.isEmpty()) "Nada foi alterado." else parts.joinToString(", ") + "."
    }
}

class PreviewItem(
    val record: SignRecord,
    val duplicateById: SignRef?,
    val duplicateByName: SignRef?,
    val unresolved: List<String>,
    val defaultAction: ImportAction
)

class SignImportPreview(val file: SignsFile, val items: List<PreviewItem>)

class ExportedSignMedia(val dirKey: String, val entryName: String, val file: File)

class ExportedSigns(val text: String, val count: Int, val media: List<ExportedSignMedia>)

class SignRepository(private val db: AppDatabase, private val appContext: Context) {
    private val signs = db.signDao()
    private val folders = db.folderDao()

    // ------------------------------------------------------------------ observação / leitura
    fun observeSigns(folderId: String): Flow<List<SignEntity>> = signs.observeSigns(folderId)
    fun observeMedia(folderId: String): Flow<List<SignMediaEntity>> = signs.observeMedia(folderId)
    fun observeMeanings(folderId: String): Flow<List<SignMeaningEntity>> = signs.observeMeaningsByFolder(folderId)
    fun observeSign(id: String): Flow<SignEntity?> = signs.observeSign(id)
    fun observeAllSigns(): Flow<List<SignEntity>> = signs.observeAllSigns()
    fun observeMediaOfSign(id: String): Flow<List<SignMediaEntity>> = signs.observeMediaOfSign(id)
    fun observeMeaningsOfSign(id: String): Flow<List<SignMeaningEntity>> = signs.observeMeaningsOfSign(id)

    /** Quantos acertos cada sinal teve no período do nível (30 dias). */
    fun observePracticeCounts(folderId: String): Flow<List<PracticeCount>> =
        signs.observePracticeCounts(folderId, System.currentTimeMillis() - SignRules.LEVEL_PERIOD_MS)

    suspend fun getSigns(folderId: String): List<SignEntity> = signs.getSigns(folderId)
    suspend fun getSign(id: String): SignEntity? = signs.getSign(id)
    suspend fun getMedia(folderId: String): List<SignMediaEntity> = signs.getMedia(folderId)
    suspend fun getMediaOfSign(signId: String): List<SignMediaEntity> = signs.getMediaOfSign(signId)
    suspend fun getMeaningsOfSign(signId: String): List<SignMeaningEntity> = signs.getMeaningsOfSign(signId)
    suspend fun getAllRefs(): List<SignRef> = signs.getAllRefs()
    suspend fun getAllSigns(): List<SignEntity> = signs.observeAllSigns().first()
    suspend fun getAllMedia(): List<SignMediaEntity> = signs.getAllMedia()
    suspend fun getAllMeanings(): List<SignMeaningEntity> = signs.getAllMeanings()
    suspend fun getMeaningsOfFolder(folderId: String): List<SignMeaningEntity> = signs.getMeaningsByFolder(folderId)

    /** Guarda o resumo de uma prática concluída (histórico local). */
    suspend fun recordSession(area: String, title: String, total: Int, correct: Int) {
        db.historyDao().insert(
            PracticeSessionEntity(
                UUID.randomUUID().toString(), area, title, System.currentTimeMillis(),
                total, correct, (total - correct).coerceAtLeast(0)
            )
        )
    }

    suspend fun getRefs(ids: List<String>): List<SignRef> {
        val found = ids.distinct().chunked(500).flatMap { signs.getRefsByIds(it) }.associateBy { it.id }
        return ids.mapNotNull { found[it] } // mantém a ordem pedida e ignora o que não existe mais
    }

    /** Sinais que usam este como componente (em qualquer pasta). */
    suspend fun dependentsOf(id: String): List<SignRef> =
        signs.getDependents("\"" + id + "\"").filter { it.id != id }

    suspend fun setOrganization(folderId: String, organization: String) {
        folders.setSignOrganization(folderId, organization)
    }

    // ------------------------------------------------------------------ salvar
    suspend fun saveSign(
        signId: String,
        folderId: String,
        isNew: Boolean,
        name: String,
        contextText: String,
        notes: String,
        type: String,
        componentIds: List<String>,
        meanings: List<DraftMeaning>,
        media: List<DraftSignMedia>,
        removed: List<DraftSignMedia>
    ) {
        if (name.isBlank()) throw SignValidationException("Digite o nome do sinal.")
        val components = componentIds.distinct()
        if (SignType.from(type) == SignType.COMPOUND) {
            if (components.isEmpty()) throw SignValidationException("Um sinal composto precisa de pelo menos um componente.")
            val existing = components.chunked(500).flatMap { signs.existingIds(it) }.toSet()
            val missing = components.filter { it !in existing }
            if (missing.isNotEmpty()) {
                throw SignValidationException("Um dos componentes não existe mais. Remova-o da lista e tente de novo.")
            }
            val map = signs.getComponentMaps().associate { it.id to it.componentIds }
            if (SignGraph.hasCycle(signId, components) { map[it].orEmpty() }) {
                throw SignValidationException("Esta composição cria um ciclo: o sinal não pode ser componente de si mesmo, direta ou indiretamente.")
            }
        }
        db.withTransaction {
            writeSign(signId, folderId, isNew, name, contextText, notes, type, components, meanings, media, removed)
        }
        removed.forEach { MediaFiles.deleteFile(appContext, signId, it.fileName) }
    }

    private suspend fun writeSign(
        signId: String,
        folderId: String,
        isNew: Boolean,
        name: String,
        contextText: String,
        notes: String,
        type: String,
        components: List<String>,
        meanings: List<DraftMeaning>,
        media: List<DraftSignMedia>,
        removed: List<DraftSignMedia>
    ) {
        val now = System.currentTimeMillis()
        val finalComponents = if (SignType.from(type) == SignType.COMPOUND) components else emptyList()
        if (isNew) {
            signs.insertSign(
                SignEntity(
                    id = signId, folderId = folderId, name = name.trim(), contextText = contextText.trim(), type = type,
                    componentIds = finalComponents, learned = false, learnedAt = null, lastPracticedAt = null,
                    createdAt = now, notes = notes.trim()
                )
            )
        } else {
            val existing = signs.getSign(signId) ?: throw IllegalStateException("Sinal não encontrado.")
            signs.updateSign(
                existing.copy(
                    name = name.trim(), contextText = contextText.trim(), type = type,
                    componentIds = finalComponents, notes = notes.trim()
                )
            )
        }
        signs.deleteMeaningsOfSign(signId)
        meanings.forEachIndexed { index, m ->
            signs.insertMeaning(
                SignMeaningEntity(
                    id = m.id, signId = signId, position = index, title = m.title.trim(), definition = m.definition.trim(),
                    examples = m.examples.map { it.trim() }.filter { it.isNotEmpty() },
                    classCodes = ClassCodes.format(m.classCodes), notes = m.notes.trim()
                )
            )
        }
        removed.forEach { signs.deleteMedia(it.id) }
        media.forEachIndexed { index, m ->
            if (m.isNew) {
                signs.insertMedia(SignMediaEntity(m.id, signId, m.type, m.fileName, m.originalName, index, now))
            } else {
                signs.setMediaPosition(m.id, index)
            }
        }
    }

    // ------------------------------------------------------------------ excluir / aprender / praticar
    suspend fun deleteSign(id: String) {
        db.withTransaction { removeSign(id) }
        MediaFiles.deleteExerciseDir(appContext, id)
    }

    private suspend fun removeSign(id: String) {
        // Tira este sinal da composição dos que o usam, em qualquer pasta (a confirmação já foi dada na tela).
        signs.getDependents("\"" + id + "\"").forEach { ref ->
            val other = signs.getSign(ref.id)
            if (other != null && id in other.componentIds) {
                signs.updateSign(other.copy(componentIds = other.componentIds.filter { it != id }))
            }
        }
        signs.deleteSign(id) // cascata remove mídias, significados e histórico
    }

    suspend fun setFavorite(id: String, favorite: Boolean) {
        signs.setFavorite(id, favorite)
    }

    suspend fun setLearned(id: String, learned: Boolean) {
        signs.setLearned(id, learned, if (learned) System.currentTimeMillis() else null)
    }

    /**
     * Registra uma resposta da prática. `correct` = acertou de primeira (só isso sobe a barra de nível).
     * Um sinal novo acertado de primeira passa a contar como aprendido.
     */
    suspend fun recordPractice(signId: String, correct: Boolean, markLearned: Boolean) {
        db.withTransaction { writePractice(signId, correct, markLearned) }
    }

    private suspend fun writePractice(signId: String, correct: Boolean, markLearned: Boolean) {
        val now = System.currentTimeMillis()
        val sign = signs.getSign(signId) ?: return
        signs.insertPractice(SignPracticeEntity(UUID.randomUUID().toString(), signId, now, correct))
        signs.setPracticed(signId, now)
        if (markLearned && correct && !sign.learned) signs.setLearned(signId, true, now)
    }

    // ------------------------------------------------------------------ exportação
    /** Monta o TXT (e a lista de mídias com os nomes do padrão) das pastas de sinais dadas. */
    suspend fun exportFolders(folderIds: List<String>, folderLabel: String): ExportedSigns {
        val records = mutableListOf<SignRecord>()
        val mediaOut = mutableListOf<ExportedSignMedia>()
        val folderNames = mutableMapOf<String, String>()
        for (folderId in folderIds) {
            folderNames[folderId] = folders.getById(folderId)?.name.orEmpty()
        }
        val allComponentIds = mutableSetOf<String>()
        val perFolder = folderIds.map { folderId ->
            val list = signs.getSigns(folderId)
                .sortedWith(compareBy({ TextNorm.normalize(it.name) }, { it.id }))
            val meanings = signs.getMeaningsByFolder(folderId).groupBy { it.signId }
            val media = signs.getMedia(folderId).groupBy { it.signId }
            list.forEach { allComponentIds.addAll(it.componentIds) }
            Triple(folderId, list, Pair(meanings, media))
        }
        val componentNames = getRefs(allComponentIds.toList()).associate { it.id to it.name }

        var number = 0
        for ((folderId, list, maps) in perFolder) {
            val (meaningsBySign, mediaBySign) = maps
            for (sign in list) {
                number++
                val allMedia = mediaBySign[sign.id].orEmpty()
                val names = SignMediaNaming.nameById(sign.name, allMedia)
                val ordered = SignMediaNaming.exportOrder(allMedia)
                val dirKey = dirKeyFor(sign)
                val existingFiles = ordered.filter { MediaFiles.file(appContext, sign.id, it.fileName).exists() }
                existingFiles.forEach { m ->
                    mediaOut.add(
                        ExportedSignMedia(dirKey, names[m.id].orEmpty(), MediaFiles.file(appContext, sign.id, m.fileName))
                    )
                }
                val meanings = meaningsBySign[sign.id].orEmpty().sortedBy { it.position }.map { m ->
                    SignMeaningRecord(m.title, m.definition, m.examples, ClassCodes.parse(m.classCodes).valid, m.notes)
                }
                val simple = SignType.from(sign.type) == SignType.SIMPLE
                records.add(
                    SignRecord(
                        number = number, line = 0, id = sign.id, name = sign.name,
                        mediaNames = existingFiles.map { names[it.id].orEmpty() },
                        simple = simple,
                        componentNames = sign.componentIds.mapNotNull { componentNames[it] },
                        componentIds = sign.componentIds,
                        classCodes = meanings.flatMap { it.classCodes }.distinct().sorted(),
                        meanings = meanings, notes = sign.notes, contextText = sign.contextText,
                        learned = sign.learned, folderName = folderNames[folderId].orEmpty(), problems = emptyList()
                    )
                )
            }
        }
        return ExportedSigns(SignsTxt.write(records, folderLabel), records.size, mediaOut)
    }

    private fun dirKeyFor(sign: SignEntity): String =
        br.com.estudos.app.domain.txt.PathNames.sanitize(sign.name, "sinal") + " [" + sign.id.take(8) + "]"

    /** Grafo de composição atual (id -> componentes), para avisar de ciclos antes de salvar. */
    suspend fun componentGraph(): Map<String, List<String>> =
        signs.getComponentMaps().associate { it.id to it.componentIds }

    /** Aplica a importação numa única transação; se falhar, nada muda e os arquivos copiados são apagados. */
    suspend fun importDecisions(folderId: String, decisions: List<ImportDecision>): SignImportResult {
        val created = mutableListOf<File>()
        try {
            return db.withTransaction { applyImport(folderId, decisions, created) }
        } catch (e: Exception) {
            created.forEach { it.delete() }
            throw e
        }
    }

    // ------------------------------------------------------------------ importação
    suspend fun previewImport(folderId: String, file: SignsFile): SignImportPreview {
        val inFolder = signs.getSigns(folderId)
        val byNameInFolder = inFolder.groupBy { TextNorm.normalize(it.name) }
        val ids = file.records.mapNotNull { it.id }
        val existingRefs = getRefs(ids).associateBy { it.id }
        val allRefs = signs.getAllRefs()
        val allById = allRefs.groupBy { TextNorm.normalize(it.name) }
        val idsInFile = ids.toSet()
        val namesInFile = file.records.map { TextNorm.normalize(it.name) }.toSet()
        val items = file.records.map { r ->
            val byId = r.id?.let { existingRefs[it] }
            val byName = if (byId != null) null else byNameInFolder[TextNorm.normalize(r.name)]?.firstOrNull { it.id != r.id }
                ?.let { s -> allRefs.firstOrNull { it.id == s.id } }
            val unresolved = if (r.simple) emptyList() else unresolvedComponents(r, idsInFile, namesInFile, allRefs, allById)
            PreviewItem(r, byId, byName, unresolved, if (byId != null) ImportAction.IGNORE else ImportAction.NEW)
        }
        return SignImportPreview(file, items)
    }

    private suspend fun unresolvedComponents(
        r: SignRecord,
        idsInFile: Set<String>,
        namesInFile: Set<String>,
        allRefs: List<SignRef>,
        byName: Map<String, List<SignRef>>
    ): List<String> {
        val dbIds = allRefs.map { it.id }.toSet()
        val missing = mutableListOf<String>()
        val count = maxOf(r.componentIds.size, r.componentNames.size)
        for (i in 0 until count) {
            val id = r.componentIds.getOrNull(i)
            val name = r.componentNames.getOrNull(i).orEmpty()
            val ok = (id != null && (id in idsInFile || id in dbIds)) ||
                (name.isNotBlank() && (TextNorm.normalize(name) in namesInFile || byName.containsKey(TextNorm.normalize(name))))
            if (!ok) missing.add(name.ifBlank { id.orEmpty() })
        }
        return missing
    }

    /**
     * Aplica as decisões. NÃO abre transação: o chamador envolve tudo em `db.withTransaction` e,
     * em caso de erro, apaga os arquivos listados em [created] (reversão dos arquivos copiados).
     */
    suspend fun applyImport(folderId: String, decisions: List<ImportDecision>, created: MutableList<File>): SignImportResult {
        val warnings = mutableListOf<String>()
        val now = System.currentTimeMillis()
        var added = 0
        var merged = 0
        var replaced = 0
        var ignored = 0
        var mediaAdded = 0
        val idMap = mutableMapOf<String, String>()      // id do arquivo -> id real
        val nameMap = mutableMapOf<String, String>()    // nome normalizado -> id real (primeiro do lote)
        val needComponents = mutableListOf<Triple<ImportDecision, String, Boolean>>() // decisão, id real, substitui?
        var position = 0

        for (d in decisions) {
            val r = d.record
            when (d.action) {
                ImportAction.IGNORE -> {
                    ignored++
                    val target = d.existingId
                    if (r.id != null && target != null) idMap[r.id] = target
                }
                ImportAction.NEW -> {
                    val newId = UUID.randomUUID().toString()
                    signs.insertSign(
                        SignEntity(
                            id = newId, folderId = folderId, name = r.name, contextText = r.contextText,
                            type = if (r.simple) SignType.SIMPLE.name else SignType.COMPOUND.name,
                            componentIds = emptyList(), learned = r.learned,
                            learnedAt = if (r.learned) now else null, lastPracticedAt = null,
                            createdAt = now + position, notes = r.notes
                        )
                    )
                    position++
                    insertMeanings(newId, r.meanings)
                    mediaAdded += copyMedia(newId, d.media, 0, created, warnings, now)
                    if (r.id != null) idMap[r.id] = newId
                    nameMap.putIfAbsent(TextNorm.normalize(r.name), newId)
                    added++
                    if (!r.simple) needComponents.add(Triple(d, newId, true))
                }
                ImportAction.MERGE, ImportAction.REPLACE -> {
                    val existing = d.existingId?.let { signs.getSign(it) }
                    if (existing == null) {
                        warnings.add("\"${r.name}\": o sinal de destino não existe mais; ignorado.")
                        ignored++
                    } else {
                        if (d.action == ImportAction.REPLACE) {
                            signs.updateSign(
                                existing.copy(
                                    name = r.name, contextText = r.contextText, notes = r.notes,
                                    type = if (r.simple) SignType.SIMPLE.name else SignType.COMPOUND.name,
                                    componentIds = if (r.simple) emptyList() else existing.componentIds
                                )
                            )
                            signs.deleteMeaningsOfSign(existing.id)
                            insertMeanings(existing.id, r.meanings)
                            if (d.media.isNotEmpty()) {
                                signs.getMediaOfSign(existing.id).forEach {
                                    signs.deleteMedia(it.id)
                                    MediaFiles.deleteFile(appContext, existing.id, it.fileName)
                                }
                                mediaAdded += copyMedia(existing.id, d.media, 0, created, warnings, now)
                            }
                            replaced++
                            if (!r.simple) needComponents.add(Triple(d, existing.id, true))
                        } else {
                            mergeInto(existing, r)
                            val startPos = signs.getMediaOfSign(existing.id).size
                            mediaAdded += copyMedia(existing.id, d.media, startPos, created, warnings, now)
                            merged++
                            if (!r.simple && existing.componentIds.isEmpty()) needComponents.add(Triple(d, existing.id, false))
                        }
                        if (r.id != null) idMap[r.id] = existing.id
                        nameMap.putIfAbsent(TextNorm.normalize(r.name), existing.id)
                    }
                }
            }
        }

        // Segunda passada: componentes (precisam que todos os sinais do lote já existam).
        if (needComponents.isNotEmpty()) {
            val allRefs = signs.getAllRefs()
            val refsByName = allRefs.groupBy { TextNorm.normalize(it.name) }
            val dbIds = allRefs.map { it.id }.toSet()
            val graph = signs.getComponentMaps().associate { it.id to it.componentIds }.toMutableMap()
            for ((d, realId, _) in needComponents) {
                val r = d.record
                val resolved = mutableListOf<String>()
                val count = maxOf(r.componentIds.size, r.componentNames.size)
                for (i in 0 until count) {
                    val fileId = r.componentIds.getOrNull(i)
                    val name = r.componentNames.getOrNull(i).orEmpty()
                    val target = (fileId?.let { idMap[it] })
                        ?: fileId?.takeIf { it in dbIds }
                        ?: nameMap[TextNorm.normalize(name)]
                        ?: refsByName[TextNorm.normalize(name)]?.let { list ->
                            (list.firstOrNull { it.folderId == folderId } ?: list.firstOrNull())?.id
                        }
                    if (target == null) {
                        warnings.add("\"${r.name}\": componente \"${name.ifBlank { fileId.orEmpty() }}\" não encontrado.")
                    } else if (target != realId && target !in resolved) {
                        resolved.add(target)
                    }
                }
                // Evita ciclos entre os componentes recém-resolvidos.
                val safe = mutableListOf<String>()
                for (c in resolved) {
                    val candidate = safe + c
                    if (SignGraph.hasCycle(realId, candidate) { graph[it].orEmpty() }) {
                        warnings.add("\"${r.name}\": o componente da composição criaria um ciclo e foi ignorado.")
                    } else {
                        safe.add(c)
                    }
                }
                val sign = signs.getSign(realId) ?: continue
                if (safe.isEmpty()) {
                    warnings.add("\"${r.name}\": sem componentes válidos; foi salvo como sinal simples.")
                    signs.updateSign(sign.copy(type = SignType.SIMPLE.name, componentIds = emptyList()))
                    graph[realId] = emptyList()
                } else {
                    signs.updateSign(sign.copy(type = SignType.COMPOUND.name, componentIds = safe))
                    graph[realId] = safe
                }
            }
        }
        return SignImportResult(added, merged, replaced, ignored, mediaAdded, warnings)
    }

    private suspend fun insertMeanings(signId: String, meanings: List<SignMeaningRecord>) {
        meanings.forEachIndexed { index, m ->
            signs.insertMeaning(
                SignMeaningEntity(
                    UUID.randomUUID().toString(), signId, index, m.title, m.definition, m.examples,
                    ClassCodes.format(m.classCodes), m.notes
                )
            )
        }
    }

    private suspend fun mergeInto(existing: SignEntity, r: SignRecord) {
        val updated = existing.copy(
            notes = existing.notes.ifBlank { r.notes },
            contextText = existing.contextText.ifBlank { r.contextText }
        )
        if (updated != existing) signs.updateSign(updated)
        val current = signs.getMeaningsOfSign(existing.id).toMutableList()
        for (incoming in r.meanings) {
            val key = TextNorm.normalize(incoming.title)
            val index = if (key.isEmpty()) -1 else current.indexOfFirst { TextNorm.normalize(it.title) == key }
            if (index >= 0) {
                val cur = current[index]
                val codes = ClassCodes.format(ClassCodes.parse(cur.classCodes).valid + incoming.classCodes)
                val examples = cur.examples + incoming.examples.filter { e -> cur.examples.none { it.trim() == e.trim() } }
                current[index] = cur.copy(
                    definition = cur.definition.ifBlank { incoming.definition },
                    examples = examples, classCodes = codes, notes = cur.notes.ifBlank { incoming.notes }
                )
            } else {
                val duplicate = current.any {
                    TextNorm.normalize(it.title) == key && TextNorm.normalize(it.definition) == TextNorm.normalize(incoming.definition)
                }
                if (!duplicate) {
                    current.add(
                        SignMeaningEntity(
                            UUID.randomUUID().toString(), existing.id, current.size, incoming.title, incoming.definition,
                            incoming.examples, ClassCodes.format(incoming.classCodes), incoming.notes
                        )
                    )
                }
            }
        }
        signs.deleteMeaningsOfSign(existing.id)
        current.forEachIndexed { i, m -> signs.insertMeaning(m.copy(position = i)) }
    }

    private suspend fun copyMedia(
        signId: String,
        sources: List<ImportMediaSource>,
        startPosition: Int,
        created: MutableList<File>,
        warnings: MutableList<String>,
        now: Long
    ): Int {
        var count = 0
        for (src in sources) {
            val fileName = UUID.randomUUID().toString() + "." + src.extension.ifEmpty { "bin" }
            val target = MediaFiles.file(appContext, signId, fileName)
            target.parentFile?.mkdirs()
            created.add(target)
            val digest = MessageDigest.getInstance("SHA-256")
            try {
                src.open().use { input ->
                    target.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            digest.update(buffer, 0, n)
                            out.write(buffer, 0, n)
                        }
                    }
                }
            } catch (e: Exception) {
                target.delete()
                warnings.add("Não foi possível copiar a mídia \"${src.exportName}\".")
                continue
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (src.sha256 != null && !src.sha256.equals(actual, ignoreCase = true)) {
                target.delete()
                warnings.add("A mídia \"${src.exportName}\" está corrompida (verificação de integridade falhou) e foi ignorada.")
                continue
            }
            signs.insertMedia(
                SignMediaEntity(UUID.randomUUID().toString(), signId, src.type, fileName, src.exportName, startPosition + count, now)
            )
            count++
        }
        return count
    }
}
