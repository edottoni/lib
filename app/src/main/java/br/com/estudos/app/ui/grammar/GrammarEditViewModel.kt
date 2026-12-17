package br.com.estudos.app.ui.grammar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import br.com.estudos.app.data.GrammarRepository
import br.com.estudos.app.domain.grammar.GQuestion
import br.com.estudos.app.domain.grammar.GrammarModeKey
import br.com.estudos.app.domain.grammar.GrammarValidation
import br.com.estudos.app.domain.grammar.Piece
import br.com.estudos.app.domain.grammar.Referent
import br.com.estudos.app.domain.grammar.Relation
import br.com.estudos.app.domain.grammar.RelationKind
import br.com.estudos.app.domain.grammar.SpaceMode
import br.com.estudos.app.domain.grammar.Zone
import br.com.estudos.app.ui.BaseViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

/** Editor de uma questão gramatical. Tudo o que foi digitado fica preservado até salvar. */
class GrammarEditViewModel(
    private val grammar: GrammarRepository,
    private val setId: String,
    existingId: String?
) : BaseViewModel() {
    private val isNew = existingId == null
    private val questionId = existingId ?: UUID.randomUUID().toString()

    var loaded by mutableStateOf(false)
        private set
    var modeKey by mutableStateOf(GrammarModeKey.BASIC)
        private set
    var q by mutableStateOf(GQuestion.empty(questionId, 0, false))
        private set
    var saved by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set

    val problems: List<String> get() = GrammarValidation.problems(q, modeKey)
    val spaceCapable: Boolean get() = modeKey == GrammarModeKey.SPACE

    init {
        launchSafely("Não foi possível carregar a questão.") {
            val set = grammar.getSet(setId)
            val key = set?.let { grammar.getMode(it.modeId)?.modeKey } ?: GrammarModeKey.BASIC
            modeKey = key
            q = if (isNew) {
                GQuestion.empty(questionId, 0, key == GrammarModeKey.SPACE)
            } else {
                grammar.getQuestion(questionId) ?: GQuestion.empty(questionId, 0, key == GrammarModeKey.SPACE).also {
                    toast("Questão não encontrada.")
                }
            }
            loaded = true
        }
    }

    fun edit(transform: (GQuestion) -> GQuestion) {
        q = transform(q)
    }

    // ---------------------------------------------------------------- peças
    fun addPiece() = edit { it.copy(pieces = it.pieces + Piece(UUID.randomUUID().toString(), "", "", false)) }

    fun updatePiece(index: Int, piece: Piece) = edit { cur ->
        if (index !in cur.pieces.indices) cur else {
            val pieces = cur.pieces.toMutableList()
            pieces[index] = piece
            // Se a peça virou distratora, as respostas aceitas que a usavam deixam de ser válidas.
            val answers = if (piece.distractor) cur.answers.filter { piece.id !in it } else cur.answers
            cur.copy(pieces = pieces, answers = answers)
        }
    }

    fun removePiece(index: Int) = edit { cur ->
        if (index !in cur.pieces.indices) cur else {
            val id = cur.pieces[index].id
            cur.copy(pieces = cur.pieces.filterIndexed { i, _ -> i != index }, answers = cur.answers.filter { id !in it })
        }
    }

    /** Cria uma peça por palavra da frase (e uma resposta aceita na mesma ordem) — o usuário ajusta depois. */
    fun generatePiecesFromSentence() {
        if (q.pieces.isNotEmpty()) return
        val words = q.sentence.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) {
            toast("Digite a frase em português primeiro.")
            return
        }
        val pieces = words.map { Piece(UUID.randomUUID().toString(), it.trim(',', '.', '!', '?', ';', ':'), "", false) }
        edit { it.copy(pieces = pieces, answers = listOf(pieces.map { p -> p.id })) }
        toast("Peças criadas a partir da frase. Reordene a resposta para a ordem em Libras.")
    }

    // ---------------------------------------------------------------- respostas aceitas
    fun setAnswer(index: Int?, ids: List<String>) = edit { cur ->
        if (index == null || index !in cur.answers.indices) cur.copy(answers = cur.answers + listOf(ids))
        else cur.copy(answers = cur.answers.toMutableList().also { it[index] = ids })
    }

    fun removeAnswer(index: Int) = edit { cur -> cur.copy(answers = cur.answers.filterIndexed { i, _ -> i != index }) }

    // ---------------------------------------------------------------- dicas
    fun setHints(hints: List<String>) = edit { it.copy(hints = hints) }

    // ---------------------------------------------------------------- espaço
    fun setSpaceMode(mode: SpaceMode) = edit { it.copy(spaceMode = mode.key) }

    fun addReferent() = edit {
        val n = it.referents.size
        it.copy(
            referents = it.referents + Referent(
                UUID.randomUUID().toString(), "", (0.2f + 0.15f * (n % 5)).coerceAtMost(0.9f), (0.3f + 0.2f * (n % 3)).coerceAtMost(0.9f), null
            )
        )
    }

    fun updateReferent(index: Int, referent: Referent) = edit { cur ->
        if (index !in cur.referents.indices) cur else cur.copy(referents = cur.referents.toMutableList().also { it[index] = referent })
    }

    fun removeReferent(index: Int) = edit { cur ->
        if (index !in cur.referents.indices) cur else {
            val id = cur.referents[index].id
            cur.copy(
                referents = cur.referents.filterIndexed { i, _ -> i != index },
                relations = cur.relations.filter { it.a != id && it.b != id }
            )
        }
    }

    fun moveReferentStart(id: String, x: Float, y: Float) = edit { cur ->
        cur.copy(referents = cur.referents.map { if (it.id == id) it.copy(startX = x, startY = y) else it })
    }

    fun setZone(id: String, zone: Zone?) = edit { cur ->
        cur.copy(referents = cur.referents.map { if (it.id == id) it.copy(zone = zone) else it })
    }

    fun addRelation() = edit { cur ->
        val a = cur.referents.getOrNull(0)?.id.orEmpty()
        val b = cur.referents.getOrNull(1)?.id.orEmpty()
        cur.copy(relations = cur.relations + Relation(UUID.randomUUID().toString(), a, RelationKind.LEFT_OF.key, b))
    }

    fun updateRelation(index: Int, relation: Relation) = edit { cur ->
        if (index !in cur.relations.indices) cur else cur.copy(relations = cur.relations.toMutableList().also { it[index] = relation })
    }

    fun removeRelation(index: Int) = edit { cur -> cur.copy(relations = cur.relations.filterIndexed { i, _ -> i != index }) }

    // ---------------------------------------------------------------- salvar
    fun save() {
        if (busy) return
        val cleaned = q.copy(
            hints = q.hints.map { it.trim() }.filter { it.isNotEmpty() },
            pieces = q.pieces.map { it.copy(label = it.label.trim(), category = it.category.trim()) },
            referents = q.referents.map { it.copy(label = it.label.trim()) }
        )
        viewModelScope.launch {
            busy = true
            try {
                grammar.saveQuestion(setId, cleaned, isNew)
                saved = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("Não foi possível salvar a questão.")
            } finally {
                busy = false
            }
        }
    }
}
