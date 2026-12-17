package br.com.estudos.app.ui.grammar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import br.com.estudos.app.data.GrammarRepository
import br.com.estudos.app.domain.grammar.Difficulty
import br.com.estudos.app.domain.grammar.Evaluation
import br.com.estudos.app.domain.grammar.GrammarEvaluator
import br.com.estudos.app.domain.grammar.GrammarPlanner
import br.com.estudos.app.domain.grammar.GrammarSessionItem
import br.com.estudos.app.domain.grammar.PoolQuestion
import br.com.estudos.app.ui.BaseViewModel
import kotlinx.coroutines.flow.first
import kotlin.random.Random

data class SetPick(val id: String, val name: String, val difficulty: String, val total: Int, val complete: Int)

class GrammarPracticeSetupViewModel(
    private val grammar: GrammarRepository,
    private val folderId: String,
    private val modeKey: String
) : BaseViewModel() {
    var loading by mutableStateOf(true)
        private set
    var sets by mutableStateOf<List<SetPick>>(emptyList())
        private set
    var availableEasy by mutableStateOf(0)
        private set
    var availableMedium by mutableStateOf(0)
        private set
    var availableHard by mutableStateOf(0)
        private set
    var wantEasy by mutableStateOf(0)
    var wantMedium by mutableStateOf(0)
    var wantHard by mutableStateOf(0)
    var allowRetry by mutableStateOf(false)

    init {
        launchSafely("Não foi possível carregar os exercícios.") {
            val modeId = grammar.modeId(folderId, modeKey)
            if (modeId != null) {
                val pool = grammar.poolOfMode(modeId)
                availableEasy = GrammarPlanner.available(pool, Difficulty.EASY)
                availableMedium = GrammarPlanner.available(pool, Difficulty.MEDIUM)
                availableHard = GrammarPlanner.available(pool, Difficulty.HARD)
                wantEasy = minOf(5, availableEasy)
                wantMedium = minOf(5, availableMedium)
                wantHard = minOf(5, availableHard)
                sets = grammar.observeSets(modeId).first().map { s ->
                    SetPick(s.set.id, s.set.name, s.set.difficulty, s.questionCount, grammar.poolOfSet(s.set.id).size)
                }
            }
            loading = false
        }
    }
}

class GrammarPlayViewModel(
    private val grammar: GrammarRepository,
    private val folderId: String,
    private val modeKey: String,
    private val setId: String?,
    private val easy: Int,
    private val medium: Int,
    private val hard: Int,
    val allowRetry: Boolean
) : BaseViewModel() {
    var loading by mutableStateOf(true)
        private set
    var empty by mutableStateOf(false)
        private set
    var title by mutableStateOf("Prática")
        private set
    var session by mutableStateOf<List<GrammarSessionItem>>(emptyList())
        private set
    var index by mutableStateOf(0)
        private set
    val answer = mutableStateListOf<String>()
    var positions by mutableStateOf<Map<String, Pair<Float, Float>>>(emptyMap())
        private set
    private var moved: Set<String> = emptySet()
    var checked by mutableStateOf(false)
        private set
    var evaluation by mutableStateOf<Evaluation?>(null)
        private set
    val results = mutableStateListOf<Boolean?>()
    var hintsShown by mutableStateOf(0)
        private set
    var finished by mutableStateOf(false)
        private set

    private var base: List<PoolQuestion> = emptyList()
    private var recorded = false
    private var shuffleQuestions = true
    private val random = Random.Default

    val current: GrammarSessionItem? get() = session.getOrNull(index)

    init {
        launchSafely("Não foi possível abrir a prática.") {
            val modeId = grammar.modeId(folderId, modeKey)
            if (modeId != null) {
                if (setId != null) {
                    val set = grammar.getSet(setId)
                    title = set?.name ?: "Exercício"
                    shuffleQuestions = set?.shuffleQuestions ?: true
                    base = grammar.poolOfSet(setId)
                } else {
                    title = "Treino misto"
                    val all = grammar.poolOfMode(modeId)
                    val picked = GrammarPlanner.mixed(all, easy, medium, hard, random)
                    base = picked.map { it.pool }
                }
            }
            if (base.isEmpty()) {
                empty = true
            } else {
                val items = if (setId != null) GrammarPlanner.forSet(base, shuffleQuestions, random) else GrammarPlanner.forQuestions(base, random)
                startRound(items)
            }
            loading = false
        }
    }

    private fun startRound(items: List<GrammarSessionItem>) {
        session = items
        index = 0
        results.clear()
        results.addAll(List(items.size) { null })
        finished = false
        recorded = false
        resetQuestion()
    }

    private fun resetQuestion() {
        answer.clear()
        positions = emptyMap()
        moved = emptySet()
        checked = false
        evaluation = null
        hintsShown = 0
    }

    fun addPiece(id: String) {
        if (checked || id in answer) return
        answer.add(id)
    }

    fun removeAt(i: Int) {
        if (!checked && i in answer.indices) answer.removeAt(i)
    }

    fun moveAnswer(from: Int, to: Int) {
        if (checked || from !in answer.indices || to !in answer.indices || from == to) return
        val item = answer.removeAt(from)
        answer.add(to, item)
    }

    fun movePosition(id: String, x: Float, y: Float) {
        if (checked) return
        positions = positions + (id to (x to y))
        moved = moved + id
    }

    fun showHint() {
        val hints = current?.pool?.question?.hints.orEmpty()
        if (hintsShown < hints.size) hintsShown++
    }

    fun check() {
        val item = current ?: return
        if (checked) return
        val q = item.pool.question
        if (q.evalSequence && answer.isEmpty()) {
            toast("Monte a frase tocando nas peças antes de verificar.")
            return
        }
        val result = GrammarEvaluator.evaluate(q, answer.toList(), positions, moved)
        evaluation = result
        checked = true
        if (index in results.indices) results[index] = result.correct
    }

    /** Só quando a prática foi configurada para permitir; o resultado já registrado como erro continua valendo. */
    fun retry() {
        if (allowRetry && checked && evaluation?.correct == false) {
            val keep = if (index in results.indices) results[index] else null
            resetQuestion()
            if (index in results.indices) results[index] = keep
        }
    }

    fun next() {
        if (!checked) return
        if (index < session.size - 1) {
            index++
            resetQuestion()
        } else {
            finished = true
            recordOnce()
        }
    }

    /** Grava o resumo da prática uma única vez por rodada. */
    private fun recordOnce() {
        if (recorded) return
        recorded = true
        val total = results.size
        val correct = results.count { it == true }
        val name = title
        launchSafely("Não foi possível guardar o histórico.") {
            grammar.recordSession("GRAMMAR", name, total, correct)
        }
    }

    fun redoAll() {
        val items = if (setId != null) GrammarPlanner.forSet(base, shuffleQuestions, random) else GrammarPlanner.forQuestions(base.shuffled(random), random)
        startRound(items)
    }

    fun redoWrong() {
        val wrong = session.filterIndexed { i, _ -> results.getOrNull(i) == false }.map { it.pool }
        if (wrong.isEmpty()) return
        startRound(GrammarPlanner.forQuestions(wrong, random))
    }

    val correctCount: Int get() = results.count { it == true }
    val wrongCount: Int get() = results.count { it == false }
}
