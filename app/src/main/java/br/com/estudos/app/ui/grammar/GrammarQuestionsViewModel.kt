package br.com.estudos.app.ui.grammar

import androidx.lifecycle.viewModelScope
import br.com.estudos.app.data.GrammarQuestionEntity
import br.com.estudos.app.data.GrammarRepository
import br.com.estudos.app.data.GrammarSetEntity
import br.com.estudos.app.domain.grammar.GQuestion
import br.com.estudos.app.domain.grammar.GrammarValidation
import br.com.estudos.app.ui.BaseViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class GrammarQuestionRow(val entity: GrammarQuestionEntity, val problems: List<String>) {
    val complete: Boolean get() = problems.isEmpty()
}

class GrammarQuestionsViewModel(
    private val grammar: GrammarRepository,
    private val setId: String
) : BaseViewModel() {
    private val _set = MutableStateFlow<GrammarSetEntity?>(null)
    val set: StateFlow<GrammarSetEntity?> = _set
    private val _rows = MutableStateFlow<List<GrammarQuestionRow>?>(null)
    val rows: StateFlow<List<GrammarQuestionRow>?> = _rows
    private var modeKey: String = "BASIC"

    init {
        viewModelScope.launch {
            try {
                val s = grammar.getSet(setId)
                if (s == null) {
                    _rows.value = emptyList()
                } else {
                    modeKey = grammar.getMode(s.modeId)?.modeKey ?: "BASIC"
                    combine(grammar.observeSet(setId), grammar.observeQuestions(setId)) { set, questions ->
                        _set.value = set
                        questions.map { GrammarQuestionRow(it, GrammarValidation.problems(GQuestion.fromEntity(it), modeKey)) }
                    }.collect { _rows.value = it }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _rows.value = emptyList()
                toast("Não foi possível carregar as questões.")
            }
        }
    }

    fun addDraft(onCreated: (String) -> Unit) = launchSafely("Não foi possível criar a questão.") {
        val id = grammar.addDraftQuestion(setId, modeKey)
        onCreated(id)
    }

    fun delete(id: String) = launchSafely("Não foi possível excluir a questão.") {
        grammar.deleteQuestion(id)
        toast("Questão excluída.")
    }

    fun move(id: String, delta: Int) = launchSafely("Não foi possível reordenar.") { grammar.moveQuestion(setId, id, delta) }
}
