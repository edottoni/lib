package br.com.estudos.app.domain.signs

import br.com.estudos.app.data.SignEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SignLogicTest {
    private val now = 1_800_000_000_000L
    private val day = SignRules.DAY_MS

    private fun sign(
        id: String,
        name: String,
        learned: Boolean = false,
        learnedAt: Long? = null,
        lastPracticedAt: Long? = null,
        createdAt: Long = 0L,
        context: String = "",
        type: String = "SIMPLE"
    ) = SignEntity(
        id = id, folderId = "f", name = name, contextText = context, type = type,
        componentIds = emptyList(), learned = learned, learnedAt = learnedAt,
        lastPracticedAt = lastPracticedAt, createdAt = createdAt
    )

    @Test
    fun normalizeRemovesAccentsAndCase() {
        assertEquals("acao", TextNorm.normalize("  Ação "))
        assertEquals("mae", TextNorm.normalize("MÃE"))
    }

    @Test
    fun searchRanksBestMatchFirstAndDropsNonMatches() {
        val a = sign("a", "Pai da mãe")
        val b = sign("b", "Mãe")
        val c = sign("c", "Mãe e pai")
        val d = sign("d", "Casa", context = "Família da mãe")
        val e = sign("e", "Rua")
        val result = SignSearch.search(listOf(a, b, c, d, e), "mae")
        assertEquals(listOf("b", "c", "a", "d"), result.map { it.id })
    }

    @Test
    fun blankQueryFindsNothing() {
        assertTrue(SignSearch.search(listOf(sign("a", "Mãe")), "  ").isEmpty())
    }

    @Test
    fun alphabeticalGroupsByFirstLetterIgnoringAccents() {
        val groups = SignOrganizer.group(
            listOf(sign("1", "Beta"), sign("2", "alfa"), sign("3", "Álamo")),
            SignOrganization.ALPHA
        )
        assertEquals(listOf("A", "B"), groups.map { it.title })
        assertEquals(listOf("3", "2"), groups[0].signs.map { it.id })
    }

    @Test
    fun contextGroupsMergeAccentVariantsAndPutNoContextLast() {
        val groups = SignOrganizer.group(
            listOf(
                sign("1", "Pai", context = "Família"),
                sign("2", "Mãe", context = "familia"),
                sign("3", "Sol"),
                sign("4", "Rio", context = "Cidades")
            ),
            SignOrganization.CONTEXT
        )
        assertEquals(listOf("Cidades", "Família", "Sem contexto"), groups.map { it.title })
        assertEquals(2, groups[1].signs.size)
    }

    @Test
    fun learningOrderPutsLearnedFirstByLearnedAt() {
        val groups = SignOrganizer.group(
            listOf(
                sign("1", "A", learned = true, learnedAt = 50),
                sign("2", "B", learned = true, learnedAt = 10),
                sign("3", "C", createdAt = 5)
            ),
            SignOrganization.LEARNING
        )
        assertEquals(2, groups.size)
        assertEquals(listOf("2", "1"), groups[0].signs.map { it.id })
        assertEquals(listOf("3"), groups[1].signs.map { it.id })
    }

    @Test
    fun typeGroupsSeparateSimpleAndCompound() {
        val groups = SignOrganizer.group(
            listOf(sign("1", "A"), sign("2", "B", type = "COMPOUND")),
            SignOrganization.TYPE
        )
        assertEquals(listOf("Sinais simples", "Sinais compostos"), groups.map { it.title })
    }

    @Test
    fun newSignIsNotLearnedAndLearnedBecomesStaleAfterSixMonths() {
        val fresh = sign("n", "Novo")
        val recent = sign("r", "Recente", learned = true, learnedAt = now - 300 * day, lastPracticedAt = now - 10 * day)
        val old = sign("o", "Antigo", learned = true, learnedAt = now - 300 * day, lastPracticedAt = now - 181 * day)
        val neverPracticed = sign("p", "SemPratica", learned = true, learnedAt = now - 200 * day)
        val cats = SignCategories.categorize(listOf(fresh, recent, old, neverPracticed), now)
        assertEquals(listOf("n"), cats.newSigns.map { it.id })
        assertEquals(listOf("r"), cats.practice.map { it.id })
        assertEquals(setOf("o", "p"), cats.stale.map { it.id }.toSet())
    }

    @Test
    fun levelGrowsWithPracticeAndCapsAtOne() {
        assertEquals(0f, SignRules.level(0), 0.0001f)
        assertEquals(0.5f, SignRules.level(5), 0.0001f)
        assertEquals(1f, SignRules.level(25), 0.0001f)
    }

    @Test
    fun sliderMaximumIsLimitedByAvailableSignsAndFifty() {
        assertEquals(0, PracticePlanner.maxFor(0))
        assertEquals(7, PracticePlanner.maxFor(7))
        assertEquals(50, PracticePlanner.maxFor(300))
    }

    @Test
    fun plannerRespectsRequestedAmountsAndAlwaysIncludesCorrectOption() {
        val all = listOf(
            sign("n1", "N1"), sign("n2", "N2"),
            sign("p1", "P1", learned = true, lastPracticedAt = now - day),
            sign("p2", "P2", learned = true, lastPracticedAt = now - day),
            sign("p3", "P3", learned = true, lastPracticedAt = now - day),
            sign("s1", "S1", learned = true, lastPracticedAt = now - 400 * day)
        )
        val plan = PracticePlanner.plan(all, 5, 5, 5, PracticeMode.MIXED, now, Random(7))
        assertEquals(6, plan.size)
        assertEquals(2, plan.count { it.origin == SignOrigin.NEW })
        assertEquals(3, plan.count { it.origin == SignOrigin.PRACTICE })
        assertEquals(1, plan.count { it.origin == SignOrigin.STALE })
        plan.forEach { q ->
            assertTrue(q.options.any { it.id == q.sign.id })
            assertEquals(4, q.options.size)
            assertEquals(4, q.options.map { TextNorm.normalize(it.name) }.toSet().size)
            assertTrue(q.direction != PracticeMode.MIXED)
        }
    }

    @Test
    fun plannerOnlyTakesWhatWasAsked() {
        val all = listOf(sign("a", "A"), sign("b", "B"), sign("c", "C"))
        val plan = PracticePlanner.plan(all, 1, 0, 0, PracticeMode.SIGN_TO_NAME, now, Random(1))
        assertEquals(1, plan.size)
        assertEquals(PracticeMode.SIGN_TO_NAME, plan[0].direction)
        assertEquals(3, plan[0].options.size)
    }

    @Test
    fun distractorsPreferLearnedSigns() {
        val target = sign("t", "Alvo")
        val all = listOf(
            target,
            sign("l1", "L1", learned = true), sign("l2", "L2", learned = true), sign("l3", "L3", learned = true),
            sign("x1", "X1"), sign("x2", "X2"), sign("x3", "X3")
        )
        val options = PracticePlanner.buildOptions(target, all, Random(3))
        assertEquals(setOf("t", "l1", "l2", "l3"), options.map { it.id }.toSet())
    }

    @Test
    fun needsAtLeastTwoSignsToPractice() {
        assertTrue(PracticePlanner.plan(listOf(sign("a", "A")), 1, 1, 1, PracticeMode.MIXED, now, Random(1)).isEmpty())
    }
}
