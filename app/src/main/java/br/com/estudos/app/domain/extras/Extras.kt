package br.com.estudos.app.domain.extras

import br.com.estudos.app.data.PracticeSessionEntity
import br.com.estudos.app.data.SignEntity
import br.com.estudos.app.domain.signs.SignCategories
import br.com.estudos.app.domain.signs.SignRules
import br.com.estudos.app.domain.signs.TextNorm

// ============================================================ Revisar agora

data class ReviewItem(val sign: SignEntity, val reasons: List<String>)

/**
 * Fila "Revisar agora". Um sinal entra por um destes motivos:
 *  - errou numa prática nos últimos 14 dias;
 *  - é aprendido e está sem prática há mais de 6 meses (regra já usada na prática de sinais).
 * Quem tem os dois motivos vem primeiro. A fórmula do nível de prática não é alterada.
 */
object ReviewQueue {
    const val MISTAKE_WINDOW_MS = 14L * SignRules.DAY_MS
    const val REASON_MISTAKE = "Errou numa prática nos últimos 14 dias"
    const val REASON_STALE = "Aprendido, sem prática há mais de 6 meses"

    /** Valor de folderId da rota de prática que significa "praticar a fila de revisão". */
    const val PRACTICE_REVIEW = "__review__"

    /** Prefixo do folderId da rota de prática que significa "praticar um único sinal". */
    const val PRACTICE_ONE_PREFIX = "__one__"

    fun practiceOne(signId: String): String = PRACTICE_ONE_PREFIX + signId

    fun build(signs: List<SignEntity>, recentMistakeIds: Set<String>, now: Long): List<ReviewItem> {
        val items = signs.mapNotNull { s ->
            val reasons = mutableListOf<String>()
            if (s.id in recentMistakeIds) reasons.add(REASON_MISTAKE)
            if (SignCategories.isStale(s, now)) reasons.add(REASON_STALE)
            if (reasons.isEmpty()) null else ReviewItem(s, reasons)
        }
        return items.sortedWith(
            compareByDescending<ReviewItem> { it.reasons.size }
                .thenBy { it.sign.lastPracticedAt ?: it.sign.learnedAt ?: it.sign.createdAt }
                .thenBy { it.sign.name.lowercase() }
        )
    }
}

// ============================================================ Sinal do dia

object SignOfDay {
    /**
     * Escolhe o sinal do dia só com dados locais. Prefere um sinal da fila de revisão; sem fila, usa qualquer sinal.
     * O resultado é o mesmo durante o dia inteiro ([epochDay] = dias desde 1970 no fuso do aparelho).
     */
    fun pick(review: List<ReviewItem>, all: List<SignEntity>, epochDay: Long): SignEntity? {
        val pool = if (review.isNotEmpty()) review.map { it.sign } else all
        if (pool.isEmpty()) return null
        val ordered = pool.sortedBy { it.id }
        return ordered[Math.floorMod(epochDay, ordered.size.toLong()).toInt()]
    }
}

// ============================================================ Busca geral offline

enum class SearchKind(val label: String) {
    SIGN("Sinais"),
    THEORY("Teoria"),
    VIDEO("Vídeos"),
    GRAMMAR("Gramática"),
    EXERCISE("Exercícios"),
    QUESTION("Questões")
}

/**
 * Item pesquisável. [ref] guarda o que a tela precisa para abrir o item:
 * pasta de Teoria (ou vazio para a raiz), "pastaGramatica|modo" ou ID do exercício.
 */
data class SearchDoc(
    val kind: SearchKind,
    val id: String,
    val title: String,
    val body: String = "",
    val ref: String = ""
)

data class SearchHit(val doc: SearchDoc, val score: Int)

object GlobalSearch {
    /** Todas as palavras da busca precisam aparecer no título ou no corpo, sem diferenciar acentos e maiúsculas. */
    fun search(query: String, docs: List<SearchDoc>, kinds: Set<SearchKind> = emptySet()): List<SearchHit> {
        val tokens = TextNorm.normalize(query).split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        return docs.asSequence()
            .filter { kinds.isEmpty() || it.kind in kinds }
            .mapNotNull { doc ->
                val title = TextNorm.normalize(doc.title)
                val body = TextNorm.normalize(doc.body)
                if (tokens.all { it in title || it in body }) SearchHit(doc, score(tokens, title)) else null
            }
            .sortedWith(compareByDescending<SearchHit> { it.score }.thenBy { it.doc.title.lowercase() })
            .toList()
    }

    private fun score(tokens: List<String>, title: String): Int =
        tokens.sumOf { token ->
            when {
                title == token -> 100
                title.startsWith(token) -> 60
                token in title -> 40
                else -> 10
            }
        }

    /** Trecho curto do corpo para mostrar na lista (sem quebras de linha). */
    fun snippet(body: String, max: Int = 90): String {
        val flat = body.replace(Regex("\\s+"), " ").trim()
        return if (flat.length <= max) flat else flat.take(max).trimEnd() + "…"
    }
}

// ============================================================ Histórico

data class AreaStats(val area: String, val sessions: Int, val total: Int, val correct: Int) {
    val percent: Int get() = if (total == 0) 0 else correct * 100 / total
}

data class DayPoint(val daysAgo: Int, val sessions: Int, val total: Int, val correct: Int) {
    val percent: Int get() = if (total == 0) 0 else correct * 100 / total
}

data class HistorySummary(
    val sessions: Int,
    val total: Int,
    val correct: Int,
    val byArea: List<AreaStats>,
    /** Só tem itens quando há dados suficientes (veja [HistoryStats.MIN_SESSIONS_FOR_EVOLUTION]). */
    val evolution: List<DayPoint>
) {
    val percent: Int get() = if (total == 0) 0 else correct * 100 / total
}

object HistoryStats {
    const val MIN_SESSIONS_FOR_EVOLUTION = 3
    const val MIN_DAYS_FOR_EVOLUTION = 2
    const val EVOLUTION_DAYS = 7
    const val DAY_MS = 86_400_000L

    fun areaLabel(area: String): String = when (area) {
        "SIGNS" -> "Sinais"
        "GRAMMAR" -> "Gramática"
        "EXERCISE" -> "Exercícios"
        else -> area
    }

    /** [offsetMs] é o deslocamento do fuso do aparelho em relação ao UTC. */
    fun summarize(sessions: List<PracticeSessionEntity>, now: Long, offsetMs: Long): HistorySummary {
        val byArea = sessions.groupBy { it.area }
            .map { (area, list) -> AreaStats(area, list.size, list.sumOf { it.total }, list.sumOf { it.correct }) }
            .sortedBy { areaLabel(it.area) }
        val today = Math.floorDiv(now + offsetMs, DAY_MS)
        val recent = sessions.filter { today - Math.floorDiv(it.finishedAt + offsetMs, DAY_MS) in 0 until EVOLUTION_DAYS }
        val points = recent.groupBy { today - Math.floorDiv(it.finishedAt + offsetMs, DAY_MS) }
            .map { (ago, list) -> DayPoint(ago.toInt(), list.size, list.sumOf { it.total }, list.sumOf { it.correct }) }
            .sortedByDescending { it.daysAgo }
        val enough = recent.size >= MIN_SESSIONS_FOR_EVOLUTION && points.size >= MIN_DAYS_FOR_EVOLUTION
        return HistorySummary(
            sessions = sessions.size,
            total = sessions.sumOf { it.total },
            correct = sessions.sumOf { it.correct },
            byArea = byArea,
            evolution = if (enough) points else emptyList()
        )
    }

    fun dayLabel(daysAgo: Int): String = when (daysAgo) {
        0 -> "Hoje"
        1 -> "Ontem"
        else -> "Há $daysAgo dias"
    }
}
