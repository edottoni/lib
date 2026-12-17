package br.com.estudos.app.domain.txt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TxtParserTest {

    private val sample = """
        [Pergunta] Qual é o sinal apresentado?
        [correta] Resposta correta
        [1errada] Primeira alternativa incorreta
        [2errada] Segunda alternativa incorreta
        [1dica] Observe a posição das mãos.
        [2dica] Preste atenção também ao movimento.

        [Pergunta] Qual alternativa descreve melhor o sinal?
        [correta] Descrição correta
        [1errada] Outra resposta
        [1dica] Repare na expressão facial.
    """.trimIndent()

    @Test
    fun parsesMultipleQuestionsIntoOneResult() {
        val r = TxtParser.parse(sample)
        assertEquals(2, r.questions.size)
        assertEquals(2, r.detectedQuestions)
        assertTrue(r.issues.isEmpty())

        val q1 = r.questions[0]
        assertEquals("Qual é o sinal apresentado?", q1.text)
        assertEquals("Resposta correta", q1.correct)
        assertEquals(listOf("Primeira alternativa incorreta", "Segunda alternativa incorreta"), q1.wrongAnswers)
        assertEquals(listOf("Observe a posição das mãos.", "Preste atenção também ao movimento."), q1.hints)

        val q2 = r.questions[1]
        assertEquals("Descrição correta", q2.correct)
        assertEquals(listOf("Outra resposta"), q2.wrongAnswers)
        assertEquals(listOf("Repare na expressão facial."), q2.hints)
    }

    @Test
    fun acceptsWindowsLineBreaksAndBom() {
        val r = TxtParser.parse("\uFEFF" + sample.replace("\n", "\r\n"))
        assertEquals(2, r.questions.size)
        assertTrue(r.issues.isEmpty())
        assertEquals("Qual é o sinal apresentado?", r.questions[0].text)
    }

    @Test
    fun acceptsOldMacLineBreaks() {
        val r = TxtParser.parse(sample.replace("\n", "\r"))
        assertEquals(2, r.questions.size)
    }

    @Test
    fun markersAreCaseInsensitiveAndTolerateSpaces() {
        val r = TxtParser.parse("  [PERGUNTA]   Texto  \n[Correta] A\n[1ERRADA]B\n[ 1 Dica ] D")
        assertEquals(1, r.questions.size)
        val q = r.questions[0]
        assertEquals("Texto", q.text)
        assertEquals("A", q.correct)
        assertEquals(listOf("B"), q.wrongAnswers)
        assertEquals(listOf("D"), q.hints)
    }

    @Test
    fun ordersByNumberEvenWithGapsAndShuffledInput() {
        val r = TxtParser.parse(
            "[Pergunta] P\n[correta] A\n[3errada] C\n[1errada] B\n[2dica] y\n[1dica] x"
        )
        assertEquals(1, r.questions.size)
        assertEquals(listOf("B", "C"), r.questions[0].wrongAnswers)
        assertEquals(listOf("x", "y"), r.questions[0].hints)
    }

    @Test
    fun questionWithoutHintsIsValid() {
        val r = TxtParser.parse("[Pergunta] P\n[correta] A\n[1errada] B")
        assertEquals(1, r.questions.size)
        assertTrue(r.questions[0].hints.isEmpty())
    }

    @Test
    fun preservesAccentsAndPunctuation() {
        val r = TxtParser.parse("[Pergunta] Qual é a ação, não?\n[correta] Sim — “ótimo”!\n[1errada] Não (talvez).")
        assertEquals("Qual é a ação, não?", r.questions[0].text)
        assertEquals("Sim — “ótimo”!", r.questions[0].correct)
        assertEquals("Não (talvez).", r.questions[0].wrongAnswers[0])
    }

    @Test
    fun missingCorrectIsReportedAndQuestionDropped() {
        val r = TxtParser.parse("[Pergunta] P\n[1errada] A")
        assertTrue(r.questions.isEmpty())
        assertEquals(1, r.detectedQuestions)
        assertTrue(r.issues.any { it.line == 1 && it.severity == Severity.ERROR })
    }

    @Test
    fun missingWrongAnswerIsReported() {
        val r = TxtParser.parse("[Pergunta] P\n[correta] A")
        assertTrue(r.questions.isEmpty())
        assertTrue(r.issues.any { it.line == 1 && it.severity == Severity.ERROR })
    }

    @Test
    fun emptyQuestionTextIsReported() {
        val r = TxtParser.parse("[Pergunta]\n[correta] A\n[1errada] B")
        assertTrue(r.questions.isEmpty())
        assertTrue(r.issues.any { it.line == 1 && it.severity == Severity.ERROR })
    }

    @Test
    fun unknownMarkerInvalidatesOnlyThatQuestion() {
        val text = "[Pergunta] P\n[correta] A\n[1errada] B\n[xpto] Z\n\n[Pergunta] Q2\n[correta] A\n[1errada] B"
        val r = TxtParser.parse(text)
        assertEquals(2, r.detectedQuestions)
        assertEquals(1, r.questions.size)
        assertEquals(1, r.invalidQuestions)
        assertEquals("Q2", r.questions[0].text)
        assertTrue(r.issues.any { it.line == 4 && it.severity == Severity.ERROR })
    }

    @Test
    fun contentBeforeFirstQuestionIsReportedButLaterQuestionsStillParse() {
        val r = TxtParser.parse("texto solto\n[Pergunta] P\n[correta] A\n[1errada] B")
        assertEquals(1, r.questions.size)
        assertTrue(r.issues.any { it.line == 1 && it.severity == Severity.ERROR })
    }

    @Test
    fun lineWithoutMarkerInsideQuestionIsReported() {
        val r = TxtParser.parse("[Pergunta] P\ncontinuação\n[correta] A\n[1errada] B")
        assertTrue(r.questions.isEmpty())
        assertTrue(r.issues.any { it.line == 2 && it.severity == Severity.ERROR })
    }

    @Test
    fun duplicateWrongNumberWarnsAndKeepsBoth() {
        val r = TxtParser.parse("[Pergunta] P\n[correta] A\n[1errada] B\n[1errada] C")
        assertEquals(1, r.questions.size)
        assertEquals(listOf("B", "C"), r.questions[0].wrongAnswers)
        val warnings = r.issues.filter { it.severity == Severity.WARNING }
        assertEquals(1, warnings.size)
        assertEquals(4, warnings[0].line)
    }

    @Test
    fun duplicateCorrectInvalidatesQuestion() {
        val r = TxtParser.parse("[Pergunta] P\n[correta] A\n[correta] B\n[1errada] C")
        assertTrue(r.questions.isEmpty())
        assertTrue(r.issues.any { it.line == 3 && it.severity == Severity.ERROR })
    }

    @Test
    fun emptyAlternativeIsSkippedWithWarning() {
        val r = TxtParser.parse("[Pergunta] P\n[correta] A\n[1errada]\n[2errada] B")
        assertEquals(1, r.questions.size)
        assertEquals(listOf("B"), r.questions[0].wrongAnswers)
        assertTrue(r.issues.any { it.line == 3 && it.severity == Severity.WARNING })
    }

    @Test
    fun emptyFileReportsNoQuestions() {
        val r = TxtParser.parse("")
        assertTrue(r.questions.isEmpty())
        assertEquals(0, r.detectedQuestions)
        assertEquals(1, r.issues.size)
        assertEquals(Severity.ERROR, r.issues[0].severity)
    }

    @Test
    fun decoderReadsUtf8() {
        val d = TxtDecoder.decode("Ação é bom".toByteArray(Charsets.UTF_8))
        assertEquals("Ação é bom", d.text)
        assertFalse(d.usedFallback)
    }

    @Test
    fun decoderFallsBackToWindows1252() {
        val d = TxtDecoder.decode(byteArrayOf(0xE9.toByte()))
        assertEquals("é", d.text)
        assertTrue(d.usedFallback)
    }

    @Test
    fun exerciseNameComesFromFileName() {
        assertEquals("Sinais básicos", ExerciseNaming.nameFromFile("Sinais básicos.txt"))
        assertEquals("ABC", ExerciseNaming.nameFromFile("ABC.TXT"))
        assertEquals("notas", ExerciseNaming.nameFromFile("notas"))
        assertEquals("a.txt", ExerciseNaming.nameFromFile("a.txt.txt"))
        assertEquals("Exercício importado", ExerciseNaming.nameFromFile(null))
        assertEquals("Exercício importado", ExerciseNaming.nameFromFile(".txt"))
    }

    // ------------------------------------------------------------ códigos [E]
    @Test
    fun codeOnPreviousLineIsAttachedToNextQuestion() {
        val r = TxtParser.parse("[E1]\n[Pergunta] P\n[correta] A\n[1errada] B\n\n[E2]\n[Pergunta] Q\n[correta] A\n[1errada] B")
        assertEquals(2, r.questions.size)
        assertEquals(1, r.questions[0].mediaCode)
        assertEquals(2, r.questions[1].mediaCode)
        assertTrue(r.issues.isEmpty())
    }

    @Test
    fun codeCanShareTheLineWithPergunta() {
        val r = TxtParser.parse("[e7] [Pergunta] P\n[correta] A\n[1errada] B")
        assertEquals(1, r.questions.size)
        assertEquals("P", r.questions[0].text)
        assertEquals(7, r.questions[0].mediaCode)
    }

    @Test
    fun questionWithoutCodeHasNullMediaCode() {
        val r = TxtParser.parse("[Pergunta] P\n[correta] A\n[1errada] B")
        assertEquals(null, r.questions[0].mediaCode)
    }

    @Test
    fun repeatedCodeWarnsAndKeepsOnlyFirst() {
        val r = TxtParser.parse(
            "[E1]\n[Pergunta] P\n[correta] A\n[1errada] B\n[E1]\n[Pergunta] Q\n[correta] A\n[1errada] B"
        )
        assertEquals(2, r.questions.size)
        assertEquals(1, r.questions[0].mediaCode)
        assertEquals(null, r.questions[1].mediaCode)
        assertTrue(r.issues.any { it.line == 5 && it.severity == Severity.WARNING })
    }

    @Test
    fun codeNotFollowedByPerguntaWarns() {
        val r = TxtParser.parse("[Pergunta] P\n[E3]\n[correta] A\n[1errada] B")
        assertEquals(1, r.questions.size)
        assertEquals(null, r.questions[0].mediaCode)
        assertTrue(r.issues.any { it.line == 2 && it.severity == Severity.WARNING })
    }

    @Test
    fun codeAtEndOfFileWarns() {
        val r = TxtParser.parse("[Pergunta] P\n[correta] A\n[1errada] B\n[E9]")
        assertEquals(1, r.questions.size)
        assertTrue(r.issues.any { it.line == 4 && it.severity == Severity.WARNING })
    }

    // ------------------------------------------------------- nomes e escrita
    @Test
    fun mediaNamingReadsCodesFromFileNames() {
        assertEquals(1, MediaNaming.codeOf("E1.jpg"))
        assertEquals(12, MediaNaming.codeOf("e12_2.mp4"))
        assertEquals(3, MediaNaming.codeOf("E3 foto.png"))
        assertEquals(null, MediaNaming.codeOf("foto.jpg"))
        assertEquals(null, MediaNaming.codeOf("Exercicio1.jpg"))
    }

    @Test
    fun mediaNamingExportAndOrder() {
        assertEquals("E4.jpg", MediaNaming.exportName(4, 0, "JPG"))
        assertEquals("E4_2.mp4", MediaNaming.exportName(4, 1, "mp4"))
        assertEquals("E4_3.png", MediaNaming.exportName(4, 2, "png"))
        assertTrue(MediaNaming.sequenceOf("E4.jpg") < MediaNaming.sequenceOf("E4_2.jpg"))
        assertTrue(MediaNaming.sequenceOf("E4_2.jpg") < MediaNaming.sequenceOf("E4_10.jpg"))
    }

    @Test
    fun mediaNamingKnowsTypes() {
        assertEquals(MediaType.IMAGE, MediaNaming.typeForExtension("JPG"))
        assertEquals(MediaType.VIDEO, MediaNaming.typeForExtension("mp4"))
        assertEquals(null, MediaNaming.typeForExtension("pdf"))
    }

    @Test
    fun pathNamesAreSafeAndUnique() {
        assertEquals("a b c", PathNames.sanitize("a/b:c", "x"))
        assertEquals("x", PathNames.sanitize("...", "x"))
        assertEquals("Aula 1", PathNames.sanitize("  Aula   1. ", "x"))
        val used = mutableSetOf("media")
        assertEquals("Media (2)", PathNames.unique(used, "Media"))
        assertEquals("Aula", PathNames.unique(used, "Aula"))
        assertEquals("aula (2)", PathNames.unique(used, "aula"))
    }

    @Test
    fun writerOutputIsReadBackByParser() {
        val original = listOf(
            ExportQuestionText(1, "Qual é o sinal?", "Certa", listOf("Errada 1", "Errada 2"), listOf("Dica 1", "Dica 2")),
            ExportQuestionText(null, "Outra?", "Sim", listOf("Não"), emptyList())
        )
        val r = TxtParser.parse(TxtWriter.write(original))
        assertTrue(r.issues.isEmpty())
        assertEquals(2, r.questions.size)
        assertEquals(1, r.questions[0].mediaCode)
        assertEquals("Qual é o sinal?", r.questions[0].text)
        assertEquals(listOf("Errada 1", "Errada 2"), r.questions[0].wrongAnswers)
        assertEquals(listOf("Dica 1", "Dica 2"), r.questions[0].hints)
        assertEquals(null, r.questions[1].mediaCode)
        assertEquals("Sim", r.questions[1].correct)
    }
}
