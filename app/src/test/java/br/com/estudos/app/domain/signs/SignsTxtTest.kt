package br.com.estudos.app.domain.signs

import br.com.estudos.app.domain.txt.Severity
import br.com.estudos.app.domain.txt.TxtKind
import br.com.estudos.app.domain.txt.TxtKinds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignsTxtTest {
    private fun record(
        name: String,
        simple: Boolean = true,
        id: String? = "id-$name",
        components: List<String> = emptyList(),
        meanings: List<SignMeaningRecord> = emptyList()
    ) = SignRecord(
        number = 0, line = 0, id = id, name = name, mediaNames = listOf("${name.lowercase()}ftmed1.jpg", "${name.lowercase()}vdmed1.mp4"),
        simple = simple, componentNames = components, componentIds = components.map { "id-$it" },
        classCodes = emptyList(), meanings = meanings, notes = "obs; com [colchetes]\nsegunda linha", contextText = "Família",
        learned = true, folderName = "Pasta", problems = emptyList()
    )

    @Test
    fun writeThenParseKeepsEverything() {
        val meaning = SignMeaningRecord(
            "Mãe (pessoa)", "Quem gerou.\nOu criou.", listOf("Minha mãe chegou.", "[1sinal] não é marcador"),
            listOf(1, 5), "obs do significado"
        )
        val text = SignsTxt.write(
            listOf(record("Pai", meanings = listOf(meaning)), record("Mãe e pai", simple = false, components = listOf("Mãe", "Pai"))),
            "Minha pasta"
        )
        val file = SignsTxt.parse(text)
        assertFalse(file.fatal)
        assertEquals(2, SignsTxt.VERSION)
        assertEquals("Minha pasta", file.folderName)
        assertEquals(2, file.records.size)

        val first = file.records[0]
        assertEquals("Pai", first.name)
        assertEquals("id-Pai", first.id)
        assertTrue(first.simple)
        assertEquals(listOf("pai" + "ftmed1.jpg", "paivdmed1.mp4"), first.mediaNames)
        assertEquals(1, first.meanings.size)
        assertEquals(meaning, first.meanings[0])
        assertEquals("obs; com [colchetes]\nsegunda linha", first.notes)
        assertTrue(first.learned)

        val second = file.records[1]
        assertFalse(second.simple)
        assertEquals(listOf("Mãe", "Pai"), second.componentNames)
        assertEquals(listOf("id-Mãe", "id-Pai"), second.componentIds)
        assertTrue(file.issues.none { it.severity == Severity.ERROR })
    }

    @Test
    fun readsLegacyFormatWithoutHeader() {
        val text = "[1sinal] Casa\n[1media] casaftmed1.jpg;casavdmed1.mp4\n[1simples] 1\n[1composto] \n[1classificação] 1;2\n"
        val file = SignsTxt.parse(text)
        assertFalse(file.fatal)
        assertEquals(1, file.version)
        val r = file.records[0]
        assertEquals("Casa", r.name)
        assertTrue(r.simple)
        assertEquals(listOf("casaftmed1.jpg", "casavdmed1.mp4"), r.mediaNames)
        assertEquals(1, r.meanings.size)
        assertEquals(listOf(1, 2), r.meanings[0].classCodes)
        assertNull(r.id)
    }

    @Test
    fun unknownAndInvalidClassificationsWarnButAreNeverConverted() {
        val text = "[1sinal] A\n[1simples] 1\n[1classificação] 1;99;x;0\n"
        val file = SignsTxt.parse(text)
        assertEquals(listOf(1, 0), file.records[0].meanings[0].classCodes)
        assertTrue(file.issues.any { it.message.contains("99") })
        assertTrue(file.issues.any { it.message.contains("\"x\"") })
    }

    @Test
    fun compoundWithoutComponentsIsRejected() {
        val file = SignsTxt.parse("[1sinal] Composto\n[1simples] 0\n[1composto] \n[2sinal] Ok\n[2simples] 1\n")
        assertTrue(file.records[0].rejected)
        assertFalse(file.records[1].rejected)
    }

    @Test
    fun recordWithoutNameIsRejected() {
        val file = SignsTxt.parse("[1media] a.jpg\n[1simples] 1\n")
        assertTrue(file.records[0].rejected)
    }

    @Test
    fun wrongFileTypeAndNewerVersionAreFatal() {
        assertTrue(SignsTxt.parse("[TIPO_ARQUIVO] GRAMATICA_LIBRAS\n[1sinal] A\n").fatal)
        assertTrue(SignsTxt.parse("[TIPO_ARQUIVO] SINAIS_LIBRAS\n[VERSAO_FORMATO] 99\n[1sinal] A\n").fatal)
        assertTrue(SignsTxt.parse("").fatal)
    }

    @Test
    fun detectsKindsOfFiles() {
        assertEquals(TxtKind.SIGNS, TxtKinds.detect("[1sinal] Casa\n"))
        assertEquals(TxtKind.SIGNS, TxtKinds.detect("[TIPO_ARQUIVO] SINAIS_LIBRAS\n"))
        assertEquals(TxtKind.GRAMMAR, TxtKinds.detect("\uFEFF[TIPO_ARQUIVO] GRAMATICA_LIBRAS\n"))
        assertEquals(TxtKind.EXERCISE, TxtKinds.detect("[Pergunta] Oi?\n[correta] a\n[1errada] b\n"))
        assertEquals(TxtKind.EXERCISE, TxtKinds.detect("E1\n[Pergunta] Oi?\n"))
    }

    @Test
    fun mediaNamingFollowsThePatternWithIndependentSequences() {
        val names = SignMediaNaming.names(
            "Pai da mãe",
            listOf(
                SignMediaNaming.Item("IMAGE", "JPG"), SignMediaNaming.Item("VIDEO", "mp4"),
                SignMediaNaming.Item("IMAGE", "png"), SignMediaNaming.Item("VIDEO", "mov")
            )
        )
        assertEquals(listOf("paidamaeftmed1.jpg", "paidamaevdmed1.mp4", "paidamaeftmed2.png", "paidamaevdmed2.mov"), names)
        assertEquals("sinal", SignMediaNaming.baseName("???"))
    }

    @Test
    fun classCodesParseAndFormat() {
        assertEquals(12, SignClass.values().size)
        assertEquals("Classificador / construção classificadora", SignClass.label(11))
        assertEquals("0;1;2", ClassCodes.format(listOf(2, 0, 1, 1)))
    }

    @Test
    fun detectsCyclesInCompositions() {
        val graph = mapOf("a" to listOf("b"), "b" to listOf("c"), "c" to emptyList<String>())
        val of = { id: String -> graph[id].orEmpty() }
        assertTrue(SignGraph.hasCycle("a", listOf("a"), of))
        assertTrue(SignGraph.hasCycle("c", listOf("a"), of))   // a -> b -> c, então c usar a fecha o ciclo
        assertFalse(SignGraph.hasCycle("a", listOf("c"), of))
        assertFalse(SignGraph.hasCycle("x", listOf("a", "b"), of))
    }

    @Test
    fun filterMatchesByClassTypeAndMedia() {
        val sign = br.com.estudos.app.data.SignEntity(
            "s", "f", "Casa", "", "SIMPLE", emptyList(), false, null, null, 0L
        )
        val meaning = br.com.estudos.app.data.SignMeaningEntity("m", "s", 0, "t", "d", emptyList(), "1;2", "")
        val photo = br.com.estudos.app.data.SignMediaEntity("x", "s", "IMAGE", "a.jpg", "a.jpg", 0, 0L)
        assertTrue(SignFilter(classCode = 2).matches(sign, listOf(photo), listOf(meaning)))
        assertFalse(SignFilter(classCode = 3).matches(sign, listOf(photo), listOf(meaning)))
        assertFalse(SignFilter(withVideos = true).matches(sign, listOf(photo), listOf(meaning)))
        assertFalse(SignFilter(type = SignType.COMPOUND).matches(sign, listOf(photo), listOf(meaning)))
        assertTrue(SignFilter().matches(sign, emptyList(), emptyList()))
    }

    @Test
    fun deepSearchFindsMeaningsAndExamples() {
        val sign = br.com.estudos.app.data.SignEntity("s", "f", "Casa", "", "SIMPLE", emptyList(), false, null, null, 0L)
        val meaning = br.com.estudos.app.data.SignMeaningEntity("m", "s", 0, "Moradia", "Lugar onde se mora", listOf("Chegue em casa cedo"), "1", "")
        assertTrue(SignDeepSearch.score(sign, listOf(meaning), "moradia") > 0)
        assertTrue(SignDeepSearch.score(sign, listOf(meaning), "cedo") > 0)
        assertEquals(0, SignDeepSearch.score(sign, listOf(meaning), "zebra"))
    }
}
