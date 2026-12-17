package br.com.estudos.app.ui.signs

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import br.com.estudos.app.data.ExtrasRepository
import br.com.estudos.app.data.SignEntity
import br.com.estudos.app.data.SignMediaEntity
import br.com.estudos.app.data.SignRepository
import br.com.estudos.app.data.StudyRepository
import br.com.estudos.app.domain.extras.ReviewQueue
import br.com.estudos.app.domain.signs.ClassCodes
import br.com.estudos.app.domain.signs.CompositeOptions
import br.com.estudos.app.domain.signs.PracticeMode
import br.com.estudos.app.domain.signs.PracticePlanner
import br.com.estudos.app.domain.signs.PracticeQuestion
import br.com.estudos.app.domain.signs.SignCategories
import br.com.estudos.app.domain.signs.SignOrigin
import br.com.estudos.app.domain.signs.SignType
import br.com.estudos.app.domain.signs.TextNorm
import br.com.estudos.app.ui.BaseViewModel
import kotlin.random.Random

enum class PracticePhase { SETUP, SESSION, DONE }

class PracticeViewModel(
    private val repo: StudyRepository,
    private val signs: SignRepository,
    private val folderId: String,
    private val extras: ExtrasRepository
) : BaseViewModel() {

    var phase by mutableStateOf(PracticePhase.SETUP)
        private set
    var loading by mutableStateOf(true)
        private set
    var folderName by mutableStateOf("")
        private set

    // ---- configuração
    var totalSigns by mutableStateOf(0)
        private set
    var newAvailable by mutableStateOf(0)
        private set
    var practiceAvailable by mutableStateOf(0)
        private set
    var staleAvailable by mutableStateOf(0)
        private set
    var wantNew by mutableStateOf(0)
    var wantPractice by mutableStateOf(0)
    var wantStale by mutableStateOf(0)
    var mode by mutableStateOf(PracticeMode.MIXED)

    // ---- sessão
    var questions by mutableStateOf<List<PracticeQuestion>>(emptyList())
        private set
    var index by mutableStateOf(0)
        private set
    var showIntro by mutableStateOf(false)
        private set
    var firstTryCorrect by mutableStateOf(0)
        private set
    var learnedNow by mutableStateOf(0)
        private set
    val wrongIds = mutableStateListOf<String>()
    var mediaBySign by mutableStateOf<Map<String, List<SignMediaEntity>>>(emptyMap())
        private set

    private var allSigns: List<SignEntity> = emptyList()
    private var universe: List<SignEntity> = emptyList()
    private var classesById: Map<String, Set<Int>> = emptyMap()
    private var labels: Map<String, String> = emptyMap()

    /** Nome de um sinal para mostrar nas combinações; homônimos ganham o contexto para se distinguirem. */
    fun labelOf(id: String): String = labels[id] ?: "(sinal removido)"

    val current: PracticeQuestion? get() = questions.getOrNull(index)

    init {
        launchSafely("Não foi possível carregar os sinais.") { refresh() }
    }

    private suspend fun refresh() {
        loading = true
        if (isFocused) {
            refreshFocused()
            return
        }
        folderName = repo.getFolder(folderId)?.name.orEmpty()
        mediaBySign = signs.getMedia(folderId).groupBy { it.signId }
        // Sinais sem foto/vídeo (ex.: importados de um TXT) não entram na prática.
        allSigns = signs.getSigns(folderId).filter { !mediaBySign[it.id].isNullOrEmpty() }
        universe = signs.getAllSigns()
        classesById = signs.getMeaningsOfFolder(folderId).groupBy { it.signId }
            .mapValues { (_, list) -> list.flatMap { ClassCodes.parse(it.classCodes).valid }.toSet() }
        labels = labelsFor(universe)
        applyCategories()
        phase = PracticePhase.SETUP
        loading = false
    }

    private fun labelsFor(list: List<SignEntity>): Map<String, String> {
        val nameCount = list.groupingBy { TextNorm.normalize(it.name) }.eachCount()
        return list.associate { s ->
            val dup = (nameCount[TextNorm.normalize(s.name)] ?: 0) > 1
            s.id to if (dup) s.name + " (" + s.contextText.trim().ifEmpty { "outro sinal" } + ")" else s.name
        }
    }

    private fun applyCategories() {
        val categories = SignCategories.categorize(allSigns, System.currentTimeMillis())
        totalSigns = allSigns.size
        newAvailable = categories.newSigns.size
        practiceAvailable = categories.practice.size
        staleAvailable = categories.stale.size
        wantNew = minOf(5, PracticePlanner.maxFor(newAvailable))
        wantPractice = minOf(10, PracticePlanner.maxFor(practiceAvailable))
        wantStale = minOf(5, PracticePlanner.maxFor(staleAvailable))
    }

    private val isFocused: Boolean
        get() = folderId == ReviewQueue.PRACTICE_REVIEW || folderId.startsWith(ReviewQueue.PRACTICE_ONE_PREFIX)

    /**
     * "Revisar agora" e "Sinal do dia": pratica só os sinais escolhidos. As alternativas erradas
     * vêm de todos os sinais com foto ou vídeo, de qualquer pasta. Começa direto, sem a tela de ajustes.
     */
    private suspend fun refreshFocused() {
        val now = System.currentTimeMillis()
        val pool = signs.getAllSigns()
        mediaBySign = signs.getAllMedia().groupBy { it.signId }
        allSigns = pool.filter { !mediaBySign[it.id].isNullOrEmpty() }
        universe = pool
        classesById = signs.getAllMeanings().groupBy { it.signId }
            .mapValues { (_, list) -> list.flatMap { ClassCodes.parse(it.classCodes).valid }.toSet() }
        labels = labelsFor(pool)
        val focusIds: Set<String>
        if (folderId == ReviewQueue.PRACTICE_REVIEW) {
            folderName = "Revisar agora"
            focusIds = extras.reviewItems(now).map { it.sign.id }.toSet()
        } else {
            val id = folderId.removePrefix(ReviewQueue.PRACTICE_ONE_PREFIX)
            folderName = pool.firstOrNull { it.id == id }?.name.orEmpty().ifBlank { "Sinal do dia" }
            focusIds = setOf(id)
        }
        applyCategories()
        val noOptions = mutableListOf<String>()
        val plan = allSigns.filter { it.id in focusIds }.shuffled().mapNotNull { s ->
            val options = PracticePlanner.buildOptions(s, allSigns, Random.Default)
            if (options.size < 2) {
                null
            } else {
                val origin = when {
                    !s.learned -> SignOrigin.NEW
                    SignCategories.isStale(s, now) -> SignOrigin.STALE
                    else -> SignOrigin.PRACTICE
                }
                val direction = if (Random.Default.nextBoolean()) PracticeMode.SIGN_TO_NAME else PracticeMode.NAME_TO_SIGN
                withComposite(PracticeQuestion(s, origin, direction, options), noOptions)
            }
        }
        phase = PracticePhase.SETUP
        loading = false
        if (plan.isEmpty()) {
            toast("Nada para praticar agora. O sinal precisa ter foto ou vídeo, e é preciso ter outros sinais com mídia para as alternativas.")
            return
        }
        if (noOptions.isNotEmpty()) {
            toast("Sem combinações suficientes para " + noOptions.distinct().joinToString(", ") { "\"$it\"" } + ". Essas perguntas usam as alternativas comuns.")
        }
        begin(plan)
    }

    private fun begin(plan: List<PracticeQuestion>) {
        questions = plan
        index = 0
        firstTryCorrect = 0
        learnedNow = 0
        wrongIds.clear()
        showIntro = plan[0].origin == SignOrigin.NEW
        phase = PracticePhase.SESSION
    }

    val canStart: Boolean
        get() = totalSigns >= 2 && (wantNew + wantPractice + wantStale) > 0

    fun start() {
        if (totalSigns < 2) {
            toast("Cadastre pelo menos 2 sinais para praticar.")
            return
        }
        val noOptions = mutableListOf<String>()
        val plan = PracticePlanner.plan(
            allSigns, wantNew, wantPractice, wantStale, mode, System.currentTimeMillis(), Random.Default
        ).filter { q -> !mediaBySign[q.sign.id].isNullOrEmpty() }
            .map { q -> withComposite(q, noOptions) }
        if (noOptions.isNotEmpty()) {
            toast(
                "Sem combinações suficientes para " + noOptions.distinct().joinToString(", ") { "\"$it\"" } +
                    ". Essas perguntas usam as alternativas comuns."
            )
        }
        if (plan.isEmpty()) {
            toast("Escolha pelo menos 1 sinal para praticar.")
            return
        }
        begin(plan)
    }

    /** Sinal composto: troca as alternativas por 4 combinações de componentes, quando houver material para isso. */
    private fun withComposite(q: PracticeQuestion, noOptions: MutableList<String>): PracticeQuestion {
        if (SignType.from(q.sign.type) != SignType.COMPOUND || q.sign.componentIds.isEmpty()) return q
        val built = CompositeOptions.build(q.sign, q.sign.componentIds, universe, classesById, Random.Default)
        if (built == null) {
            noOptions.add(q.sign.name)
            return q
        }
        return q.copy(composite = built)
    }

    fun continueFromIntro() {
        showIntro = false
    }

    fun choose(option: SignEntity) {
        val question = current ?: return
        if (option.id in wrongIds) return
        if (option.id != question.sign.id) {
            wrongIds.add(option.id)
            return
        }
        finishCorrect(question)
    }

    /** Escolha de uma combinação (sinal composto). Errada fica cinza; certa avança. */
    fun chooseComposite(optionIndex: Int) {
        val question = current ?: return
        val composite = question.composite ?: return
        val key = "c$optionIndex"
        if (key in wrongIds) return
        if (optionIndex != composite.correctIndex) {
            wrongIds.add(key)
            return
        }
        finishCorrect(question)
    }

    private fun finishCorrect(question: PracticeQuestion) {
        val firstTry = wrongIds.isEmpty()
        val becomesLearned = firstTry && question.origin == SignOrigin.NEW
        if (firstTry) firstTryCorrect++
        if (becomesLearned) learnedNow++
        val signId = question.sign.id
        launchSafely("Não foi possível registrar a prática.") {
            signs.recordPractice(signId, firstTry, markLearned = question.origin == SignOrigin.NEW)
        }
        advance()
    }

    private fun advance() {
        wrongIds.clear()
        val next = index + 1
        if (next >= questions.size) {
            index = questions.size
            phase = PracticePhase.DONE
            val total = questions.size
            val correct = firstTryCorrect
            val title = folderName.ifBlank { "Sinais" }
            launchSafely("Não foi possível guardar o histórico.") {
                signs.recordSession("SIGNS", title, total, correct)
            }
        } else {
            index = next
            showIntro = questions[next].origin == SignOrigin.NEW
        }
    }

    fun backToSetup() {
        launchSafely("Não foi possível carregar os sinais.") { refresh() }
    }
}
