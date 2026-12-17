package br.com.estudos.app.domain.grammar

import br.com.estudos.app.domain.transfer.ManifestFormat
import br.com.estudos.app.domain.txt.Severity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GrammarTest {
    private fun piece(id: String, label: String, distractor: Boolean = false) = Piece(id, label, "", distractor)

    private fun basic(id: String = "q1") = GQuestion.empty(id, 0, false).copy(
        sentence = "Eu gosto de café.",
        pieces = listOf(piece("p1", "EU"), piece("p2", "CAFÉ"), piece("p3", "GOSTAR"), piece("x", "CASA", true)),
        answers = listOf(listOf("p1", "p2", "p3"), listOf("p2", "p1", "p3"))
    )

    private fun spatial(mode: SpaceMode) = GQuestion.empty("s1", 0, true).copy(
        sentence = "A casa fica à esquerda da árvore.",
        evalSequence = false,
        spaceMode = mode.key,
        evalSpace = true,
        referents = listOf(
            Referent("r1", "CASA", 0.5f, 0.5f, Zone(0.0f, 0.2f, 0.4f, 0.8f)),
            Referent("r2", "ÁRVORE", 0.5f, 0.5f, null)
        ),
        relations = listOf(Relation("rel", "r1", RelationKind.LEFT_OF.key, "r2"))
    )

    @Test
    fun codecRoundTripsAllStructuredColumns() {
        val q = spatial(SpaceMode.RELATIVE).copy(
            pieces = listOf(piece("p1", "A;B\nC"), piece("p2", "tab\tx", true)),
            answers = listOf(listOf("p1"), listOf("p1"))
        )
        val entity = q.toEntity("set", 1L, 2L)
        val back = GQuestion.fromEntity(entity)
        assertEquals(q.pieces, back.pieces)
        assertEquals(q.answers, back.answers)
        assertEquals(q.referents, back.referents)
        assertEquals(q.relations, back.relations)
        assertEquals(q.spaceMode, back.spaceMode)
    }

    @Test
    fun completeBasicQuestionHasNoProblems() {
        assertTrue(GrammarValidation.problems(basic(), GrammarModeKey.BASIC).isEmpty())
    }

    @Test
    fun draftsAreDetected() {
        val empty = GQuestion.empty("e", 0, false)
        assertFalse(GrammarValidation.isComplete(empty, GrammarModeKey.BASIC))
        val noAnswer = basic().copy(answers = emptyList())
        assertTrue(GrammarValidation.problems(noAnswer, GrammarModeKey.BASIC).any { it.contains("resposta aceita") })
        val usesDistractor = basic().copy(answers = listOf(listOf("p1", "p2", "x")))
        assertFalse(GrammarValidation.isComplete(usesDistractor, GrammarModeKey.BASIC))
        val missingPiece = basic().copy(answers = listOf(listOf("p1", "p2")))
        assertFalse(GrammarValidation.isComplete(missingPiece, GrammarModeKey.BASIC))
        val noSentence = basic().copy(sentence = " ")
        assertFalse(GrammarValidation.isComplete(noSentence, GrammarModeKey.BASIC))
    }

    @Test
    fun spatialValidationDependsOnMode() {
        assertTrue(GrammarValidation.isComplete(spatial(SpaceMode.RELATIVE), GrammarModeKey.SPACE))
        assertTrue(GrammarValidation.isComplete(spatial(SpaceMode.ZONES), GrammarModeKey.SPACE))
        assertFalse(GrammarValidation.isComplete(spatial(SpaceMode.RELATIVE), GrammarModeKey.BASIC))
        assertFalse(GrammarValidation.isComplete(spatial(SpaceMode.NONE), GrammarModeKey.SPACE))
        val noZone = spatial(SpaceMode.ZONES).copy(referents = spatial(SpaceMode.ZONES).referents.map { it.copy(zone = null) })
        assertFalse(GrammarValidation.isComplete(noZone, GrammarModeKey.SPACE))
    }

    @Test
    fun sequenceIsCheckedByIdsAndAcceptsAlternatives() {
        val q = basic()
        assertTrue(GrammarEvaluator.sequence(q, listOf("p1", "p2", "p3")))
        assertTrue(GrammarEvaluator.sequence(q, listOf("p2", "p1", "p3")))
        assertFalse(GrammarEvaluator.sequence(q, listOf("p3", "p2", "p1")))
        assertFalse(GrammarEvaluator.sequence(q, listOf("p1", "p2")))
    }

    @Test
    fun repeatedLabelsAreDifferentPiecesById() {
        val q = basic().copy(
            pieces = listOf(piece("a1", "VER"), piece("a2", "VER"), piece("b", "EU")),
            answers = listOf(listOf("b", "a1", "a2"))
        )
        assertTrue(GrammarEvaluator.sequence(q, listOf("b", "a1", "a2")))
        assertFalse(GrammarEvaluator.sequence(q, listOf("b", "a2", "a1")))
    }

    @Test
    fun zoneEvaluationUsesTheCenterOfTheReferent() {
        val q = spatial(SpaceMode.ZONES)
        assertTrue(GrammarEvaluator.space(q, mapOf("r1" to (0.2f to 0.5f)), setOf("r1")))
        assertFalse(GrammarEvaluator.space(q, mapOf("r1" to (0.7f to 0.5f)), setOf("r1")))
        assertFalse(GrammarEvaluator.space(q, emptyMap(), emptySet())) // posição inicial (0.5, 0.5) está fora da zona
    }

    @Test
    fun relativeEvaluationChecksEveryRelation() {
        val q = spatial(SpaceMode.RELATIVE)
        assertTrue(GrammarEvaluator.space(q, mapOf("r1" to (0.2f to 0.5f), "r2" to (0.8f to 0.5f)), emptySet()))
        assertFalse(GrammarEvaluator.space(q, mapOf("r1" to (0.8f to 0.5f), "r2" to (0.2f to 0.5f)), emptySet()))
        assertTrue(GrammarEvaluator.holds(RelationKind.ABOVE.key, 0.5f to 0.1f, 0.5f to 0.6f))
        assertTrue(GrammarEvaluator.holds(RelationKind.NEAR.key, 0.5f to 0.5f, 0.6f to 0.5f))
        assertTrue(GrammarEvaluator.holds(RelationKind.FAR.key, 0.0f to 0.0f, 1.0f to 1.0f))
        assertFalse(GrammarEvaluator.holds("INVALIDA", 0f to 0f, 1f to 1f))
    }

    @Test
    fun freeModeRequiresEveryReferentToBeMoved() {
        val q = spatial(SpaceMode.FREE)
        assertFalse(GrammarEvaluator.space(q, emptyMap(), setOf("r1")))
        assertTrue(GrammarEvaluator.space(q, emptyMap(), setOf("r1", "r2")))
    }

    @Test
    fun evaluationCombinesBothCriteria() {
        val q = spatial(SpaceMode.RELATIVE).copy(evalSequence = true).let { s ->
            s.copy(pieces = listOf(piece("p", "CASA")), answers = listOf(listOf("p")))
        }
        val good = GrammarEvaluator.evaluate(q, listOf("p"), mapOf("r1" to (0.1f to 0.5f), "r2" to (0.9f to 0.5f)), emptySet())
        assertTrue(good.correct)
        val badSpace = GrammarEvaluator.evaluate(q, listOf("p"), emptyMap(), emptySet())
        assertEquals(true, badSpace.sequenceOk)
        assertEquals(false, badSpace.spaceOk)
        assertFalse(badSpace.correct)
    }

    @Test
    fun plannerNeverRepeatsAndRespectsAvailability() {
        val pool = (1..6).map { PoolQuestion(basic("q$it"), "Set", if (it <= 4) Difficulty.EASY.key else Difficulty.HARD.key) }
        val picked = GrammarPlanner.mixed(pool, easy = 10, medium = 3, hard = 1, random = Random(5))
        assertEquals(5, picked.size)
        assertEquals(5, picked.map { it.pool.question.id }.toSet().size)
        assertEquals(4, GrammarPlanner.available(pool, Difficulty.EASY))
        assertEquals(0, GrammarPlanner.available(pool, Difficulty.MEDIUM))
    }

    @Test
    fun urlValidatorAcceptsOnlyHttp() {
        assertEquals("https://exemplo.com/video", UrlValidator.normalize("exemplo.com/video"))
        assertEquals("http://exemplo.com", UrlValidator.normalize(" http://exemplo.com "))
        assertNull(UrlValidator.normalize("javascript:alert(1)"))
        assertNull(UrlValidator.normalize("ftp://exemplo.com"))
        assertNull(UrlValidator.normalize("duas palavras.com"))
        assertNull(UrlValidator.normalize("semponto"))
        assertNull(UrlValidator.normalize(""))
    }

    private fun sampleData(): List<GModeData> = listOf(
        GModeData(
            GrammarModeKey.BASIC,
            listOf(
                GMaterial("m1", MaterialType.TEXT.key, "Ordem", "Em Libras o verbo vem no fim;\nveja [exemplo].", ""),
                GMaterial("m2", MaterialType.VIDEO.key, "Aula", "", "https://www.youtube.com/watch?v=dQw4w9WgXcQ", "dQw4w9WgXcQ", "m2.jpg", true, false)
            ),
            listOf(GSet("s1", "Frases simples", Difficulty.MEDIUM.key, false, 3, listOf(basic("q1").copy(hints = listOf("Comece pelo sujeito", "Verbo no fim"), explanation = "OSV; tópico primeiro.", ownerNote = "nota"))))
        ),
        GModeData(
            GrammarModeKey.SPACE,
            emptyList(),
            listOf(GSet("s2", "Espaço", Difficulty.HARD.key, true, null, listOf(spatial(SpaceMode.ZONES).copy(spaceRule = "Casa à esquerda"))))
        )
    )

    @Test
    fun grammarTxtRoundTripsEverything() {
        val text = GrammarTxt.write(sampleData(), false, "Minha gramática")
        val file = GrammarTxt.parse(text)
        assertFalse(file.fatal)
        assertTrue(file.issues.none { it.severity == Severity.ERROR })
        assertEquals("PASTA", file.scope)
        assertEquals("Minha gramática", file.folderName)
        assertEquals(2, file.modes.size)
        val basicMode = file.modes.first { it.key == GrammarModeKey.BASIC }
        assertEquals(sampleData()[0].materials, basicMode.materials)
        val set = basicMode.sets[0]
        assertEquals("Frases simples", set.name)
        assertEquals(Difficulty.MEDIUM.key, set.difficulty)
        assertEquals(false, set.shuffle)
        assertEquals(3, set.targetCount)
        val q = set.questions[0]
        assertEquals(basic("q1").pieces, q.pieces)
        assertEquals(basic("q1").answers, q.answers)
        assertEquals(listOf("Comece pelo sujeito", "Verbo no fim"), q.hints)
        assertEquals("OSV; tópico primeiro.", q.explanation)
        val space = file.modes.first { it.key == GrammarModeKey.SPACE }.sets[0].questions[0]
        assertEquals(spatial(SpaceMode.ZONES).referents, space.referents)
        assertEquals(spatial(SpaceMode.ZONES).relations, space.relations)
        assertEquals(SpaceMode.ZONES.key, space.spaceMode)
        assertEquals("Casa à esquerda", space.spaceRule)
        assertFalse(space.evalSequence)
        assertTrue(space.evalSpace)
    }

    @Test
    fun singleModeScopeIsWrittenAndRead() {
        val text = GrammarTxt.write(listOf(sampleData()[1]), true, "X")
        val file = GrammarTxt.parse(text)
        assertEquals("MODO", file.scope)
        assertEquals(1, file.modes.size)
        assertEquals(GrammarModeKey.SPACE, file.modes[0].key)
    }

    @Test
    fun wrongTypeUnbalancedBlocksAndBadValuesAreReported() {
        assertTrue(GrammarTxt.parse("[TIPO_ARQUIVO] SINAIS_LIBRAS\n").fatal)
        assertTrue(GrammarTxt.parse("").fatal)
        val unclosed = "[TIPO_ARQUIVO] GRAMATICA_LIBRAS\n[VERSAO_FORMATO] 1\n[ESCOPO] PASTA\n[INICIO_MODO]\n[CHAVE] BASICO\n"
        assertTrue(GrammarTxt.parse(unclosed).fatal)
        val badDifficulty = """
            [TIPO_ARQUIVO] GRAMATICA_LIBRAS
            [VERSAO_FORMATO] 1
            [ESCOPO] MODO
            [MODO] BASICO
            [INICIO_MODO]
            [CHAVE] BASICO
            [INICIO_EXERCICIO]
            [ID] s
            [NOME] Ruim
            [DIFICULDADE] IMPOSSIVEL
            [FIM_EXERCICIO]
            [FIM_MODO]
        """.trimIndent()
        val parsed = GrammarTxt.parse(badDifficulty)
        assertTrue(parsed.issues.any { it.severity == Severity.ERROR && it.message.contains("dificuldade") })
        assertTrue(parsed.modes.isEmpty() || parsed.modes[0].sets.isEmpty())
    }

    @Test
    fun invalidAnswerReferencesAreDroppedWithWarning() {
        val q = basic("q1").copy(answers = listOf(listOf("p1", "p2", "p3")))
        val text = GrammarTxt.write(
            listOf(GModeData(GrammarModeKey.BASIC, emptyList(), listOf(GSet("s", "S", Difficulty.EASY.key, true, null, listOf(q))))),
            false, "F"
        ).replace("[ORDEM_CORRETA] p1;p2;p3", "[ORDEM_CORRETA] p1;fantasma;p3")
        val file = GrammarTxt.parse(text)
        assertTrue(file.issues.any { it.severity == Severity.WARNING && it.message.contains("inexistente") })
        assertTrue(file.modes[0].sets[0].questions[0].answers.isEmpty())
    }

    @Test
    fun manifestFormatParsesWhatTheExporterWrites() {
        val path = "Curso/Sinais [abcd1234]/a \"b\".jpg"
        val text = "{\n\"versaoEsquema\":4,\n\"arquivos\":[\n{\"caminho\":\"" + ManifestFormat.escape(path) +
            "\",\"tamanho\":123,\"sha256\":\"ABCDEF0123\"}\n]\n}\n"
        val manifest = ManifestFormat.parse(text)
        assertNotNull(manifest)
        assertEquals(4, manifest!!.schemaVersion)
        assertEquals(123L, manifest.files[path]?.size)
        assertEquals("abcdef0123", manifest.files[path]?.sha256)
        assertNull(ManifestFormat.parse("sem versão"))
    }
}
