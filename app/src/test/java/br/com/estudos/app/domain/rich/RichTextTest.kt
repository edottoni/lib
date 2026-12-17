package br.com.estudos.app.domain.rich

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RichTextTest {
    private val bold = RichStyle(bold = true)

    private fun assertSameContent(a: RichDoc, b: RichDoc) {
        assertEquals(a.text, b.text)
        assertEquals(a.lines, b.lines)
        a.text.indices.filter { a.text[it] != '\n' }.forEach { assertEquals("estilo no índice $it", a.styleAt(it), b.styleAt(it)) }
    }

    @Test
    fun plainDocumentHasOneLineAndNoStyles() {
        val doc = RichDoc.plain("olá")
        assertEquals(1, doc.lineCount)
        assertEquals(RichStyle.PLAIN, doc.styleAt(1))
    }

    @Test
    fun applyStyleSplitsAndMergesRuns() {
        val doc = RichDoc.plain("abcdef").applyStyle(2, 4) { it.copy(bold = true) }
        assertEquals(listOf(Run(2, RichStyle.PLAIN), Run(2, bold), Run(2, RichStyle.PLAIN)), doc.runs)
        val back = doc.applyStyle(2, 4) { it.copy(bold = false) }
        assertEquals(listOf(Run(6, RichStyle.PLAIN)), back.runs)
        assertTrue(doc.allInRange(2, 4) { it.bold })
        assertFalse(doc.allInRange(1, 4) { it.bold })
        assertFalse(doc.allInRange(3, 3) { it.bold })
    }

    @Test
    fun typingInsideBoldTextStaysBold() {
        val doc = RichDoc.plain("ab cd").applyStyle(0, 2) { it.copy(bold = true) }
        val edited = doc.edit("abX cd")
        assertEquals(bold, edited.styleAt(2))
        assertEquals(RichStyle.PLAIN, edited.styleAt(4))
        assertEquals("abX cd", edited.text)
    }

    @Test
    fun deletingKeepsOtherStylesInPlace() {
        val doc = RichDoc.plain("aaBBcc").applyStyle(2, 4) { it.copy(italic = true) }
        val edited = doc.edit("aaBcc")
        assertEquals(RichStyle(italic = true), edited.styleAt(2))
        assertEquals(RichStyle.PLAIN, edited.styleAt(3))
        assertEquals(edited.text.length, edited.runs.sumOf { it.length })
    }

    @Test
    fun newLinesKeepLineFormatsAligned() {
        var doc = RichDoc.plain("um\ndois\ntres")
        doc = doc.updateLines(1..1) { it.copy(kind = LineKind.BULLET) }
        val inserted = doc.edit("um\nX\ndois\ntres")
        assertEquals(4, inserted.lineCount)
        assertEquals(LineKind.BULLET, inserted.lines[2].kind)
        val removed = inserted.edit("um\ndois\ntres")
        assertEquals(3, removed.lineCount)
        assertEquals(LineKind.BULLET, removed.lines[1].kind)
    }

    @Test
    fun enterAfterHeadingStartsANormalLine() {
        val doc = RichDoc.plain("Título").updateLines(0..0) { it.copy(kind = LineKind.H1) }
        val edited = doc.edit("Título\n")
        assertEquals(LineKind.H1, edited.lines[0].kind)
        assertEquals(LineKind.NORMAL, edited.lines[1].kind)
    }

    @Test
    fun codecRoundTripKeepsEverything() {
        var doc = RichDoc.plain("Título\nTexto com \"aspas\" e \\ barra\nItem 1\nItem 2")
        doc = doc.updateLines(0..0) { it.copy(kind = LineKind.H1, align = LineAlign.CENTER) }
        doc = doc.updateLines(2..3) { it.copy(kind = LineKind.BULLET, indent = 1) }
        doc = doc.applyStyle(7, 12) { it.copy(bold = true, italic = true) }
        doc = doc.applyStyle(13, 20) { it.copy(size = 18, color = 0x4338CA, highlight = 0xFACC15, underline = true, strike = true) }
        val code = RichCodec.encode(doc)
        assertTrue(code.startsWith(RichCodec.HEADER))
        val decoded = RichCodec.decode(code)
        assertTrue(decoded.warnings.isEmpty())
        assertSameContent(doc, decoded.doc)
    }

    @Test
    fun blankLinesAndEmptyDocumentSurvive() {
        val doc = RichDoc.plain("a\n\nb")
        assertSameContent(doc, RichCodec.decode(RichCodec.encode(doc)).doc)
        val empty = RichDoc.plain("")
        assertSameContent(empty, RichCodec.decode(RichCodec.encode(empty)).doc)
    }

    @Test
    fun decodesTheDocumentedExample() {
        val code = "[LIBTEXTO=1]\n[#T2]\"Sobre \"[NEGRITO]\"Libras\"\n[#LISTA][ITALICO+COR=#4338CA]\"primeiro\"\n[#NUM][#RECUO=2]\"segundo\""
        val doc = RichCodec.decode(code).doc
        assertEquals("Sobre Libras\nprimeiro\nsegundo", doc.text)
        assertEquals(LineKind.H2, doc.lines[0].kind)
        assertEquals(bold, doc.styleAt(7))
        assertEquals(RichStyle.PLAIN, doc.styleAt(0))
        assertEquals(LineKind.BULLET, doc.lines[1].kind)
        assertEquals(RichStyle(italic = true, color = 0x4338CA), doc.styleAt(14))
        assertEquals(LineKind.NUMBER, doc.lines[2].kind)
        assertEquals(2, doc.lines[2].indent)
    }

    @Test
    fun invalidCodeRecoversWithWarnings() {
        val result = RichCodec.decode("[LIBTEXTO=1]\n[NEGRITO]\"sem fechar\n[ESTRANHO]\"x\"\ntexto solto")
        assertTrue(result.doc.text.contains("sem fechar"))
        assertTrue(result.doc.text.contains("x"))
        assertTrue(result.doc.text.contains("texto solto"))
        assertTrue(result.warnings.isNotEmpty())
    }

    @Test
    fun legacyPlainTextIsKeptAsIs() {
        val doc = RichCodec.parseStored("Texto antigo [NEGRITO]\"não é código\"\nsegunda linha")
        assertEquals("Texto antigo [NEGRITO]\"não é código\"\nsegunda linha", doc.text)
        assertEquals(2, doc.lineCount)
        assertTrue(doc.text.indices.all { doc.styleAt(it).isPlain })
    }

    @Test
    fun snippetIsShortAndFlat() {
        val doc = RichDoc.plain("linha um\nlinha dois " + "x".repeat(300))
        val snippet = doc.snippet(40)
        assertTrue(snippet.length <= 41)
        assertTrue(snippet.endsWith("…"))
        assertFalse(snippet.contains('\n'))
    }

    @Test
    fun lineRangeIgnoresTrailingLineWhenSelectionEndsAtLineStart() {
        val doc = RichDoc.plain("a\nb\nc")
        assertEquals(0..1, doc.lineRange(0, 4))
        assertEquals(0..0, doc.lineRange(0, 2))
        assertEquals(1..2, doc.lineRange(2, 5))
    }
}
