package br.com.estudos.app.ui.play

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.estudos.app.data.MediaEntity
import br.com.estudos.app.data.PlayQuestion
import br.com.estudos.app.data.QuestionEntity
import br.com.estudos.app.data.StudyRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class Option(val text: String, val correct: Boolean)

data class PlayItem(
    val question: QuestionEntity,
    val media: List<MediaEntity>,
    val options: List<Option>
)

data class PlayState(
    val loading: Boolean = true,
    val missing: Boolean = false,
    val exerciseId: String = "",
    val exerciseName: String = "",
    val items: List<PlayItem> = emptyList(),
    /** true = acertou, false = errou, null = ainda não respondeu. Mesmo tamanho de `items`. */
    val results: List<Boolean?> = emptyList(),
    val index: Int = 0,
    /** Posição da alternativa escolhida na questão atual (null = ainda não respondeu). */
    val selected: Int? = null,
    val hintsShown: Int = 0,
    val finished: Boolean = false
) {
    val current: PlayItem? get() = items.getOrNull(index)
    val correctCount: Int get() = results.count { it == true }
    val wrongCount: Int get() = results.count { it == false }
}

class PlayViewModel(
    private val repo: StudyRepository,
    private val exerciseId: String
) : ViewModel() {

    private val _state = MutableStateFlow(PlayState(exerciseId = exerciseId))
    val state: StateFlow<PlayState> = _state

    private var all: List<PlayQuestion> = emptyList()
    private var recorded = false
    private var shuffleQuestions = true
    private var shuffleOptions = true

    init {
        viewModelScope.launch {
            val content = try {
                repo.loadForPlay(exerciseId)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (content == null || content.questions.isEmpty()) {
                _state.value = PlayState(loading = false, missing = true, exerciseId = exerciseId)
            } else {
                all = content.questions
                shuffleQuestions = content.exercise.shuffleQuestions
                shuffleOptions = content.exercise.shuffleOptions
                _state.value = newSession(content.exercise.name, all)
            }
        }
    }

    private fun newSession(name: String, source: List<PlayQuestion>): PlayState {
        val ordered = if (shuffleQuestions) source.shuffled() else source
        val items = ordered.map { pq ->
            val options = listOf(Option(pq.question.correct, true)) +
                pq.question.wrongAnswers.map { Option(it, false) }
            PlayItem(pq.question, pq.media, if (shuffleOptions) options.shuffled() else options)
        }
        return PlayState(
            loading = false,
            exerciseId = exerciseId,
            exerciseName = name,
            items = items,
            results = List(items.size) { null }
        )
    }

    fun answer(optionIndex: Int) {
        _state.update { s ->
            val item = s.current
            if (s.finished || s.selected != null || item == null || optionIndex !in item.options.indices) {
                s
            } else {
                val results = s.results.toMutableList()
                results[s.index] = item.options[optionIndex].correct
                s.copy(selected = optionIndex, results = results)
            }
        }
    }

    fun next() {
        _state.update { s ->
            if (s.selected == null || s.finished) {
                s
            } else if (s.index + 1 < s.items.size) {
                s.copy(index = s.index + 1, selected = null, hintsShown = 0)
            } else {
                s.copy(finished = true)
            }
        }
        if (_state.value.finished) recordOnce()
    }

    /** Grava o resumo da prática uma única vez por rodada. */
    private fun recordOnce() {
        if (recorded) return
        recorded = true
        val s = _state.value
        viewModelScope.launch {
            try {
                repo.recordSession("EXERCISE", s.exerciseName, s.items.size, s.results.count { it == true })
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // O histórico é opcional: falhar aqui não pode atrapalhar a prática.
            }
        }
    }

    fun showHint() {
        _state.update { s ->
            val item = s.current
            if (item != null && s.selected == null && s.hintsShown < item.question.hints.size) {
                s.copy(hintsShown = s.hintsShown + 1)
            } else {
                s
            }
        }
    }

    fun redoAll() {
        recorded = false
        _state.value = newSession(_state.value.exerciseName, all)
    }

    fun redoWrong() {
        recorded = false
        val s = _state.value
        val wrongIds = s.items.filterIndexed { i, _ -> s.results.getOrNull(i) == false }
            .map { it.question.id }
            .toSet()
        val subset = all.filter { it.question.id in wrongIds }
        if (subset.isEmpty()) return
        _state.value = newSession(s.exerciseName, subset)
    }
}
