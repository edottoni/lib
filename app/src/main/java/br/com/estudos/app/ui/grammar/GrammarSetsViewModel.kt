package br.com.estudos.app.ui.grammar

import androidx.lifecycle.viewModelScope
import br.com.estudos.app.data.GrammarQuestionEntity
import br.com.estudos.app.data.GrammarRepository
import br.com.estudos.app.data.GrammarSetEntity
import br.com.estudos.app.data.GrammarSetWithCount
import br.com.estudos.app.domain.grammar.GQuestion
import br.com.estudos.app.domain.grammar.GrammarValidation
import br.com.estudos.app.ui.BaseViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class GrammarSetRow(val set: GrammarSetEntity, val total: Int, val complete: Int) {
    val drafts: Int get() = total - complete
}

class GrammarSetsViewModel(
    private val grammar: GrammarRepository,
    private val folderId: String,
    private val modeKey: String
) : BaseViewModel() {
    private val _rows = MutableStateFlow<List<GrammarSetRow>?>(null)
    val rows: StateFlow<List<GrammarSetRow>?> = _rows
    private var modeId: String? = null

    init {
        viewModelScope.launch {
            try {
                val id = grammar.modeId(folderId, modeKey)
                modeId = id
                if (id == null) {
                    _rows.value = emptyList()
                } else {
                    combine(grammar.observeSets(id), grammar.observeQuestionsOfMode(id)) { sets: List<GrammarSetWithCount>, questions: List<GrammarQuestionEntity> ->
                        val bySet = questions.groupBy { it.setId }
                        sets.map { s ->
                            val list = bySet[s.set.id].orEmpty()
                            GrammarSetRow(s.set, list.size, list.count { GrammarValidation.isComplete(GQuestion.fromEntity(it), modeKey) })
                        }
                    }.collect { _rows.value = it }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _rows.value = emptyList()
                toast("Não foi possível carregar os exercícios.")
            }
        }
    }

    fun create(name: String, difficulty: String, shuffle: Boolean, target: Int?) {
        val mode = modeId ?: return
        launchSafely("Não foi possível criar o exercício-base.") {
            grammar.createSet(mode, modeKey, name, difficulty, shuffle, target)
            toast(if ((target ?: 0) > 0) "Exercício criado com $target rascunhos para preencher." else "Exercício-base criado.")
        }
    }

    fun update(id: String, name: String, difficulty: String, shuffle: Boolean, target: Int?) =
        launchSafely("Não foi possível salvar.") { grammar.updateSet(id, name, difficulty, shuffle, target) }

    fun delete(id: String) = launchSafely("Não foi possível excluir.") {
        grammar.deleteSet(id)
        toast("Exercício-base excluído.")
    }

    fun move(id: String, delta: Int) = launchSafely("Não foi possível reordenar.") {
        val mode = modeId ?: return@launchSafely
        grammar.moveSet(mode, id, delta)
    }
}
