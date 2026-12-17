package br.com.estudos.app.domain.transfer

import br.com.estudos.app.domain.txt.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class ZipImportPlannerTest {

    private fun buildZip(entries: List<Pair<String, ByteArray>>): ZipFile {
        val file = File.createTempFile("plan", ".zip")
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

    private val txt = (
        "[E1]\n[Pergunta] Sinal?\n[correta] A\n[1errada] B\n\n" +
            "[E2]\n[Pergunta] Outro?\n[correta] C\n[1errada] D\n"
        ).toByteArray(Charsets.UTF_8)

    @Test
    fun readsCourseFolderExerciseAndMedia() {
        val zip = buildZip(
            listOf(
                "Curso A/" to ByteArray(0),
                "Curso A/media/" to ByteArray(0),
                "Curso A/Pasta 1/Aula.txt" to txt,
                "Curso A/Pasta 1/media/Aula/E1.jpg" to byteArrayOf(1),
                "Curso A/Pasta 1/media/Aula/E2.mp4" to byteArrayOf(2),
                "Curso A/Pasta 1/media/Aula/E2_2.png" to byteArrayOf(3),
                "Curso A/Raiz.txt" to txt
            )
        )
        val plan = ZipImportPlanner.plan(zip)
        zip.close()

        assertEquals(1, plan.stats.courses)
        assertEquals(1, plan.stats.folders)
        assertEquals(2, plan.stats.exercises)
        assertEquals(4, plan.stats.questions)
        assertEquals(3, plan.stats.media)
        assertTrue(plan.canImport)

        val course = plan.courses[0]
        assertEquals("Curso A", course.name)
        assertEquals(1, course.exercises.size)
        assertEquals("Raiz", course.exercises[0].name)

        val folder = course.folders[0]
        assertEquals("Pasta 1", folder.name)
        val aula = folder.exercises[0]
        assertEquals("Aula", aula.name)
        assertEquals(1, aula.questions[0].media.size)
        assertEquals(MediaType.IMAGE, aula.questions[0].media[0].type)
        assertEquals(2, aula.questions[1].media.size)
        assertEquals("E2.mp4", aula.questions[1].media[0].originalName)
        assertEquals("E2_2.png", aula.questions[1].media[1].originalName)
        // exercício da raiz do curso não tem mídia
        assertEquals(0, course.exercises[0].questions.sumOf { it.media.size })
    }

    @Test
    fun mediaWithUnknownCodeOrFormatIsIgnoredWithWarning() {
        val zip = buildZip(
            listOf(
                "C/Ex.txt" to txt,
                "C/media/Ex/E1.jpg" to byteArrayOf(1),
                "C/media/Ex/E9.jpg" to byteArrayOf(1),
                "C/media/Ex/foto.jpg" to byteArrayOf(1),
                "C/media/Ex/E2.pdf" to byteArrayOf(1)
            )
        )
        val plan = ZipImportPlanner.plan(zip)
        zip.close()
        assertEquals(1, plan.stats.media)
        assertEquals(3, plan.issues.count { it.severity == br.com.estudos.app.domain.txt.Severity.WARNING })
    }

    @Test
    fun zipWithoutCourseFolderCannotBeImported() {
        val zip = buildZip(listOf("solto.txt" to txt, "media/E1.jpg" to byteArrayOf(1)))
        val plan = ZipImportPlanner.plan(zip)
        zip.close()
        assertFalse(plan.canImport)
        assertEquals(0, plan.stats.courses)
    }

    @Test
    fun exerciseWithoutValidQuestionsIsSkippedWithError() {
        val zip = buildZip(listOf("C/Vazio.txt" to "[Pergunta] só enunciado".toByteArray(), "C/Bom.txt" to txt))
        val plan = ZipImportPlanner.plan(zip)
        zip.close()
        assertEquals(1, plan.stats.exercises)
        assertEquals("Bom", plan.courses[0].exercises[0].name)
        assertTrue(plan.issues.any { it.severity == br.com.estudos.app.domain.txt.Severity.ERROR && it.where.endsWith("Vazio.txt") })
    }

    @Test
    fun pathsWithDotDotAreNeverUsed() {
        val zip = buildZip(listOf("../fora.txt" to txt, "C/../x/Ex.txt" to txt, "C/Ok.txt" to txt))
        val plan = ZipImportPlanner.plan(zip)
        zip.close()
        assertEquals(1, plan.stats.exercises)
        assertEquals("Ok", plan.courses[0].exercises[0].name)
    }
}
