package br.com.estudos.app.transfer

import android.content.Context
import br.com.estudos.app.data.ExerciseEntity
import br.com.estudos.app.data.ExportedSignMedia
import br.com.estudos.app.data.MediaEntity
import br.com.estudos.app.data.QuestionEntity
import br.com.estudos.app.domain.rich.TheoryBlockData
import br.com.estudos.app.domain.rich.TheoryTxt
import br.com.estudos.app.domain.transfer.ManifestFormat
import br.com.estudos.app.domain.txt.ExportQuestionText
import br.com.estudos.app.domain.txt.MediaNaming
import br.com.estudos.app.domain.txt.PathNames
import br.com.estudos.app.domain.txt.TxtWriter
import br.com.estudos.app.files.MediaFiles
import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ExportQuestion(val question: QuestionEntity, val media: List<MediaEntity>)
class ExportExercise(val exercise: ExerciseEntity, val questions: List<ExportQuestion>)

/** Pasta de sinais já renderizada: o TXT versionado e as mídias com os nomes do padrão. */
class ExportSignFolder(val name: String, val txt: String, val signCount: Int, val media: List<ExportedSignMedia>)

/** Miniatura de vídeo: nome dentro do pacote + arquivo no aparelho. */
class ExportThumb(val entryName: String, val file: File)

/** Pasta de gramática já renderizada (TXT da pasta inteira, com os dois modos). */
class ExportGrammarFolder(
    val name: String,
    val txt: String,
    val sets: Int,
    val questions: Int,
    val thumbs: List<ExportThumb> = emptyList()
)

/** Bloco de Teoria (texto formatado ou vídeo). [thumbFile] é a miniatura no aparelho (data.thumb é o nome no pacote). */
class ExportTheoryBlock(val data: TheoryBlockData, val thumbFile: File?)

/** Curso ou pasta. O curso é a raiz de cada árvore exportada. */
class ExportFolder(
    val name: String,
    val folders: List<ExportFolder>,
    val exercises: List<ExportExercise>,
    val signFolders: List<ExportSignFolder> = emptyList(),
    val grammarFolders: List<ExportGrammarFolder> = emptyList(),
    val blocks: List<ExportTheoryBlock> = emptyList()
)

data class ExportStats(
    val courses: Int,
    val exercises: Int,
    val questions: Int,
    val media: Int,
    val missingMedia: Int,
    val signFolders: Int = 0,
    val signs: Int = 0,
    val signMedia: Int = 0,
    val grammarFolders: Int = 0,
    val grammarSets: Int = 0,
    val grammarQuestions: Int = 0,
    val theoryBlocks: Int = 0
)

/**
 * Gera o ZIP (backup completo):
 *   manifesto.json                                versão do esquema + tamanho/SHA-256 de cada mídia
 *   <Curso>/<Pasta>/.../<Exercício>.txt           exercícios
 *   <pasta>/media/<Exercício>/E1.jpg, E2.mp4 ...  mídias das questões (código [EX] no TXT)
 *   <PastaDeSinais>/sinais.txt                    sinais (TXT versionado)
 *   <PastaDeSinais>/midias/<sinal [id]>/<sinal>ftmed1.jpg, <sinal>vdmed1.mp4 ...
 *   <PastaDeGramática>/__gramatica__/gramatica.txt
 */
object ZipExporter {
    private const val BUFFER = 64 * 1024
    const val APP_VERSION = "0.5.0"
    private val RESERVED = listOf("media", "midias", "__gramatica__", "miniaturas", "teoria")

    private class ManifestEntry(val path: String, val size: Long, val sha256: String)

    private class Counter {
        var exercises = 0
        var questions = 0
        var media = 0
        var missing = 0
        var signFolders = 0
        var signs = 0
        var signMedia = 0
        var grammarFolders = 0
        var grammarSets = 0
        var grammarQuestions = 0
        var theoryBlocks = 0
        val files = mutableListOf<ManifestEntry>()
    }

    fun export(context: Context, out: OutputStream, courses: List<ExportFolder>): ExportStats {
        val counter = Counter()
        ZipOutputStream(BufferedOutputStream(out, BUFFER)).use { zip ->
            val topNames = RESERVED.map { it.lowercase() }.toMutableSet()
            for (course in courses) {
                val name = PathNames.unique(topNames, PathNames.sanitize(course.name, "Curso"))
                writeFolder(context, zip, course, name, counter)
            }
            writeManifest(zip, courses.size, counter)
        }
        return ExportStats(
            courses.size, counter.exercises, counter.questions, counter.media, counter.missing,
            counter.signFolders, counter.signs, counter.signMedia,
            counter.grammarFolders, counter.grammarSets, counter.grammarQuestions, counter.theoryBlocks
        )
    }

    private fun writeDir(zip: ZipOutputStream, path: String) {
        zip.putNextEntry(ZipEntry("$path/"))
        zip.closeEntry()
    }

    private fun writeText(zip: ZipOutputStream, path: String, text: String) {
        zip.setLevel(Deflater.DEFAULT_COMPRESSION)
        zip.putNextEntry(ZipEntry(path))
        zip.write(text.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    /** Copia o arquivo para o ZIP e registra tamanho e SHA-256 no manifesto. */
    private fun writeFile(zip: ZipOutputStream, entryPath: String, source: File, counter: Counter) {
        // Fotos e vídeos já são comprimidos: gravar sem recompressão é bem mais rápido.
        zip.setLevel(Deflater.NO_COMPRESSION)
        zip.putNextEntry(ZipEntry(entryPath))
        val digest = MessageDigest.getInstance("SHA-256")
        var size = 0L
        source.inputStream().use { input ->
            val buffer = ByteArray(BUFFER)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
                zip.write(buffer, 0, n)
                size += n
            }
        }
        zip.closeEntry()
        counter.files.add(ManifestEntry(entryPath, size, digest.digest().joinToString("") { "%02x".format(it) }))
    }

    private fun writeFolder(context: Context, zip: ZipOutputStream, folder: ExportFolder, path: String, counter: Counter) {
        writeDir(zip, path)
        writeDir(zip, "$path/media")

        val folderNames = RESERVED.map { it.lowercase() }.toMutableSet()
        for (sub in folder.folders) {
            val name = PathNames.unique(folderNames, PathNames.sanitize(sub.name, "Pasta"))
            writeFolder(context, zip, sub, "$path/$name", counter)
        }
        for (signs in folder.signFolders) {
            val name = PathNames.unique(folderNames, PathNames.sanitize(signs.name, "Sinais"))
            writeSigns(zip, signs, "$path/$name", counter)
        }
        for (grammar in folder.grammarFolders) {
            val name = PathNames.unique(folderNames, PathNames.sanitize(grammar.name, "Gramática"))
            writeDir(zip, "$path/$name")
            writeDir(zip, "$path/$name/__gramatica__")
            writeText(zip, "$path/$name/__gramatica__/gramatica.txt", grammar.txt)
            if (grammar.thumbs.isNotEmpty()) writeDir(zip, "$path/$name/__gramatica__/miniaturas")
            for (t in grammar.thumbs) {
                if (!t.file.exists()) {
                    counter.missing++
                    continue
                }
                writeFile(zip, "$path/$name/__gramatica__/miniaturas/${t.entryName}", t.file, counter)
            }
            counter.grammarFolders++
            counter.grammarSets += grammar.sets
            counter.grammarQuestions += grammar.questions
        }

        if (folder.blocks.isNotEmpty()) {
            writeText(
                zip, "$path/${TheoryTxt.FILE_NAME}",
                TheoryTxt.write(folder.blocks.map { it.data }, folder.name)
            )
            counter.theoryBlocks += folder.blocks.size
            val withThumbs = folder.blocks.filter { it.thumbFile != null && it.data.thumb.isNotEmpty() }
            if (withThumbs.isNotEmpty()) writeDir(zip, "$path/miniaturas")
            for (b in withThumbs) {
                val file = b.thumbFile ?: continue
                if (!file.exists()) {
                    counter.missing++
                    continue
                }
                writeFile(zip, "$path/miniaturas/${b.data.thumb}", file, counter)
            }
        }

        val exerciseNames = mutableSetOf<String>()
        for (item in folder.exercises) {
            val base = PathNames.unique(exerciseNames, PathNames.sanitize(item.exercise.name, "Exercício"))
            counter.exercises++
            counter.questions += item.questions.size

            val text = TxtWriter.write(
                item.questions.map { q ->
                    ExportQuestionText(
                        code = q.question.mediaCode,
                        text = q.question.text,
                        correct = q.question.correct,
                        wrongAnswers = q.question.wrongAnswers,
                        hints = q.question.hints
                    )
                },
                item.exercise.supportText
            )
            writeText(zip, "$path/$base.txt", text)

            val mediaDir = "$path/media/$base"
            writeDir(zip, mediaDir)
            for (q in item.questions) {
                val code = q.question.mediaCode ?: continue
                q.media.forEachIndexed { index, m ->
                    val source = MediaFiles.file(context, item.exercise.id, m.fileName)
                    if (!source.exists()) {
                        counter.missing++
                        return@forEachIndexed
                    }
                    val entryName = MediaNaming.exportName(code, index, MediaNaming.extensionOf(m.fileName))
                    writeFile(zip, "$mediaDir/$entryName", source, counter)
                    counter.media++
                }
            }
        }
    }

    private fun writeSigns(zip: ZipOutputStream, signs: ExportSignFolder, path: String, counter: Counter) {
        writeDir(zip, path)
        writeText(zip, "$path/sinais.txt", signs.txt)
        counter.signFolders++
        counter.signs += signs.signCount
        if (signs.media.isNotEmpty()) writeDir(zip, "$path/midias")
        val dirs = mutableSetOf<String>()
        for (m in signs.media) {
            if (dirs.add(m.dirKey)) writeDir(zip, "$path/midias/${m.dirKey}")
            if (!m.file.exists()) {
                counter.missing++
                continue
            }
            writeFile(zip, "$path/midias/${m.dirKey}/${m.entryName}", m.file, counter)
            counter.signMedia++
        }
    }

    private fun writeManifest(zip: ZipOutputStream, courses: Int, counter: Counter) {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("\"formato\":\"ESTUDOS_BACKUP\",\n")
        sb.append("\"versaoEsquema\":").append(ManifestFormat.SUPPORTED_SCHEMA).append(",\n")
        sb.append("\"versaoApp\":\"").append(APP_VERSION).append("\",\n")
        sb.append("\"criadoEm\":\"").append(iso.format(Date())).append("\",\n")
        sb.append("\"cursos\":").append(courses).append(",\n")
        sb.append("\"exercicios\":").append(counter.exercises).append(",\n")
        sb.append("\"questoes\":").append(counter.questions).append(",\n")
        sb.append("\"sinais\":").append(counter.signs).append(",\n")
        sb.append("\"conjuntosGramatica\":").append(counter.grammarSets).append(",\n")
        sb.append("\"arquivos\":[\n")
        counter.files.forEachIndexed { index, f ->
            sb.append("{\"caminho\":\"").append(ManifestFormat.escape(f.path))
                .append("\",\"tamanho\":").append(f.size)
                .append(",\"sha256\":\"").append(f.sha256).append("\"}")
            sb.append(if (index < counter.files.size - 1) ",\n" else "\n")
        }
        sb.append("]\n}\n")
        writeText(zip, "manifesto.json", sb.toString())
    }
}
