package br.com.estudos.app.ui.exercise

import android.app.Application
import android.net.Uri
import androidx.lifecycle.viewModelScope
import br.com.estudos.app.data.CoverChange
import br.com.estudos.app.data.ExerciseEntity
import br.com.estudos.app.data.MediaEntity
import br.com.estudos.app.data.QuestionEntity
import br.com.estudos.app.data.StudyRepository
import br.com.estudos.app.files.MediaFiles
import br.com.estudos.app.ui.BaseViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ExerciseUiState(
    val loading: Boolean = true,
    val exercise: ExerciseEntity? = null,
    val questions: List<QuestionEntity> = emptyList(),
    val media: List<MediaEntity> = emptyList()
)

class ExerciseViewModel(
    private val app: Application,
    private val repo: StudyRepository,
    private val exerciseId: String
) : BaseViewModel() {

    val state: StateFlow<ExerciseUiState> = combine(
        repo.observeExercise(exerciseId),
        repo.observeQuestions(exerciseId),
        repo.observeMedia(exerciseId)
    ) { exercise, questions, media ->
        ExerciseUiState(loading = false, exercise = exercise, questions = questions, media = media)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExerciseUiState())

    private val _addingMedia = MutableStateFlow(false)
    val addingMedia: StateFlow<Boolean> = _addingMedia

    private var mediaTarget: String? = null

    fun update(name: String, change: CoverChange) =
        launchSafely("Não foi possível salvar o exercício.") { repo.updateExercise(exerciseId, name, change) }

    fun setShuffle(shuffleQuestions: Boolean, shuffleOptions: Boolean) =
        launchSafely("Não foi possível salvar a configuração.") {
            repo.setExerciseShuffle(exerciseId, shuffleQuestions, shuffleOptions)
        }

    fun delete(onDone: () -> Unit) = launchSafely("Não foi possível excluir o exercício.") {
        repo.deleteExercise(exerciseId)
        onDone()
    }

    // ----------------------------------------------------------------- mídias
    fun chooseTarget(questionId: String) {
        mediaTarget = questionId
    }

    fun onMediaPicked(uris: List<Uri>) {
        val questionId = mediaTarget
        mediaTarget = null
        if (questionId == null || uris.isEmpty()) return
        viewModelScope.launch {
            _addingMedia.value = true
            var failures = 0
            var added = 0
            try {
                for (uri in uris) {
                    val stored = MediaFiles.importFromUri(app, uri, exerciseId)
                    if (stored == null) {
                        failures++
                        continue
                    }
                    try {
                        repo.addMedia(exerciseId, questionId, stored)
                        added++
                    } catch (e: CancellationException) {
                        MediaFiles.deleteFile(app, exerciseId, stored.fileName)
                        throw e
                    } catch (e: Exception) {
                        MediaFiles.deleteFile(app, exerciseId, stored.fileName)
                        failures++
                    }
                }
            } finally {
                _addingMedia.value = false
            }
            if (failures > 0) {
                toast("$added adicionada(s); $failures não pôde(ram) ser copiada(s) (formato ou espaço).")
            } else if (added > 0) {
                toast("$added mídia(s) adicionada(s).")
            }
        }
    }

    // ----------------------------------------------------------------- questões
    fun saveQuestion(questionId: String?, text: String, correct: String, wrong: List<String>, hints: List<String>) =
        launchSafely("Não foi possível salvar a questão.") {
            repo.saveQuestion(exerciseId, questionId, text, correct, wrong, hints)
        }

    fun deleteQuestion(questionId: String) =
        launchSafely("Não foi possível excluir a questão.") { repo.deleteQuestion(questionId) }

    fun moveQuestion(questionId: String, delta: Int) =
        launchSafely("Não foi possível reordenar as questões.") { repo.moveQuestion(exerciseId, questionId, delta) }

    fun moveMedia(mediaId: String, delta: Int) =
        launchSafely("Não foi possível reordenar as mídias.") { repo.moveMedia(mediaId, delta) }

    fun removeMedia(mediaId: String) =
        launchSafely("Não foi possível remover a mídia.") { repo.removeMedia(mediaId) }
}
