package br.com.estudos.app.domain.extras

import br.com.estudos.app.data.PracticeSessionEntity
import br.com.estudos.app.data.SignEntity
import br.com.estudos.app.domain.signs.SignRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtrasTest {
    private val now = 1_800_000_000_000L
    private val day = SignRules.DAY_MS

    private fun sign(
        id: String,
        name: String = id,
        learned: Boolean = false,
        lastPracticedAt: Long? = null,
        createdAt: Long = 0L
    ) = SignEntity(
        id = id, folderId = "f", name = name, contextText = "", type = "SIMPLE",
        componentIds = emptyList(), learned = learned, learnedAt = if (learned) createdAt else null,
        lastPracticedAt = lastPracticedAt, createdAt = createdAt
    )

    private fun session(area: String, finishedAt: Long, total: Int, correct: Int) =
        PracticeSessionEntity("s$finishedAt$area", area, "t", finishedAt, total, correct, total - correct)

    // ------------------------------------------------------------ revisão
    @Test
    fun reviewQueueHasMistakesAndStaleSignsWithReasons() {
        val mistake = sign("a", learned = true, lastPracticedAt = now - day)
        val stale = sign("b", learned = true, lastPracticedAt = now - 200 * day)
        val fine = sign("c", learned = true, lastPracticedAt = now - 2 * day)
        val newOne = sign("d", learned = false, createdAt = now - 300 * day)
        val queue = ReviewQueue.build(listOf(mistake, stale, fine, newOne), setOf("a"), now)
        assertEquals(listOf("a", "b"), queue.map { it.sign.id }.sorted())
        assertEquals(listOf(ReviewQueue.REASON_MISTAKE), queue.first { it.sign.id == "a" }.reasons)
        assertEquals(listOf(ReviewQueue.REASON_STALE), queue.first { it.sign.id == "b" }.reasons)
    }

    @Test
    fun reviewQueuePutsSignsWithTwoReasonsFirst() {
        val both = sign("x", learned = true, lastPracticedAt = now - 250 * day)
        val onlyMistake = sign("y", learned = true, lastPracticedAt = now - day)
        val queue = ReviewQueue.build(listOf(onlyMistake, both), setOf("x", "y"), now)
        assertEquals("x", queue.first().sign.id)
        assertEquals(2, queue.first().reasons.size)
    }

    @Test
    fun reviewQueueIsEmptyWhenNothingNeedsReview() {
        val queue = ReviewQueue.build(listOf(sign("a", learned = true, lastPracticedAt = now)), emptySet(), now)
        assertTrue(queue.isEmpty())
    }

    @Test
    fun practiceOneBuildsTheFolderKey() {
        assertEquals("__one__abc", ReviewQueue.practiceOne("abc"))
    }

    // ------------------------------------------------------------ sinal do dia
    @Test
    fun signOfDayIsStableDuringTheDayAndChangesAcrossDays() {
        val all = listOf(sign("a"), sign("b"), sign("c"))
        val d1 = SignOfDay.pick(emptyList(), all, 20_000)
        assertEquals(d1, SignOfDay.pick(emptyList(), all, 20_000))
        val seen = (20_000L..20_002L).map { SignOfDay.pick(emptyList(), all, it)!!.id }.toSet()
        assertEquals(3, seen.size)
    }

    @Test
    fun signOfDayPrefersTheReviewQueue() {
        val all = listOf(sign("a"), sign("b"))
        val review = listOf(ReviewItem(sign("b"), listOf(ReviewQueue.REASON_STALE)))
        assertEquals("b", SignOfDay.pick(review, all, 123)!!.id)
    }

    @Test
    fun signOfDayIsNullWithoutSigns() {
        assertNull(SignOfDay.pick(emptyList(), emptyList(), 1))
    }

    // ------------------------------------------------------------ busca
    private val docs = listOf(
        SearchDoc(SearchKind.SIGN, "1", "Mãe", "família, mulher que tem filhos"),
        SearchDoc(SearchKind.SIGN, "2", "Casa", "lugar onde a mãe mora"),
        SearchDoc(SearchKind.THEORY, "3", "Expressões faciais", "A expressão muda o sentido da frase"),
        SearchDoc(SearchKind.VIDEO, "4", "Aula de Libras 1", ""),
        SearchDoc(SearchKind.EXERCISE, "5", "Saudações", "")
    )

    @Test
    fun searchIgnoresAccentsAndCaseAndRanksTitleFirst() {
        val hits = GlobalSearch.search("MAE", docs)
        assertEquals(listOf("1", "2"), hits.map { it.doc.id })
    }

    @Test
    fun searchRequiresAllWords() {
        assertEquals(listOf("2"), GlobalSearch.search("mae lugar", docs).map { it.doc.id })
        assertTrue(GlobalSearch.search("mae banana", docs).isEmpty())
    }

    @Test
    fun searchCanFilterByKind() {
        val hits = GlobalSearch.search("a", docs, setOf(SearchKind.VIDEO))
        assertEquals(listOf("4"), hits.map { it.doc.id })
    }

    @Test
    fun blankQueryReturnsNothing() {
        assertTrue(GlobalSearch.search("   ", docs).isEmpty())
    }

    @Test
    fun snippetIsShortAndSingleLine() {
        val text = "linha um\n\nlinha   dois " + "x".repeat(200)
        val s = GlobalSearch.snippet(text, 30)
        assertTrue(s.length <= 31)
        assertTrue(!s.contains("\n"))
        assertTrue(s.startsWith("linha um linha dois"))
    }

    // ------------------------------------------------------------ histórico
    @Test
    fun summaryCountsTotalsAndAreas() {
        val list = listOf(
            session("SIGNS", now, 10, 8),
            session("SIGNS", now - day, 5, 5),
            session("GRAMMAR", now, 4, 1)
        )
        val s = HistoryStats.summarize(list, now, 0L)
        assertEquals(3, s.sessions)
        assertEquals(19, s.total)
        assertEquals(14, s.correct)
        assertEquals(73, s.percent)
        assertEquals(listOf("GRAMMAR", "SIGNS"), s.byArea.map { it.area })
        assertEquals(2, s.byArea.first { it.area == "SIGNS" }.sessions)
    }

    @Test
    fun evolutionNeedsEnoughSessionsAndDays() {
        val oneDay = listOf(session("SIGNS", now, 5, 5), session("SIGNS", now + 1, 5, 4), session("SIGNS", now + 2, 5, 3))
        assertTrue(HistoryStats.summarize(oneDay, now + 3, 0L).evolution.isEmpty())
        val twoDays = oneDay + session("SIGNS", now - day, 5, 2)
        val ev = HistoryStats.summarize(twoDays, now + 3, 0L).evolution
        assertEquals(2, ev.size)
        assertEquals(1, ev.first().daysAgo)
    }

    @Test
    fun noSessionsMeansEmptySummary() {
        val s = HistoryStats.summarize(emptyList(), now, 0L)
        assertEquals(0, s.sessions)
        assertEquals(0, s.percent)
        assertTrue(s.evolution.isEmpty())
        assertNotNull(s.byArea)
    }

    @Test
    fun dayLabels() {
        assertEquals("Hoje", HistoryStats.dayLabel(0))
        assertEquals("Ontem", HistoryStats.dayLabel(1))
        assertEquals("Há 4 dias", HistoryStats.dayLabel(4))
    }
}
