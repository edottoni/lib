package br.com.estudos.app.domain.signs

import br.com.estudos.app.data.SignEntity
import java.text.Normalizer
import kotlin.random.Random

object FolderKind {
    const val NORMAL = "NORMAL"
    const val SIGNS = "SIGNS"
    const val GRAMMAR = "GRAMMAR"
}

enum class SignType(val label: String) {
    SIMPLE("Simples"),
    COMPOUND("Composto");

    companion object {
        fun from(value: String): SignType = values().firstOrNull { it.name == value } ?: SIMPLE
    }
}

enum class SignOrganization(val label: String) {
    CONTEXT("Por contexto"),
    ALPHA("Ordem alfabética"),
    LEARNING("Ordem de aprendizado"),
    TYPE("Simples e compostos");

    companion object {
        fun from(value: String): SignOrganization = values().firstOrNull { it.name == value } ?: ALPHA
    }
}

object SignRules {
    const val DAY_MS = 24L * 60L * 60L * 1000L

    /** A barra de nível considera os acertos dos últimos 30 dias. */
    const val LEVEL_PERIOD_MS = 30L * DAY_MS

    /** 10 acertos (de primeira) no período = barra cheia. */
    const val LEVEL_TARGET = 10

    /** Aprendido e sem prática por 6 meses = "não vejo há um tempo". */
    const val STALE_AFTER_MS = 180L * DAY_MS

    /** Máximo de sinais por grupo na prática (cada barra deslizante). */
    const val MAX_PER_GROUP = 50

    fun level(correctInPeriod: Int): Float = (correctInPeriod.toFloat() / LEVEL_TARGET).coerceIn(0f, 1f)
}

object TextNorm {
    private val MARKS = Regex("\\p{Mn}+")

    /** Minúsculas e sem acentos: "Ação" -> "acao". */
    fun normalize(text: String): String =
        MARKS.replace(Normalizer.normalize(text.trim().lowercase(), Normalizer.Form.NFD), "")
}

object SignSearch {
    fun score(name: String, contextText: String, query: String): Int {
        val q = TextNorm.normalize(query)
        if (q.isEmpty()) return 0
        val n = TextNorm.normalize(name)
        val c = TextNorm.normalize(contextText)
        return when {
            n == q -> 100
            n.startsWith(q) -> 80
            n.split(' ', '-').any { it.startsWith(q) } -> 60
            n.contains(q) -> 40
            c.contains(q) -> 20
            else -> 0
        }
    }

    /** Sinais que correspondem à busca, do que mais corresponde para o que menos corresponde. */
    fun search(signs: List<SignEntity>, query: String): List<SignEntity> =
        signs.map { it to score(it.name, it.contextText, query) }
            .filter { it.second > 0 }
            .sortedWith(
                compareByDescending<Pair<SignEntity, Int>> { it.second }
                    .thenBy { TextNorm.normalize(it.first.name) }
            )
            .map { it.first }
}

data class SignGroup(val title: String, val signs: List<SignEntity>)

object SignOrganizer {
    fun group(signs: List<SignEntity>, organization: SignOrganization): List<SignGroup> {
        val byName = compareBy<SignEntity> { TextNorm.normalize(it.name) }
        return when (organization) {
            SignOrganization.ALPHA ->
                signs.sortedWith(byName).groupBy { letterOf(it.name) }.map { SignGroup(it.key, it.value) }

            SignOrganization.CONTEXT -> {
                val withContext = signs.filter { it.contextText.isNotBlank() }
                    .groupBy { TextNorm.normalize(it.contextText) }
                val groups = withContext.entries.sortedBy { it.key }.map { entry ->
                    SignGroup(entry.value.first().contextText.trim(), entry.value.sortedWith(byName))
                }
                val without = signs.filter { it.contextText.isBlank() }
                if (without.isEmpty()) groups else groups + SignGroup("Sem contexto", without.sortedWith(byName))
            }

            SignOrganization.LEARNING -> {
                val learned = signs.filter { it.learned }.sortedBy { it.learnedAt ?: it.createdAt }
                val notLearned = signs.filter { !it.learned }.sortedBy { it.createdAt }
                val result = mutableListOf<SignGroup>()
                if (learned.isNotEmpty()) result.add(SignGroup("Aprendidos (na ordem em que aprendi)", learned))
                if (notLearned.isNotEmpty()) result.add(SignGroup("Ainda não aprendidos", notLearned))
                result
            }

            SignOrganization.TYPE -> {
                val simple = signs.filter { SignType.from(it.type) == SignType.SIMPLE }.sortedWith(byName)
                val compound = signs.filter { SignType.from(it.type) == SignType.COMPOUND }.sortedWith(byName)
                val result = mutableListOf<SignGroup>()
                if (simple.isNotEmpty()) result.add(SignGroup("Sinais simples", simple))
                if (compound.isNotEmpty()) result.add(SignGroup("Sinais compostos", compound))
                result
            }
        }
    }

    private fun letterOf(name: String): String {
        val c = TextNorm.normalize(name).firstOrNull()
        return if (c != null && c.isLetter()) c.uppercaseChar().toString() else "#"
    }
}

data class SignCategories(
    val newSigns: List<SignEntity>,
    val practice: List<SignEntity>,
    val stale: List<SignEntity>
) {
    companion object {
        /** Aprendido, mas sem prática há 6 meses. */
        fun isStale(sign: SignEntity, now: Long): Boolean {
            if (!sign.learned) return false
            val last = sign.lastPracticedAt ?: sign.learnedAt ?: sign.createdAt
            return now - last > SignRules.STALE_AFTER_MS
        }

        fun categorize(signs: List<SignEntity>, now: Long): SignCategories {
            val newSigns = signs.filter { !it.learned }
            val learned = signs.filter { it.learned }
            val stale = learned.filter { isStale(it, now) }
            val practice = learned.filter { !isStale(it, now) }
            return SignCategories(newSigns, practice, stale)
        }
    }
}

enum class PracticeMode { SIGN_TO_NAME, NAME_TO_SIGN, MIXED }

enum class SignOrigin { NEW, PRACTICE, STALE }

/** `options` inclui o sinal correto e já vem embaralhado. `direction` nunca é MIXED. */
data class PracticeQuestion(
    val sign: SignEntity,
    val origin: SignOrigin,
    val direction: PracticeMode,
    val options: List<SignEntity>,
    /** Só em sinais compostos: 4 combinações de componentes (uma correta). Quando existe, substitui [options]. */
    val composite: CompositeResult? = null
)

object PracticePlanner {
    fun maxFor(available: Int): Int = minOf(SignRules.MAX_PER_GROUP, available.coerceAtLeast(0))

    fun plan(
        all: List<SignEntity>,
        wantNew: Int,
        wantPractice: Int,
        wantStale: Int,
        mode: PracticeMode,
        now: Long,
        random: Random
    ): List<PracticeQuestion> {
        if (all.size < 2) return emptyList()
        val categories = SignCategories.categorize(all, now)
        val picked = mutableListOf<Pair<SignEntity, SignOrigin>>()
        categories.newSigns.shuffled(random).take(wantNew.coerceAtLeast(0))
            .forEach { picked.add(it to SignOrigin.NEW) }
        categories.practice.shuffled(random).take(wantPractice.coerceAtLeast(0))
            .forEach { picked.add(it to SignOrigin.PRACTICE) }
        categories.stale.shuffled(random).take(wantStale.coerceAtLeast(0))
            .forEach { picked.add(it to SignOrigin.STALE) }

        return picked.shuffled(random).mapNotNull { (sign, origin) ->
            val direction = when (mode) {
                PracticeMode.SIGN_TO_NAME -> PracticeMode.SIGN_TO_NAME
                PracticeMode.NAME_TO_SIGN -> PracticeMode.NAME_TO_SIGN
                PracticeMode.MIXED ->
                    if (random.nextBoolean()) PracticeMode.SIGN_TO_NAME else PracticeMode.NAME_TO_SIGN
            }
            val options = buildOptions(sign, all, random)
            if (options.size < 2) null else PracticeQuestion(sign, origin, direction, options)
        }
    }

    /** Até 3 alternativas erradas (preferindo sinais já aprendidos) + o sinal correto, embaralhados. */
    fun buildOptions(sign: SignEntity, all: List<SignEntity>, random: Random): List<SignEntity> {
        val ownName = TextNorm.normalize(sign.name)
        val others = all.filter { it.id != sign.id && TextNorm.normalize(it.name) != ownName }
        val preferred = others.filter { it.learned }.shuffled(random)
        val rest = others.filter { !it.learned }.shuffled(random)
        val distractors = (preferred + rest).distinctBy { TextNorm.normalize(it.name) }.take(3)
        return (distractors + sign).shuffled(random)
    }
}
