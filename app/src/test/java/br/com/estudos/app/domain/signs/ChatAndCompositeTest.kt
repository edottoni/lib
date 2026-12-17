package br.com.estudos.app.domain.signs

import br.com.estudos.app.data.SignEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ChatAndCompositeTest {
    @Test
    fun promptCarriesTheSignName() {
        val prompt = ChatPrompt.build("Casa")
        assertTrue(prompt.contains("\"Casa\""))
        assertTrue(prompt.contains("SIGNIFICADO 1:"))
        assertTrue(prompt.contains("OBSERVACOES GERAIS:"))
    }

    @Test
    fun parsesOnlyRecognizedFieldsAmongLotsOfText() {
        val pasted = """
            Claro! Aqui está a resposta sobre o sinal "Casa" 😊

            **SIGNIFICADO 1:** Moradia
            - DEFINIÇÃO 1: Lugar onde alguém mora.
            EXEMPLO 1: Eu moro em uma casa grande.
            EXEMPLO 1: A casa dela é azul.
            CLASSIFICAÇÃO 1: Substantivo; Classificador
            OBSERVACAO 1: Feito com as duas mãos.

            Espero ter ajudado! Quer outro sinal?
            SIGNIFICADO 2: Lar
            DEFINICAO 2: Ambiente familiar.
            CLASSIFICACAO 2: 1, verbo
            OBSERVACOES GERAIS: Sinal muito usado no dia a dia.
        """.trimIndent()
        val result = ChatAnswerParser.parse(pasted)
        assertEquals(2, result.meanings.size)
        val first = result.meanings[0]
        assertEquals("Moradia", first.title)
        assertEquals("Lugar onde alguém mora.", first.definition)
        assertEquals(listOf("Eu moro em uma casa grande.", "A casa dela é azul."), first.examples)
        assertEquals(listOf(1, 11), first.classCodes)
        assertEquals("Feito com as duas mãos.", first.notes)
        val second = result.meanings[1]
        assertEquals("Lar", second.title)
        assertEquals(listOf(1, 2), second.classCodes)
        assertEquals("Sinal muito usado no dia a dia.", result.generalNotes)
    }

    @Test
    fun unknownClassIsReportedAndTextWithoutLabelsIsEmpty() {
        val result = ChatAnswerParser.parse("SIGNIFICADO 1: X\nCLASSIFICACAO 1: Substantivo; Foguete")
        assertEquals(listOf(1), result.meanings[0].classCodes)
        assertTrue(result.warnings.any { it.contains("Foguete") })
        assertTrue(ChatAnswerParser.parse("Só conversa, sem nenhum rótulo.").isEmpty)
        assertTrue(ChatAnswerParser.parse("").isEmpty)
    }

    private fun sign(id: String, name: String, ctx: String = "", type: String = "SIMPLE") = SignEntity(
        id, "f", name, ctx, type, emptyList(), false, null, null, 0L
    )

    private val universe = listOf(
        sign("a", "Pai", "Família"), sign("b", "Mãe", "Família"), sign("c", "Filho", "Família"),
        sign("d", "Irmão", "Família"), sign("e", "Casa", "Lugares"), sign("f", "Escola", "Lugares"),
        sign("t", "Pai e mãe", "Família", "COMPOUND")
    )
    private val classes = mapOf("a" to setOf(1), "b" to setOf(1), "c" to setOf(1), "d" to setOf(1), "e" to setOf(1), "f" to setOf(1))

    @Test
    fun buildsFourDifferentCombinationsWithExactlyOneCorrect() {
        val target = universe.last()
        repeat(20) { seed ->
            val result = CompositeOptions.build(target, listOf("a", "b"), universe, classes, Random(seed))
            assertNotNull(result)
            val r = result!!
            assertEquals(4, r.options.size)
            assertEquals(4, r.options.map { it.joinToString("|") }.toSet().size)
            assertEquals(listOf("a", "b"), r.options[r.correctIndex])
            assertEquals(1, r.options.count { it == listOf("a", "b") })
            r.options.forEach { assertEquals(it.size, it.toSet().size) }
            r.options.forEach { assertFalse(it.contains(target.id)) }
        }
    }

    @Test
    fun singleComponentUsesSubstitutionsOnly() {
        val r = CompositeOptions.build(universe.last(), listOf("a"), universe, classes, Random(1))
        assertNotNull(r)
        assertEquals(4, r!!.options.size)
    }

    @Test
    fun returnsNullWhenThereAreNotEnoughAlternatives() {
        val tiny = listOf(sign("a", "Pai"), sign("b", "Mãe"), sign("t", "Pai e mãe", "", "COMPOUND"))
        assertNull(CompositeOptions.build(tiny.last(), listOf("a", "b"), tiny, emptyMap(), Random(1)))
        assertNull(CompositeOptions.build(tiny.last(), emptyList(), tiny, emptyMap(), Random(1)))
        assertNull(CompositeOptions.build(tiny.last(), listOf("a", "zzz"), tiny, emptyMap(), Random(1)))
    }

    @Test
    fun permutationsAndEditDistance() {
        assertEquals(6, CompositeOptions.permutations(listOf("a", "b", "c")).size)
        assertEquals(0, SignSimilarity.editDistance("casa", "casa"))
        assertEquals(1, SignSimilarity.editDistance("casa", "caso"))
        assertEquals(4, SignSimilarity.editDistance("", "casa"))
    }
}
