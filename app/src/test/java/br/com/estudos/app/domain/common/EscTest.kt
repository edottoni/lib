package br.com.estudos.app.domain.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EscTest {
    @Test
    fun textRoundTripsAwkwardCharacters() {
        val original = "linha 1\nlinha 2\r\n\tcom \\ barra, [1sinal] fake; ponto e vírgula"
        val encoded = Esc.text(original)
        assertTrue(!encoded.contains('\n') && !encoded.contains('\r') && !encoded.contains('\t'))
        assertEquals(original, Esc.untext(encoded))
    }

    @Test
    fun listRoundTripsSemicolonsAndBackslashes() {
        val items = listOf("a;b", "c\\d", "", "e\nf", "[x]")
        val joined = Esc.joinList(items)
        assertEquals(items, Esc.splitList(joined))
    }

    @Test
    fun emptyTextIsEmptyList() {
        assertTrue(Esc.splitList("").isEmpty())
    }

    @Test
    fun tableRoundTrips() {
        val rows = listOf(listOf("id1", "texto\ncom quebra", "tab\taqui"), listOf("id2", "", "x"))
        assertEquals(rows, Esc.decodeTable(Esc.encodeTable(rows)))
    }
}
