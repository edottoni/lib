package br.com.estudos.app.ui.browse

import android.app.Application
import android.net.Uri
import androidx.lifecycle.viewModelScope
import br.com.estudos.app.data.CoverChange
import br.com.estudos.app.data.ExerciseWithCount
import br.com.estudos.app.data.FolderEntity
import br.com.estudos.app.data.FolderTarget
import br.com.estudos.app.data.StudyRepository
import br.com.estudos.app.data.TheoryBlockEntity
import br.com.estudos.app.data.TheoryRepository
import br.com.estudos.app.data.YouTubeService
import br.com.estudos.app.domain.txt.TxtKind
import br.com.estudos.app.domain.txt.TxtKinds
import br.com.estudos.app.domain.video.YouTubeRef
import br.com.estudos.app.domain.video.YouTubeUrl
import br.com.estudos.app.files.ThumbStore
import br.com.estudos.app.data.plural
import br.com.estudos.app.domain.txt.ExerciseNaming
import br.com.estudos.app.domain.txt.ParseIssue
import br.com.estudos.app.domain.txt.ParseResult
import br.com.estudos.app.domain.txt.Severity
import br.com.estudos.app.domain.txt.TxtParser
import br.com.estudos.app.files.FileTooLargeException
import br.com.estudos.app.files.TxtFileReader
import br.com.estudos.app.domain.signs.FolderKind
import br.com.estudos.app.ui.BaseViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ItemKind { FOLDER, EXERCISE, BLOCK }

data class BrowseUiState(
    val loading: Boolean = true,
    val title: String = "",
    val folders: List<FolderEntity> = emptyList(),
    val exercises: List<ExerciseWithCount> = emptyList(),
    val blocks: List<TheoryBlockEntity> = emptyList()
)

data class PendingDelete(val kind: ItemKind, val id: String, val title: String, val message: String)

data class MoveDialogState(
    val kind: ItemKind,
    val itemId: String,
    val itemName: String,
    val currentParentId: String?,
    val targets: List<FolderTarget>
)

data class ImportPreview(
    val fileName: String,
    val exerciseName: String,
    val result: ParseResult
)

class BrowseViewModel(
    private val app: Application,
    private val repo: StudyRepository,
    private val theory: TheoryRepository,
    private val courseId: String,
    private val folderId: String?
) : BaseViewModel() {

    private fun titleFlow(): Flow<String?> =
        if (folderId == null) {
            repo.observeCourse(courseId).map { it?.name }
        } else {
            repo.observeFolder(folderId).map { it?.name }
        }

    val state: StateFlow<BrowseUiState> = combine(
        titleFlow(),
        repo.observeSubfolders(courseId, folderId),
        repo.observeExercises(courseId, folderId),
        theory.observeBlocks(folderId)
    ) { title, folders, exercises, blocks ->
        BrowseUiState(loading = false, title = title.orEmpty(), folders = folders, exercises = exercises, blocks = blocks)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BrowseUiState())

    private val _pendingDelete = MutableStateFlow<PendingDelete?>(null)
    val pendingDelete: StateFlow<PendingDelete?> = _pendingDelete

    private val _moveDialog = MutableStateFlow<MoveDialogState?>(null)
    val moveDialog: StateFlow<MoveDialogState?> = _moveDialog

    private val _importPreview = MutableStateFlow<ImportPreview?>(null)
    val importPreview: StateFlow<ImportPreview?> = _importPreview

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing

    // ---------------------------------------------------------------- pastas
    fun createFolder(name: String, change: CoverChange, kind: String = FolderKind.NORMAL) =
        launchSafely("Não foi possível criar a pasta.") {
            repo.createFolder(courseId, folderId, name, (change as? CoverChange.Replace)?.file, kind)
        }

    fun updateFolder(id: String, name: String, change: CoverChange) =
        launchSafely("Não foi possível salvar a pasta.") { repo.updateFolder(id, name, change) }

    fun moveFolderPosition(id: String, delta: Int) =
        launchSafely("Não foi possível reordenar.") { repo.moveFolderPosition(id, delta) }

    fun requestDeleteFolder(folder: FolderEntity) = launchSafely("Não foi possível preparar a exclusão.") {
        val summary = repo.folderDeletionSummary(folder.id)
        _pendingDelete.value =
            PendingDelete(ItemKind.FOLDER, folder.id, "Excluir pasta?", summary.message(folder.name))
    }

    fun requestMoveFolder(folder: FolderEntity) = launchSafely("Não foi possível listar os destinos.") {
        val targets = repo.folderTargets(courseId, folder.id)
        _moveDialog.value = MoveDialogState(ItemKind.FOLDER, folder.id, folder.name, folder.parentId, targets)
    }

    // ----------------------------------------------------------- exercícios
    fun updateExercise(id: String, name: String, change: CoverChange) =
        launchSafely("Não foi possível salvar o exercício.") { repo.updateExercise(id, name, change) }

    fun moveExercisePosition(id: String, delta: Int) =
        launchSafely("Não foi possível reordenar.") { repo.moveExercisePosition(id, delta) }

    fun requestDeleteExercise(item: ExerciseWithCount) {
        val e = item.exercise
        val message = "“${e.name}” e ${plural(item.questionCount, "questão", "questões")} " +
            "serão removidos permanentemente. Essa ação não pode ser desfeita."
        _pendingDelete.value = PendingDelete(ItemKind.EXERCISE, e.id, "Excluir exercício?", message)
    }

    fun requestMoveExercise(item: ExerciseWithCount) = launchSafely("Não foi possível listar os destinos.") {
        val e = item.exercise
        val targets = repo.folderTargets(courseId, null)
        _moveDialog.value = MoveDialogState(ItemKind.EXERCISE, e.id, e.name, e.folderId, targets)
    }

    // ------------------------------------------------------ exclusão / mover
    fun cancelDelete() {
        _pendingDelete.value = null
    }

    fun confirmDelete() {
        val pending = _pendingDelete.value ?: return
        _pendingDelete.value = null
        launchSafely("Não foi possível excluir.") {
            when (pending.kind) {
                ItemKind.FOLDER -> repo.deleteFolder(pending.id)
                ItemKind.EXERCISE -> repo.deleteExercise(pending.id)
                ItemKind.BLOCK -> theory.delete(pending.id)
            }
            toast("Excluído.")
        }
    }

    fun cancelMove() {
        _moveDialog.value = null
    }

    /** `targetId` null = raiz do curso. */
    fun confirmMove(targetId: String?) {
        val dialog = _moveDialog.value ?: return
        _moveDialog.value = null
        launchSafely("Não foi possível mover.") {
            val ok = when (dialog.kind) {
                ItemKind.FOLDER -> repo.moveFolderTo(dialog.itemId, targetId)
                ItemKind.EXERCISE -> repo.moveExerciseTo(dialog.itemId, targetId)
                ItemKind.BLOCK -> false
            }
            toast(if (ok) "Movido." else "Não foi possível mover para esse destino.")
        }
    }

    // ------------------------------------------------- exercícios e blocos da Teoria
    fun createExercise(name: String, onCreated: (String) -> Unit) = launchSafely("Não foi possível criar o exercício.") {
        onCreated(repo.createExercise(folderId, name))
    }

    fun addVideo(ref: YouTubeRef, title: String, manual: Boolean, thumbFile: String?) =
        launchSafely("Não foi possível adicionar o vídeo.") {
            theory.addVideo(folderId, ref, title, manual, thumbFile)
            toast("Vídeo adicionado" + if (thumbFile != null) " e salvo no aparelho." else ".")
        }

    fun renameVideo(block: TheoryBlockEntity, title: String) =
        launchSafely("Não foi possível salvar o título.") { theory.updateVideo(block.id, title, true, null) }

    fun replaceThumb(block: TheoryBlockEntity, uri: Uri) {
        viewModelScope.launch {
            val name = ThumbStore.saveFromUri(app, uri)
            if (name == null) toast("Não foi possível usar essa imagem.") else {
                try {
                    theory.updateVideo(block.id, block.title, block.titleManual, name)
                    toast("Miniatura trocada.")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    toast("Não foi possível salvar a miniatura.")
                }
            }
        }
    }

    fun refetchThumb(block: TheoryBlockEntity) {
        val ref = YouTubeUrl.parse(block.url) ?: return toast("Link do vídeo inválido.")
        viewModelScope.launch {
            val fetch = YouTubeService(app).fetch(ref)
            if (fetch.thumbFile == null) {
                toast(fetch.problem ?: "Não foi possível buscar a miniatura.")
            } else {
                val choice = if (block.titleManual) block.title else (fetch.fetchedTitle ?: block.title)
                theory.updateVideo(block.id, choice, block.titleManual, fetch.thumbFile)
                toast("Miniatura salva no aparelho.")
            }
        }
    }

    fun moveBlock(block: TheoryBlockEntity, delta: Int) =
        launchSafely("Não foi possível reordenar.") { theory.move(folderId, block.id, delta) }

    fun toggleFavorite(block: TheoryBlockEntity) =
        launchSafely("Não foi possível favoritar.") { theory.setFavorite(block.id, !block.favorite) }

    fun requestDeleteBlock(block: TheoryBlockEntity) {
        val what = if (block.type == "VIDEO") "O cartão do vídeo e a miniatura guardada" else "O texto"
        _pendingDelete.value = PendingDelete(
            ItemKind.BLOCK, block.id, if (block.type == "VIDEO") "Excluir vídeo?" else "Excluir texto?",
            "“${block.title.ifBlank { "sem título" }}”: $what serão removidos permanentemente. Essa ação não pode ser desfeita."
        )
    }

    // ------------------------------------------------------------ importação
    fun onTxtPicked(uri: Uri) {
        viewModelScope.launch {
            _importing.value = true
            try {
                val file = TxtFileReader.read(app, uri)
                val kind = TxtKinds.detect(file.text)
                if (kind != TxtKind.EXERCISE) {
                    toast("Este arquivo é de ${TxtKinds.label(kind)}, não de exercício. Importe-o na área certa.")
                    return@launch
                }
                var result = withContext(Dispatchers.Default) { TxtParser.parse(file.text) }
                if (file.usedFallbackCharset) {
                    val note = ParseIssue(
                        0,
                        Severity.WARNING,
                        "O arquivo não estava em UTF-8; foi lido como Windows-1252. Confira os acentos na prévia."
                    )
                    result = result.copy(issues = listOf(note) + result.issues)
                }
                _importPreview.value = ImportPreview(
                    fileName = file.displayName.orEmpty(),
                    exerciseName = ExerciseNaming.nameFromFile(file.displayName),
                    result = result
                )
            } catch (e: FileTooLargeException) {
                toast("O arquivo é grande demais (limite de 2 MB).")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("Não foi possível ler o arquivo selecionado.")
            } finally {
                _importing.value = false
            }
        }
    }

    fun cancelImport() {
        _importPreview.value = null
    }

    fun confirmImport() {
        val preview = _importPreview.value ?: return
        val questions = preview.result.questions
        if (questions.isEmpty()) return
        _importPreview.value = null
        launchSafely("A importação falhou e nada foi alterado.") {
            repo.importExercise(courseId, folderId, preview.exerciseName, preview.fileName, questions, preview.result.support)
            toast("Exercício importado com ${plural(questions.size, "questão", "questões")}.")
        }
    }
}
