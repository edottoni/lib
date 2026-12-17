package br.com.estudos.app.domain.transfer

import br.com.estudos.app.domain.grammar.Difficulty
import br.com.estudos.app.domain.grammar.GModeData
import br.com.estudos.app.domain.grammar.GSet
import br.com.estudos.app.domain.grammar.GrammarModeKey
import br.com.estudos.app.domain.grammar.GrammarTxt
import br.com.estudos.app.domain.signs.FolderKind
import br.com.estudos.app.domain.signs.SignRecord
import br.com.estudos.app.domain.signs.SignsTxt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class ZipSignsGrammarPlannerTest {
    private fun buildZip(entries: List<Pair<String, ByteArray>>): ZipFile {
        val file = File.createTempFile("plan2", ".zip")
        file.deleteOnExit()
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                if (!name.endsWith("/")) zip.write(bytes)
                zip.closeEntry()
            }
        }
        return ZipFile(file)
    }

    private fun signRecord(name: String, id: String) = SignRecord(
        number = 1, line = 0, id = id, name = name, mediaNames = listOf("casaftmed1.jpg"), simple = true,
        componentNames = emptyList(), componentIds = emptyList(), classCodes = emptyList(), meanings = emptyList(),
        notes = "", contextText = "", learned = false, folderName = "Sinais", problems = emptyList()
    )

    private val signsTxt = SignsTxt.write(listOf(signRecord("Casa", "abcd1234-0000-0000-0000-000000000000")), "Sinais").toByteArray()
    private val grammarTxt = GrammarTxt.write(
        listOf(GModeData(GrammarModeKey.BASIC, emptyList(), listOf(GSet("s", "Set", Difficulty.EASY.key, true, null, emptyList())))),
        false, "Gram"
    ).toByteArray()

    @Test
    fun readsSignFolderGrammarFolderAndMediaMapping() {
        val zip = buildZip(
            listOf(
                "Curso/" to ByteArray(0),
                "Curso/Sinais/sinais.txt" to signsTxt,
                "Curso/Sinais/midias/Casa [abcd1234]/casaftmed1.jpg" to byteArrayOf(1, 2, 3),
                "Curso/Gram/__gramatica__/gramatica.txt" to grammarTxt
            )
        )
        val plan = ZipImportPlanner.plan(zip)
        assertTrue(plan.canImport)
        assertEquals(1, plan.stats.signFolders)
        assertEquals(1, plan.stats.signs)
        assertEquals(1, plan.stats.signMedia)
        assertEquals(1, plan.stats.grammarFolders)
        assertEquals(1, plan.stats.grammarSets)

        val course = plan.courses[0]
        val signs = course.folders.first { it.kind == FolderKind.SIGNS }
        val grammar = course.folders.first { it.kind == FolderKind.GRAMMAR }
        assertEquals("Sinais", signs.name)
        assertEquals("Gram", grammar.name)
        val record = signs.signsFile!!.records[0]
        val mapped = SignMediaMapper.mediaFor(record, signs.signMedia)
        assertEquals(listOf("casaftmed1.jpg"), mapped.map { it.name })
        assertFalse(plan.blocked)
    }

    @Test
    fun manifestWithNewerSchemaBlocksAndWrongSizeDropsMedia() {
        val blocked = buildZip(
            listOf(
                "manifesto.json" to "{\"versaoEsquema\":99}".toByteArray(),
                "Curso/Sinais/sinais.txt" to signsTxt
            )
        )
        assertTrue(ZipImportPlanner.plan(blocked).blocked)

        val manifest = "{\"versaoEsquema\":4,\"arquivos\":[{\"caminho\":\"Curso/Sinais/midias/Casa [abcd1234]/casaftmed1.jpg\"," +
            "\"tamanho\":999,\"sha256\":\"00\"}]}"
        val corrupt = buildZip(
            listOf(
                "manifesto.json" to manifest.toByteArray(),
                "Curso/Sinais/sinais.txt" to signsTxt,
                "Curso/Sinais/midias/Casa [abcd1234]/casaftmed1.jpg" to byteArrayOf(1, 2, 3)
            )
        )
        val plan = ZipImportPlanner.plan(corrupt)
        assertEquals(0, plan.stats.signMedia)
        assertTrue(plan.issues.any { it.message.contains("manifesto") })
    }

    @Test
    fun signsFileOutsideItsPlaceIsNotTakenAsExercise() {
        val zip = buildZip(listOf("Curso/qualquer.txt" to signsTxt))
        val plan = ZipImportPlanner.plan(zip)
        assertEquals(0, plan.stats.exercises)
        assertTrue(plan.issues.any { it.message.contains("sinais de Libras") })
    }
}
