package br.com.estudos.app.data

import android.content.Context
import androidx.room.withTransaction
import br.com.estudos.app.domain.transfer.ImportPlan
import br.com.estudos.app.domain.transfer.PlannedFolder
import br.com.estudos.app.domain.lib.FixedAreas
import br.com.estudos.app.domain.rich.TheoryBlockData
import br.com.estudos.app.domain.signs.FolderKind
import br.com.estudos.app.files.ThumbStore
import br.com.estudos.app.transfer.ExportThumb
import br.com.estudos.app.transfer.ExportTheoryBlock
import br.com.estudos.app.domain.transfer.SignMediaMapper
import br.com.estudos.app.domain.txt.ParsedQuestion
import br.com.estudos.app.files.ImageStore
import br.com.estudos.app.files.MediaFiles
import br.com.estudos.app.files.StoredMedia
import br.com.estudos.app.transfer.ExportExercise
import br.com.estudos.app.transfer.ExportFolder
import br.com.estudos.app.transfer.ExportGrammarFolder
import br.com.estudos.app.transfer.ExportQuestion
import br.com.estudos.app.transfer.ExportSignFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipFile

sealed interface CoverChange {
    data object Keep : CoverChange
    data object Remove : CoverChange
    data class Replace(val file: String) : CoverChange
}

/** O que a importação de ZIP trouxe além dos exercícios. */
class PlanImportResult {
    val warnings = mutableListOf<String>()
    var signs = 0
    var signMedia = 0
    var grammarSets = 0
    var grammarQuestions = 0
    var theoryBlocks = 0
}

data class FolderTarget(val id: String, val name: String, val depth: Int)

data class PlayQuestion(val question: QuestionEntity, val media: List<MediaEntity>)
data class PlayContent(val exercise: ExerciseEntity, val questions: List<PlayQuestion>)

fun plural(n: Int, one: String, many: String): String = if (n == 1) "$n $one" else "$n $many"

data class DeletionSummary(
    val folders: Int,
    val exercises: Int,
    val questions: Int,
    val signs: Int = 0,
    val grammarSets: Int = 0,
    val grammarQuestions: Int = 0,
    val theoryBlocks: Int = 0
) {
    /** Texto do que será removido junto, ou null se não há conteúdo. */
    fun contents(): String? {
        val parts = mutableListOf<String>()
        if (folders > 0) parts.add(plural(folders, "pasta", "pastas"))
        if (exercises > 0) parts.add(plural(exercises, "exercício", "exercícios"))
        if (questions > 0) parts.add(plural(questions, "questão", "questões"))
        if (signs > 0) parts.add(plural(signs, "sinal", "sinais"))
        if (grammarSets > 0) parts.add(plural(grammarSets, "exercício-base de gramática", "exercícios-base de gramática"))
        if (grammarQuestions > 0) parts.add(plural(grammarQuestions, "questão de gramática", "questões de gramática"))
        if (theoryBlocks > 0) parts.add(plural(theoryBlocks, "texto ou vídeo", "textos e vídeos"))
        return if (parts.isEmpty()) null else parts.joinToString(", ")
    }

    fun message(name: String): String {
        val c = contents()
        return if (c == null) {
            "“$name” será removido permanentemente. Essa ação não pode ser desfeita."
        } else {
            "“$name” será removido permanentemente, junto com: $c. Essa ação não pode ser desfeita."
        }
    }
}

class StudyRepository(private val db: AppDatabase, private val appContext: Context) {

    /** Guarda o resumo de uma prática concluída (histórico local). */
    suspend fun recordSession(area: String, title: String, total: Int, correct: Int) {
        db.historyDao().insert(
            PracticeSessionEntity(
                java.util.UUID.randomUUID().toString(), area, title, System.currentTimeMillis(),
                total, correct, (total - correct).coerceAtLeast(0)
            )
        )
    }

    private val courses = db.courseDao()
    private val folders = db.folderDao()
    private val exercises = db.exerciseDao()
    private val questions = db.questionDao()
    private val media = db.mediaDao()
    private val signs = db.signDao()
    private val grammar = db.grammarDao()
    private val theory = db.theoryDao()
    private val signRepo = SignRepository(db, appContext)
    private val grammarRepo = GrammarRepository(db, appContext)

    // ------------------------------------------------------------ observação
    fun observeCourses(): Flow<List<CourseEntity>> = courses.observeAll()
    fun observeCourse(id: String): Flow<CourseEntity?> = courses.observeById(id)
    fun observeFolder(id: String): Flow<FolderEntity?> = folders.observeById(id)
    suspend fun getFolder(id: String): FolderEntity? = folders.getById(id)
    fun observeSubfolders(courseId: String, parentId: String?): Flow<List<FolderEntity>> =
        folders.observeChildren(courseId, parentId)

    fun observeExercises(courseId: String, folderId: String?): Flow<List<ExerciseWithCount>> =
        exercises.observeWithCount(courseId, folderId)

    fun observeExercise(id: String): Flow<ExerciseEntity?> = exercises.observeById(id)
    fun observeQuestions(exerciseId: String): Flow<List<QuestionEntity>> = questions.observeByExercise(exerciseId)
    fun observeMedia(exerciseId: String): Flow<List<MediaEntity>> = media.observeByExercise(exerciseId)

    // ---------------------------------------------------------------- capas
    private fun applyCover(old: String?, change: CoverChange): String? = when (change) {
        is CoverChange.Keep -> old
        is CoverChange.Remove -> {
            ImageStore.deleteFile(appContext, old)
            null
        }
        is CoverChange.Replace -> {
            if (old != change.file) ImageStore.deleteFile(appContext, old)
            change.file
        }
    }

    private fun <T> swapInPlace(list: MutableList<T>, index: Int, delta: Int): Boolean {
        val other = index + delta
        if (index < 0 || other !in list.indices) return false
        java.util.Collections.swap(list, index, other)
        return true
    }

    // --------------------------------------------------------------- cursos
    suspend fun createCourse(name: String, cover: String?) {
        throw IllegalStateException("O Lib tem só as áreas Sinais, Gramática e Teoria; não é possível criar outras.")
        val position = courses.maxPosition() + 1
        courses.insert(
            CourseEntity(UUID.randomUUID().toString(), name.trim(), cover, position, System.currentTimeMillis())
        )
    }

    suspend fun updateCourse(id: String, name: String, change: CoverChange) {
        if (FixedAreas.isFixedCourse(id)) throw IllegalStateException("As áreas fixas não podem ser alteradas.")
        val course = courses.getById(id) ?: return
        courses.update(course.copy(name = name.trim(), cover = applyCover(course.cover, change)))
    }

    suspend fun moveCourse(id: String, delta: Int) {
        db.withTransaction { swapCourse(id, delta) }
    }

    private suspend fun swapCourse(id: String, delta: Int) {
        val list = courses.getAll().toMutableList()
        if (swapInPlace(list, list.indexOfFirst { it.id == id }, delta)) {
            list.forEachIndexed { index, c -> courses.setPosition(c.id, index) }
        }
    }

    suspend fun courseDeletionSummary(id: String): DeletionSummary {
        val allFolders = folders.getAllByCourse(id)
        val allExercises = exercises.getAllByCourse(id)
        val count = allExercises.map { it.id }.chunked(500).sumOf { questions.countByExerciseIds(it) }
        val signCount = allFolders.map { it.id }.chunked(500).sumOf { signs.countByFolders(it) }
        val ids = allFolders.map { it.id }
        val gSets = ids.chunked(500).sumOf { grammar.countSetsByFolders(it) }
        val gQuestions = ids.chunked(500).sumOf { grammar.countQuestionsByFolders(it) }
        return DeletionSummary(allFolders.size, allExercises.size, count, signCount, gSets, gQuestions)
    }

    suspend fun deleteCourse(id: String) {
        if (FixedAreas.isFixedCourse(id)) throw IllegalStateException("As áreas fixas não podem ser excluídas.")
        val course = courses.getById(id) ?: return
        val covers = mutableListOf<String?>()
        covers.add(course.cover)
        covers.addAll(folders.getAllByCourse(id).map { it.cover })
        val courseExercises = exercises.getAllByCourse(id)
        covers.addAll(courseExercises.map { it.cover })
        val signIds = signIdsOf(folders.getAllByCourse(id).map { it.id })
        courses.delete(id) // cascata remove pastas, exercícios, questões, sinais e registros de mídia
        signIds.forEach { MediaFiles.deleteExerciseDir(appContext, it) }
        covers.forEach { ImageStore.deleteFile(appContext, it) }
        courseExercises.forEach { MediaFiles.deleteExerciseDir(appContext, it.id) }
    }

    // --------------------------------------------------------------- pastas
    /** IDs dos sinais cadastrados nas pastas dadas (para apagar os arquivos de mídia deles). */
    private suspend fun signIdsOf(folderIds: Collection<String>): List<String> =
        folderIds.toList().chunked(500).flatMap { signs.idsByFolders(it) }

    suspend fun createFolder(
        courseId: String,
        parentId: String?,
        name: String,
        cover: String?,
        kind: String = FolderKind.NORMAL
    ) {
        // Só a Teoria aceita novas pastas, e só pastas comuns.
        if (courseId != FixedAreas.THEORY_COURSE || kind != FolderKind.NORMAL) {
            throw IllegalStateException("Novas pastas só podem ser criadas dentro da Teoria.")
        }
        db.withTransaction { insertFolderRow(courseId, parentId, name, cover, kind) }
    }

    private suspend fun insertFolderRow(courseId: String, parentId: String?, name: String, cover: String?, kind: String) {
        val position = folders.maxPosition(courseId, parentId) + 1
        val id = UUID.randomUUID().toString()
        folders.insert(
            FolderEntity(
                id = id,
                courseId = courseId,
                parentId = parentId,
                name = name.trim(),
                cover = cover,
                position = position,
                createdAt = System.currentTimeMillis(),
                kind = kind
            )
        )
        if (kind == FolderKind.GRAMMAR) grammarRepo.ensureModes(id)
    }

    suspend fun updateFolder(id: String, name: String, change: CoverChange) {
        if (FixedAreas.isFixedFolder(id)) throw IllegalStateException("As áreas fixas não podem ser alteradas.")
        val folder = folders.getById(id) ?: return
        folders.update(folder.copy(name = name.trim(), cover = applyCover(folder.cover, change)))
    }

    suspend fun moveFolderPosition(id: String, delta: Int) {
        db.withTransaction { swapFolder(id, delta) }
    }

    private suspend fun swapFolder(id: String, delta: Int) {
        val folder = folders.getById(id) ?: return
        val siblings = folders.getChildren(folder.courseId, folder.parentId).toMutableList()
        if (swapInPlace(siblings, siblings.indexOfFirst { it.id == id }, delta)) {
            siblings.forEachIndexed { index, s -> folders.setPosition(s.id, index) }
        }
    }

    /** Move a pasta para outra pasta do MESMO curso (ou para a raiz, com null). */
    suspend fun moveFolderTo(id: String, newParentId: String?): Boolean =
        db.withTransaction { doMoveFolder(id, newParentId) }

    private suspend fun doMoveFolder(id: String, newParentId: String?): Boolean {
        if (FixedAreas.isFixedFolder(id)) return false
        val folder = folders.getById(id) ?: return false
        if (folder.parentId == newParentId) return true
        if (newParentId != null) {
            if (newParentId == id) return false
            val all = folders.getAllByCourse(folder.courseId)
            val target = all.firstOrNull { it.id == newParentId } ?: return false
            if (target.kind != FolderKind.NORMAL) return false
            if (descendantIds(all, id).contains(target.id)) return false
        }
        val position = folders.maxPosition(folder.courseId, newParentId) + 1
        folders.setParent(id, newParentId, position)
        return true
    }

    suspend fun folderTargets(courseId: String, excludeSubtreeOf: String?): List<FolderTarget> {
        val all = folders.getAllByCourse(courseId)
        val byParent = all.groupBy { it.parentId }
        val result = mutableListOf<FolderTarget>()
        fun walk(parent: String?, depth: Int) {
            for (f in byParent[parent].orEmpty()) {
                // Pastas de sinais não recebem outras pastas nem exercícios.
                if (f.id == excludeSubtreeOf || f.kind != FolderKind.NORMAL) continue
                result.add(FolderTarget(f.id, f.name, depth))
                walk(f.id, depth + 1)
            }
        }
        walk(null, 0)
        return result
    }

    suspend fun folderDeletionSummary(id: String): DeletionSummary {
        val folder = folders.getById(id) ?: return DeletionSummary(0, 0, 0)
        val all = folders.getAllByCourse(folder.courseId)
        val ids = descendantIds(all, id) + id
        val affected = exercises.getAllByCourse(folder.courseId).filter { it.folderId in ids }
        val count = affected.map { it.id }.chunked(500).sumOf { questions.countByExerciseIds(it) }
        val signCount = signIdsOf(ids).size
        val gSets = ids.toList().chunked(500).sumOf { grammar.countSetsByFolders(it) }
        val gQuestions = ids.toList().chunked(500).sumOf { grammar.countQuestionsByFolders(it) }
        val blocks = theory.getAllByCourse(folder.courseId).count { it.folderId in ids }
        return DeletionSummary(ids.size - 1, affected.size, count, signCount, gSets, gQuestions, blocks)
    }

    suspend fun deleteFolder(id: String) {
        if (FixedAreas.isFixedFolder(id)) throw IllegalStateException("As áreas fixas não podem ser excluídas.")
        val folder = folders.getById(id) ?: return
        val all = folders.getAllByCourse(folder.courseId)
        val ids = descendantIds(all, id) + id
        val covers = mutableListOf<String?>()
        covers.addAll(all.filter { it.id in ids }.map { it.cover })
        val affected = exercises.getAllByCourse(folder.courseId).filter { it.folderId in ids }
        covers.addAll(affected.map { it.cover })
        val signIds = signIdsOf(ids)
        val blockThumbs = theory.getAllByCourse(folder.courseId).filter { it.folderId in ids }.map { it.thumbFile }
        folders.delete(id) // cascata remove subpastas, exercícios, questões, textos, vídeos e registros de mídia
        signIds.forEach { MediaFiles.deleteExerciseDir(appContext, it) }
        blockThumbs.forEach { ThumbCleaner.deleteIfOrphan(appContext, db, it) }
        covers.forEach { ImageStore.deleteFile(appContext, it) }
        affected.forEach { MediaFiles.deleteExerciseDir(appContext, it.id) }
    }

    /** IDs de todos os descendentes (sem incluir a própria raiz). */
    private fun descendantIds(all: List<FolderEntity>, rootId: String): Set<String> {
        val children = all.groupBy { it.parentId }
        val result = mutableSetOf<String>()
        val queue = ArrayDeque<String>()
        queue.add(rootId)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (child in children[current].orEmpty()) {
                if (result.add(child.id)) queue.add(child.id)
            }
        }
        return result
    }

    // ----------------------------------------------------------- exercícios
    /** Cria o exercício e TODAS as questões numa única transação (tudo ou nada). */
    suspend fun importExercise(
        courseId: String,
        folderId: String?,
        name: String,
        sourceFileName: String,
        parsed: List<ParsedQuestion>,
        support: String = ""
    ): String = db.withTransaction { insertExercise(courseId, folderId, name, sourceFileName, parsed, support) }

    private suspend fun insertExercise(
        courseId: String,
        folderId: String?,
        name: String,
        sourceFileName: String,
        parsed: List<ParsedQuestion>,
        support: String = ""
    ): String {
        val id = UUID.randomUUID().toString()
        val position = exercises.maxPosition(courseId, folderId) + 1
        exercises.insert(
            ExerciseEntity(
                id = id,
                courseId = courseId,
                folderId = folderId,
                name = name.trim().ifBlank { "Exercício importado" },
                cover = null,
                position = position,
                sourceFileName = sourceFileName,
                createdAt = System.currentTimeMillis(),
                supportText = support
            )
        )
        questions.insertAll(
            parsed.mapIndexed { index, q ->
                QuestionEntity(
                    id = UUID.randomUUID().toString(),
                    exerciseId = id,
                    position = index,
                    text = q.text,
                    correct = q.correct,
                    wrongAnswers = q.wrongAnswers,
                    hints = q.hints,
                    sourceLine = q.sourceLine,
                    mediaCode = q.mediaCode
                )
            }
        )
        return id
    }

    suspend fun updateExercise(id: String, name: String, change: CoverChange) {
        val exercise = exercises.getById(id) ?: return
        exercises.update(exercise.copy(name = name.trim(), cover = applyCover(exercise.cover, change)))
    }

    suspend fun moveExercisePosition(id: String, delta: Int) {
        db.withTransaction { swapExercise(id, delta) }
    }

    private suspend fun swapExercise(id: String, delta: Int) {
        val exercise = exercises.getById(id) ?: return
        val siblings = exercises.getChildren(exercise.courseId, exercise.folderId).toMutableList()
        if (swapInPlace(siblings, siblings.indexOfFirst { it.id == id }, delta)) {
            siblings.forEachIndexed { index, s -> exercises.setPosition(s.id, index) }
        }
    }

    /** Move o exercício para outra pasta do MESMO curso (ou para a raiz, com null). */
    suspend fun moveExerciseTo(id: String, newFolderId: String?): Boolean =
        db.withTransaction { doMoveExercise(id, newFolderId) }

    private suspend fun doMoveExercise(id: String, newFolderId: String?): Boolean {
        val exercise = exercises.getById(id) ?: return false
        if (exercise.folderId == newFolderId) return true
        if (newFolderId != null) {
            val target = folders.getById(newFolderId) ?: return false
            if (target.courseId != exercise.courseId) return false
        }
        val position = exercises.maxPosition(exercise.courseId, newFolderId) + 1
        exercises.setFolder(id, newFolderId, position)
        return true
    }

    suspend fun deleteExercise(id: String) {
        val exercise = exercises.getById(id) ?: return
        exercises.delete(id) // cascata remove as questões e os registros de mídia
        ImageStore.deleteFile(appContext, exercise.cover)
        MediaFiles.deleteExerciseDir(appContext, id)
    }

    suspend fun setExerciseShuffle(id: String, shuffleQuestions: Boolean, shuffleOptions: Boolean) {
        val exercise = exercises.getById(id) ?: return
        exercises.update(exercise.copy(shuffleQuestions = shuffleQuestions, shuffleOptions = shuffleOptions))
    }

    // ---------------------------------------------------------------- mídias
    /** Vincula um arquivo já copiado a uma questão. Se a questão ainda não tem código [EX], recebe o menor livre. */
    suspend fun addMedia(exerciseId: String, questionId: String, stored: StoredMedia) {
        db.withTransaction { insertMedia(exerciseId, questionId, stored) }
    }

    private suspend fun insertMedia(exerciseId: String, questionId: String, stored: StoredMedia) {
        val question = questions.getById(questionId)
            ?: throw IllegalStateException("Questão não encontrada.")
        if (question.mediaCode == null) {
            val used = questions.getByExercise(exerciseId).mapNotNull { it.mediaCode }.toSet()
            var code = 1
            while (code in used) code++
            questions.setMediaCode(questionId, code)
        }
        val position = media.maxPosition(questionId) + 1
        media.insert(
            MediaEntity(
                id = UUID.randomUUID().toString(),
                exerciseId = exerciseId,
                questionId = questionId,
                type = stored.type,
                fileName = stored.fileName,
                originalName = stored.originalName,
                position = position,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    /** Troca a mídia de lugar com a vizinha, dentro da mesma questão. */
    suspend fun moveMedia(mediaId: String, delta: Int) {
        db.withTransaction {
            val item = media.getById(mediaId) ?: return@withTransaction
            val list = media.getByExercise(item.exerciseId).filter { it.questionId == item.questionId }.toMutableList()
            val index = list.indexOfFirst { it.id == mediaId }
            val other = index + delta
            if (index >= 0 && other in list.indices) {
                java.util.Collections.swap(list, index, other)
                list.forEachIndexed { i, m -> media.setPosition(m.id, i) }
            }
        }
    }

    suspend fun removeMedia(mediaId: String) {
        val item = media.getById(mediaId) ?: return
        media.delete(mediaId)
        MediaFiles.deleteFile(appContext, item.exerciseId, item.fileName)
    }

    // ------------------------------------------------------------- exercitar
    suspend fun loadForPlay(exerciseId: String): PlayContent? {
        val exercise = exercises.getById(exerciseId) ?: return null
        val byQuestion = media.getByExercise(exerciseId).groupBy { it.questionId }
        val list = questions.getByExercise(exerciseId).map { PlayQuestion(it, byQuestion[it.id].orEmpty()) }
        return PlayContent(exercise, list)
    }

    // ------------------------------------------------------------- exercícios feitos no app
    fun observeTheoryBlocks(folderId: String?) = theory.observe(FixedAreas.THEORY_COURSE, folderId)
    suspend fun getExercise(id: String): ExerciseEntity? = exercises.getById(id)

    /** Cria um exercício vazio na Teoria (raiz ou pasta). Devolve o ID. */
    suspend fun createExercise(folderId: String?, name: String): String {
        val id = UUID.randomUUID().toString()
        exercises.insert(
            ExerciseEntity(
                id = id,
                courseId = FixedAreas.THEORY_COURSE,
                folderId = folderId,
                name = name.trim().ifBlank { "Novo exercício" },
                cover = null,
                position = exercises.maxPosition(FixedAreas.THEORY_COURSE, folderId) + 1,
                sourceFileName = "(criado no app)",
                createdAt = System.currentTimeMillis()
            )
        )
        return id
    }

    /** Cria ou atualiza uma questão. Alternativas e dicas vazias são ignoradas. */
    suspend fun saveQuestion(
        exerciseId: String,
        questionId: String?,
        text: String,
        correct: String,
        wrongAnswers: List<String>,
        hints: List<String>
    ): String {
        val wrong = wrongAnswers.map { it.trim() }.filter { it.isNotEmpty() }
        val cleanHints = hints.map { it.trim() }.filter { it.isNotEmpty() }
        if (questionId == null) {
            val id = UUID.randomUUID().toString()
            questions.insert(
                QuestionEntity(
                    id = id, exerciseId = exerciseId, position = questions.maxPosition(exerciseId) + 1,
                    text = text.trim(), correct = correct.trim(), wrongAnswers = wrong, hints = cleanHints,
                    sourceLine = 0, mediaCode = null
                )
            )
            return id
        }
        val existing = questions.getById(questionId) ?: throw IllegalStateException("Questão não encontrada.")
        questions.update(existing.copy(text = text.trim(), correct = correct.trim(), wrongAnswers = wrong, hints = cleanHints))
        return questionId
    }

    suspend fun deleteQuestion(questionId: String) {
        val files = questions.mediaOfQuestion(questionId)
        questions.delete(questionId) // cascata remove os registros de mídia
        files.forEach { MediaFiles.deleteFile(appContext, it.exerciseId, it.fileName) }
    }

    suspend fun moveQuestion(exerciseId: String, questionId: String, delta: Int) {
        db.withTransaction {
            val list = questions.getByExercise(exerciseId).toMutableList()
            val index = list.indexOfFirst { it.id == questionId }
            val other = index + delta
            if (index >= 0 && other in list.indices) {
                java.util.Collections.swap(list, index, other)
                list.forEachIndexed { i, q -> questions.setPosition(q.id, i) }
            }
        }
    }

    suspend fun setSupportText(exerciseId: String, code: String) = exercises.setSupportText(exerciseId, code)

    // ------------------------------------------------------------- exportação
    suspend fun loadExportTree(courseIds: List<String>): List<ExportFolder> {
        val result = mutableListOf<ExportFolder>()
        for (courseId in courseIds) {
            val course = courses.getById(courseId) ?: continue
            val allFolders = folders.getAllByCourse(courseId).sortedBy { it.position }
            val allExercises = exercises.getAllByCourse(courseId).sortedBy { it.position }
            val allBlocks = theory.getAllByCourse(courseId)
            result.add(buildExportFolder(course.name, null, allFolders, allExercises, allBlocks))
        }
        return result
    }

    private suspend fun buildExportFolder(
        name: String,
        folderId: String?,
        allFolders: List<FolderEntity>,
        allExercises: List<ExerciseEntity>,
        allBlocks: List<TheoryBlockEntity>
    ): ExportFolder {
        val children = allFolders.filter { it.parentId == folderId }
        val subs = children.filter { it.kind == FolderKind.NORMAL }.map {
            buildExportFolder(it.name, it.id, allFolders, allExercises, allBlocks)
        }
        val signFolders = children.filter { it.kind == FolderKind.SIGNS }.map {
            val exported = signRepo.exportFolders(listOf(it.id), it.name)
            ExportSignFolder(it.name, exported.text, exported.count, exported.media)
        }
        val grammarFolders = children.filter { it.kind == FolderKind.GRAMMAR }.map {
            val exported = grammarRepo.exportWithThumbs(it.id, null)
            val stats = grammar.countSetsByFolders(listOf(it.id)) to grammar.countQuestionsByFolders(listOf(it.id))
            ExportGrammarFolder(
                it.name, exported.text, stats.first, stats.second,
                exported.thumbs.map { (entry, file) -> ExportThumb(entry, ThumbStore.file(appContext, file)) }
            )
        }
        val exs = allExercises.filter { it.folderId == folderId }.map { ex ->
            val byQuestion = media.getByExercise(ex.id).groupBy { it.questionId }
            ExportExercise(
                ex,
                questions.getByExercise(ex.id).map { q ->
                    ExportQuestion(q, byQuestion[q.id].orEmpty().sortedBy { it.position })
                }
            )
        }
        val blocks = allBlocks.filter { it.folderId == folderId }.map { b ->
            val entry = if (b.thumbFile.isNotEmpty()) b.id + ".jpg" else ""
            ExportTheoryBlock(
                TheoryBlockData(b.id, b.type, b.title, b.content, b.url, b.videoId, entry, b.titleManual, b.favorite),
                if (entry.isNotEmpty()) ThumbStore.file(appContext, b.thumbFile) else null
            )
        }
        return ExportFolder(name, subs, exs, signFolders, grammarFolders, blocks)
    }

    // -------------------------------------------------------------- importação
    /**
     * Aplica um plano de importação de ZIP: 1) copia as mídias para o armazenamento do app;
     * 2) grava tudo no banco numa única transação. Se algo falhar, os arquivos copiados são
     * removidos e nada fica no banco.
     */
    suspend fun importPlan(plan: ImportPlan, zip: ZipFile, replaceSameName: Boolean = false): PlanImportResult {
        val collector = PlanImportResult()
        // "Substituir": só depois que a importação nova der certo os cursos antigos de mesmo nome são apagados.
        val toReplace: List<String> = if (replaceSameName) {
            val names = plan.courses.map { it.name.trim().lowercase() }.toSet()
            courses.getAll().filter { it.name.trim().lowercase() in names }.map { it.id }
        } else {
            emptyList()
        }
        val copied = mutableListOf<File>()
        val mediaRows = mutableListOf<MediaEntity>()
        val createdDirs = mutableSetOf<File>()
        try {
            withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                fun visit(folder: PlannedFolder, action: (br.com.estudos.app.domain.transfer.PlannedExercise) -> Unit) {
                    folder.folders.forEach { visit(it, action) }
                    folder.exercises.forEach(action)
                }
                for (course in plan.courses) {
                    visit(course) { exercise ->
                        exercise.questions.forEach { q ->
                            q.media.forEachIndexed { index, m ->
                                val mediaId = UUID.randomUUID().toString()
                                val fileName = mediaId + "." + m.extension.lowercase()
                                val dir = MediaFiles.dir(appContext, exercise.id)
                                if (!dir.exists() && !dir.mkdirs()) throw java.io.IOException("Sem espaço ou permissão para criar a pasta de mídia.")
                                createdDirs.add(dir)
                                val target = File(dir, fileName)
                                copied.add(target)
                                zip.getInputStream(m.entry).use { input ->
                                    FileOutputStream(target).use { output -> input.copyTo(output, 64 * 1024) }
                                }
                                mediaRows.add(
                                    MediaEntity(mediaId, exercise.id, q.id, m.type, fileName, m.originalName, index, now)
                                )
                            }
                        }
                    }
                }
            }
            db.withTransaction { insertPlan(plan, mediaRows, zip, copied, collector) }
        } catch (e: Exception) {
            copied.forEach { it.delete() }
            createdDirs.forEach { dir ->
                if (dir.isDirectory && dir.list()?.isEmpty() == true) dir.delete()
            }
            throw e
        }
        // Só aqui (importação já confirmada no banco) os cursos substituídos são apagados.
        toReplace.forEach { deleteCourse(it) }
        return collector
    }

    private suspend fun insertPlan(
        plan: ImportPlan,
        mediaRows: List<MediaEntity>,
        zip: ZipFile,
        copied: MutableList<File>,
        collector: PlanImportResult
    ) {
        val now = System.currentTimeMillis()
        // Estrutura do Lib: Sinais e Gramática são bibliotecas fixas; TUDO o mais entra na Teoria.
        //  - pasta de primeiro nível chamada Teoria/Sinais/Gramática (pacote exportado pelo Lib): o conteúdo vai direto para a área;
        //  - qualquer outra pasta de primeiro nível (pacotes antigos: "cursos"): vira uma pasta dentro da Teoria.
        var position = folders.maxPosition(FixedAreas.THEORY_COURSE, null) + 1
        for (planned in plan.courses) {
            if (FixedAreas.areaOfName(planned.name) != null) {
                insertFolderContent(null, planned, now, zip, copied, collector)
            } else {
                folders.insert(FolderEntity(planned.id, FixedAreas.THEORY_COURSE, null, planned.name, null, position++, now))
                insertFolderContent(planned.id, planned, now, zip, copied, collector)
            }
        }
        if (mediaRows.isNotEmpty()) media.insertAll(mediaRows)
    }

    private suspend fun importSignsFolder(f: PlannedFolder, zip: ZipFile, copied: MutableList<File>, collector: PlanImportResult) {
        val file = f.signsFile ?: return
        val decisions = file.records.filter { !it.rejected }.map { r ->
            val sources = SignMediaMapper.mediaFor(r, f.signMedia).map { pm ->
                ImportMediaSource(pm.name, pm.type, pm.extension, pm.sha256) { zip.getInputStream(pm.entry) }
            }
            ImportDecision(r, ImportAction.NEW, null, sources)
        }
        val result = signRepo.applyImport(FixedAreas.SIGNS_FOLDER, decisions, copied)
        collector.signs += result.added
        collector.signMedia += result.mediaAdded
        collector.warnings.addAll(result.warnings)
    }

    /** Copia uma miniatura do ZIP para o armazenamento do app. Devolve o nome do arquivo ou null. */
    private fun copyThumb(zip: ZipFile, entry: java.util.zip.ZipEntry, copied: MutableList<File>): String? {
        return try {
            if (entry.size > 4L * 1024 * 1024) return null
            val bytes = zip.getInputStream(entry).use { it.readBytes() }
            val name = ThumbStore.saveBytes(appContext, bytes)
            if (name != null) copied.add(ThumbStore.file(appContext, name))
            name
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun importGrammarFolder(f: PlannedFolder, zip: ZipFile, copied: MutableList<File>, collector: PlanImportResult) {
        val file = f.grammarFile ?: return
        val byName = f.grammarThumbs.associateBy { it.name.lowercase() }
        val resolver: (String) -> String? = { thumbName ->
            byName[thumbName.lowercase()]?.let { copyThumb(zip, it.entry, copied) }
        }
        val result = grammarRepo.insertParsed(FixedAreas.GRAMMAR_FOLDER, file, GrammarImportPolicy.ADD_NEW, resolver)
        collector.grammarSets += result.sets
        collector.grammarQuestions += result.questions
    }

    private suspend fun insertFolderContent(
        parentId: String?,
        node: PlannedFolder,
        now: Long,
        zip: ZipFile,
        copied: MutableList<File>,
        collector: PlanImportResult
    ) {
        val courseId = FixedAreas.THEORY_COURSE
        var folderPosition = folders.maxPosition(courseId, parentId) + 1
        for (f in node.folders) {
            when (f.kind) {
                FolderKind.SIGNS -> importSignsFolder(f, zip, copied, collector)
                FolderKind.GRAMMAR -> importGrammarFolder(f, zip, copied, collector)
                else -> {
                    folders.insert(FolderEntity(f.id, courseId, parentId, f.name, null, folderPosition++, now))
                    insertFolderContent(f.id, f, now, zip, copied, collector)
                }
            }
        }
        var exercisePosition = exercises.maxPosition(courseId, parentId) + 1
        for (ex in node.exercises) {
            exercises.insert(
                ExerciseEntity(
                    id = ex.id,
                    courseId = courseId,
                    folderId = parentId,
                    name = ex.name,
                    cover = null,
                    position = exercisePosition++,
                    sourceFileName = ex.sourceFileName,
                    createdAt = now,
                    supportText = ex.support
                )
            )
            questions.insertAll(
                ex.questions.mapIndexed { qIndex, pq ->
                    QuestionEntity(
                        id = pq.id,
                        exerciseId = ex.id,
                        position = qIndex,
                        text = pq.parsed.text,
                        correct = pq.parsed.correct,
                        wrongAnswers = pq.parsed.wrongAnswers,
                        hints = pq.parsed.hints,
                        sourceLine = pq.parsed.sourceLine,
                        mediaCode = pq.parsed.mediaCode
                    )
                }
            )
        }
        val theoryFile = node.theory
        if (theoryFile != null) {
            val thumbs = node.theoryThumbs.associateBy { it.name.lowercase() }
            var blockPosition = theory.maxPosition(courseId, parentId) + 1
            for (b in theoryFile.blocks) {
                val thumb = if (b.thumb.isNotEmpty()) thumbs[b.thumb.lowercase()]?.let { copyThumb(zip, it.entry, copied) } else null
                theory.insert(
                    TheoryBlockEntity(
                        UUID.randomUUID().toString(), courseId, parentId, b.type, b.title, b.content, b.url, b.videoId,
                        thumb.orEmpty(), b.titleManual, b.favorite, blockPosition++, now, now
                    )
                )
                collector.theoryBlocks++
            }
        }
    }
}
