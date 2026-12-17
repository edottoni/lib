package br.com.estudos.app.domain.transfer

import br.com.estudos.app.domain.grammar.GrammarFile
import br.com.estudos.app.domain.rich.TheoryFile
import br.com.estudos.app.domain.rich.TheoryTxt
import br.com.estudos.app.domain.grammar.GrammarTxt
import br.com.estudos.app.domain.signs.FolderKind
import br.com.estudos.app.domain.signs.SignRecord
import br.com.estudos.app.domain.signs.SignsFile
import br.com.estudos.app.domain.signs.SignsTxt
import br.com.estudos.app.domain.txt.ExerciseNaming
import br.com.estudos.app.domain.txt.TxtKind
import br.com.estudos.app.domain.txt.TxtKinds
import br.com.estudos.app.domain.txt.MediaNaming
import br.com.estudos.app.domain.txt.ParsedQuestion
import br.com.estudos.app.domain.txt.Severity
import br.com.estudos.app.domain.txt.TxtDecoder
import br.com.estudos.app.domain.txt.TxtLimits
import br.com.estudos.app.domain.txt.TxtParser
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/*
 * Estrutura esperada do ZIP (a mesma que a exportação gera):
 *
 *   <Curso>/
 *       <Exercício>.txt            exercícios na raiz do curso
 *       <Pasta>/
 *           <Exercício>.txt
 *           <Subpasta>/ ...
 *           media/
 *               <Exercício>/E1.jpg, E2.mp4, E2_2.png ...
 *       media/
 *           <Exercício>/E1.jpg ...
 *
 * - Cada pasta de primeiro nível do ZIP é um curso (módulo).
 * - Cada .txt é um exercício; suas mídias ficam em media/<nome do .txt>/ na MESMA pasta do .txt.
 * - O código EX do nome do arquivo liga a mídia à questão marcada com [EX] no TXT.
 */

data class PlanIssue(val where: String, val line: Int, val severity: Severity, val message: String)

class PlannedMedia(
    val entry: ZipEntry,
    val type: String,
    val originalName: String,
    val extension: String
)

class PlannedQuestion(val id: String, val parsed: ParsedQuestion) {
    val media = mutableListOf<PlannedMedia>()
}

class PlannedExercise(
    val id: String,
    val name: String,
    val sourceFileName: String,
    val questions: List<PlannedQuestion>,
    /** Material de apoio geral do exercício (texto formatado), vindo da linha [Apoio] do TXT. */
    val support: String = ""
)

/** Mídia de um sinal dentro do ZIP: midias/<pasta do sinal>/<nome no padrão ftmed/vdmed>. */
class PlannedSignMedia(
    val entry: ZipEntry,
    val dirKey: String,
    val name: String,
    val type: String,
    val extension: String,
    val sha256: String?
)

/** Miniatura de vídeo dentro do ZIP (miniaturas/<arquivo>). */
class PlannedThumb(val name: String, val entry: ZipEntry)

class PlannedFolder(val id: String, val name: String) {
    var theory: TheoryFile? = null
    var theoryThumbs: List<PlannedThumb> = emptyList()
    var grammarThumbs: List<PlannedThumb> = emptyList()
    val folders = mutableListOf<PlannedFolder>()
    val exercises = mutableListOf<PlannedExercise>()
    var kind: String = FolderKind.NORMAL
    var signsFile: SignsFile? = null
    var signMedia: List<PlannedSignMedia> = emptyList()
    var grammarFile: GrammarFile? = null
}

class ManifestFile(val size: Long, val sha256: String)

/** Manifesto (manifesto.json) gravado na raiz do ZIP pela exportação. */
class ZipManifest(val schemaVersion: Int, val files: Map<String, ManifestFile>)

object ManifestFormat {
    const val SUPPORTED_SCHEMA = 4
    private val FILE = Regex("\"caminho\":\"((?:[^\"\\\\]|\\\\.)*)\",\"tamanho\":(\\d+),\"sha256\":\"([0-9a-fA-F]+)\"")
    private val SCHEMA = Regex("\"versaoEsquema\":(\\d+)")

    fun parse(text: String): ZipManifest? {
        val schema = SCHEMA.find(text)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val files = mutableMapOf<String, ManifestFile>()
        for (m in FILE.findAll(text)) {
            val size = m.groupValues[2].toLongOrNull() ?: continue
            files[unescape(m.groupValues[1])] = ManifestFile(size, m.groupValues[3].lowercase())
        }
        return ZipManifest(schema, files)
    }

    fun escape(s: String): String {
        val sb = StringBuilder()
        for (c in s) {
            when {
                c == '\\' -> sb.append("\\\\")
                c == '"' -> sb.append("\\\"")
                c == '\n' -> sb.append("\\n")
                c == '\r' -> sb.append("\\r")
                c == '\t' -> sb.append("\\t")
                c.code < 0x20 -> sb.append(String.format("\\u%04x", c.code))
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun unescape(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) {
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    'u' -> {
                        val hex = if (i + 6 <= s.length) s.substring(i + 2, i + 6) else ""
                        val code = hex.toIntOrNull(16)
                        if (code != null) { sb.append(code.toChar()); i += 6 } else { sb.append(n); i += 2 }
                    }
                    else -> { sb.append(n); i += 2 }
                }
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}

/** Liga um registro do sinais.txt às mídias do ZIP (pela pasta "[id8]" e, se preciso, pelos nomes). */
object SignMediaMapper {
    fun mediaFor(record: SignRecord, all: List<PlannedSignMedia>): List<PlannedSignMedia> {
        val byDir = record.id?.takeIf { it.length >= 8 }?.let { id ->
            val tag = "[" + id.take(8).lowercase() + "]"
            all.filter { it.dirKey.lowercase().contains(tag) }
        }.orEmpty()
        val chosen = if (byDir.isNotEmpty()) byDir else {
            val wanted = record.mediaNames.map { it.lowercase() }.toSet()
            all.filter { it.name.lowercase() in wanted }
        }
        val order = record.mediaNames.map { it.lowercase() }
        return chosen.sortedWith(
            compareBy<PlannedSignMedia>({ val i = order.indexOf(it.name.lowercase()); if (i < 0) Int.MAX_VALUE else i }, { it.name.lowercase() })
        )
    }
}

data class PlanStats(
    val courses: Int,
    val folders: Int,
    val exercises: Int,
    val questions: Int,
    val media: Int,
    val signFolders: Int = 0,
    val signs: Int = 0,
    val signMedia: Int = 0,
    val grammarFolders: Int = 0,
    val grammarSets: Int = 0,
    val grammarQuestions: Int = 0,
    val theoryBlocks: Int = 0
)

class ImportPlan(
    val courses: List<PlannedFolder>,
    val issues: List<PlanIssue>,
    val stats: PlanStats,
    val manifest: ZipManifest? = null,
    /** Bloqueio total (ex.: backup de uma versão mais nova que a do app). */
    val blocked: Boolean = false
) {
    val canImport: Boolean
        get() = !blocked && (stats.exercises > 0 || stats.signs > 0 || stats.grammarFolders > 0 || stats.theoryBlocks > 0)
}

object ZipImportPlanner {
    private class DirNode(val name: String) {
        val dirs = linkedMapOf<String, DirNode>()
        val txts = mutableListOf<ZipEntry>()
        val media = mutableMapOf<String, MutableList<ZipEntry>>()
        var signsTxt: ZipEntry? = null
        var grammarTxt: ZipEntry? = null
        val signMedia = mutableListOf<Pair<String, ZipEntry>>()
        var teoriaTxt: ZipEntry? = null
        val thumbs = mutableListOf<Pair<String, ZipEntry>>()
        val grammarThumbs = mutableListOf<Pair<String, ZipEntry>>()
    }

    private class Counter {
        var folders = 0
        var exercises = 0
        var questions = 0
        var media = 0
        var signFolders = 0
        var signs = 0
        var signMedia = 0
        var grammarFolders = 0
        var grammarSets = 0
        var grammarQuestions = 0
        var theoryBlocks = 0
    }

    fun plan(zip: ZipFile): ImportPlan {
        val root = DirNode("")
        val issues = mutableListOf<PlanIssue>()
        var ignoredFiles = 0
        var manifestEntry: ZipEntry? = null

        fun descend(path: List<String>): DirNode {
            var node = root
            for (segment in path) {
                node = node.dirs.getOrPut(segment.lowercase()) { DirNode(segment) }
            }
            return node
        }

        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            val segments = entry.name.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }
            if (segments.isEmpty()) continue
            if (segments.any { it == ".." }) {
                ignoredFiles++
                continue
            }
            val last = segments.last()
            if (segments.first() == "__MACOSX" || last.startsWith("._") || last == ".DS_Store" || last == "Thumbs.db") {
                continue
            }

            if (segments.size == 1 && !entry.isDirectory && last.equals("manifesto.json", ignoreCase = true)) {
                manifestEntry = entry
                continue
            }
            val gramIndex = segments.indexOfFirst { it == "__gramatica__" }
            if (gramIndex > 0) {
                if (!entry.isDirectory) {
                    if (segments.size == gramIndex + 2 && last.equals("gramatica.txt", ignoreCase = true)) {
                        descend(segments.subList(0, gramIndex)).grammarTxt = entry
                    } else if (segments.size == gramIndex + 3 && segments[gramIndex + 1].equals("miniaturas", ignoreCase = true)) {
                        descend(segments.subList(0, gramIndex)).grammarThumbs.add(last to entry)
                    } else {
                        ignoredFiles++
                    }
                }
                continue
            }
            val thumbsIndex = segments.indexOfFirst { it.equals("miniaturas", ignoreCase = true) }
            if (thumbsIndex > 0) {
                val parentDir = descend(segments.subList(0, thumbsIndex))
                if (entry.isDirectory) continue
                if (segments.size == thumbsIndex + 2) parentDir.thumbs.add(last to entry) else ignoredFiles++
                continue
            }
            val midiasIndex = segments.indexOfFirst { it.equals("midias", ignoreCase = true) }
            if (midiasIndex > 0) {
                val parentDir = descend(segments.subList(0, midiasIndex))
                if (entry.isDirectory) continue
                if (segments.size == midiasIndex + 3) {
                    parentDir.signMedia.add(segments[midiasIndex + 1] to entry)
                } else {
                    ignoredFiles++
                }
                continue
            }

            val mediaIndex = segments.indexOfFirst { it.equals("media", ignoreCase = true) }
            if (mediaIndex == 0) {
                if (!entry.isDirectory) ignoredFiles++
                continue
            }
            if (mediaIndex > 0) {
                val parentDir = descend(segments.subList(0, mediaIndex))
                if (entry.isDirectory) continue
                if (segments.size == mediaIndex + 3) {
                    val exerciseKey = segments[mediaIndex + 1].trim().lowercase()
                    parentDir.media.getOrPut(exerciseKey) { mutableListOf() }.add(entry)
                } else {
                    issues.add(
                        PlanIssue(
                            entry.name, 0, Severity.WARNING,
                            "Arquivo fora do padrão media/<exercício>/<arquivo>; foi ignorado."
                        )
                    )
                }
                continue
            }

            if (entry.isDirectory) {
                descend(segments)
                continue
            }
            if (last.equals("sinais.txt", ignoreCase = true) && segments.size >= 2) {
                descend(segments.subList(0, segments.size - 1)).signsTxt = entry
            } else if (last.equals("teoria.txt", ignoreCase = true) && segments.size >= 2) {
                descend(segments.subList(0, segments.size - 1)).teoriaTxt = entry
            } else if (last.endsWith(".txt", ignoreCase = true) && segments.size >= 2) {
                descend(segments.subList(0, segments.size - 1)).txts.add(entry)
            } else {
                ignoredFiles++
                if (segments.size == 1 && last.endsWith(".txt", ignoreCase = true)) {
                    issues.add(
                        PlanIssue(
                            entry.name, 0, Severity.WARNING,
                            "TXT solto na raiz do ZIP (sem pasta de curso); foi ignorado."
                        )
                    )
                }
            }
        }

        // Manifesto: versão do esquema e tamanhos/hashes para verificar a integridade das mídias.
        var manifest: ZipManifest? = null
        var blocked = false
        val manifestSource = manifestEntry
        if (manifestSource != null) {
            val text = readLimited(zip.getInputStream(manifestSource), 8 * 1024 * 1024)?.toString(Charsets.UTF_8)
            manifest = text?.let { ManifestFormat.parse(it) }
            if (manifest == null) {
                issues.add(PlanIssue("manifesto.json", 0, Severity.WARNING, "Manifesto ilegível; a verificação de integridade foi pulada."))
            } else if (manifest.schemaVersion > ManifestFormat.SUPPORTED_SCHEMA) {
                blocked = true
                issues.add(
                    PlanIssue(
                        "manifesto.json", 0, Severity.ERROR,
                        "Este backup é da versão ${manifest.schemaVersion} do banco, mais nova que a deste app (${ManifestFormat.SUPPORTED_SCHEMA}). Atualize o app."
                    )
                )
            }
        }
        currentManifest = manifest

        val counter = Counter()
        val courses = mutableListOf<PlannedFolder>()
        for (node in root.dirs.values.sortedBy { it.name.lowercase() }) {
            val course = PlannedFolder(UUID.randomUUID().toString(), node.name)
            fill(zip, node, course, node.name, issues, counter)
            courses.add(course)
        }
        if (ignoredFiles > 0) {
            issues.add(
                PlanIssue(
                    "ZIP", 0, Severity.WARNING,
                    "$ignoredFiles arquivo(s) que não são exercício (.txt) nem mídia foram ignorados."
                )
            )
        }
        if (courses.isEmpty()) {
            issues.add(PlanIssue("ZIP", 0, Severity.ERROR, "Nenhuma pasta de curso foi encontrada dentro do ZIP."))
        }
        val stats = PlanStats(
            courses.size, counter.folders, counter.exercises, counter.questions, counter.media,
            counter.signFolders, counter.signs, counter.signMedia,
            counter.grammarFolders, counter.grammarSets, counter.grammarQuestions, counter.theoryBlocks
        )
        return ImportPlan(courses, issues, stats, manifest, blocked)
    }

    /** Manifesto do ZIP em análise (usado só durante plan()). */
    private var currentManifest: ZipManifest? = null

    private fun entryPath(entry: ZipEntry): String = entry.name.replace('\\', '/')

    /** Confere o tamanho da mídia com o manifesto (quando houver). */
    private fun sizeMatches(entry: ZipEntry): Boolean {
        val expected = currentManifest?.files?.get(entryPath(entry)) ?: return true
        return entry.size < 0 || entry.size == expected.size
    }

    private fun shaOf(entry: ZipEntry): String? = currentManifest?.files?.get(entryPath(entry))?.sha256

    private fun loadSigns(
        zip: ZipFile,
        node: DirNode,
        folder: PlannedFolder,
        label: String,
        issues: MutableList<PlanIssue>,
        counter: Counter
    ) {
        val entry = node.signsTxt ?: return
        val where = "$label/sinais.txt"
        val bytes = readLimited(zip.getInputStream(entry), 32 * 1024 * 1024)
        if (bytes == null) {
            issues.add(PlanIssue(where, 0, Severity.ERROR, "sinais.txt grande demais; pasta de sinais ignorada."))
            return
        }
        val decoded = TxtDecoder.decode(bytes)
        val file = SignsTxt.parse(decoded.text)
        file.issues.forEach { issues.add(PlanIssue(where, it.line, it.severity, it.message)) }
        if (file.fatal) return
        folder.kind = FolderKind.SIGNS
        folder.signsFile = file
        val media = mutableListOf<PlannedSignMedia>()
        for ((dirKey, mediaEntry) in node.signMedia) {
            val name = entryPath(mediaEntry).substringAfterLast('/')
            val ext = MediaNaming.extensionOf(name)
            val type = MediaNaming.typeForExtension(ext)
            if (type == null) {
                issues.add(PlanIssue("$label/midias/$dirKey/$name", 0, Severity.WARNING, "Formato de mídia não suportado; ignorado."))
                continue
            }
            if (!sizeMatches(mediaEntry)) {
                issues.add(PlanIssue("$label/midias/$dirKey/$name", 0, Severity.WARNING, "Tamanho diferente do manifesto (arquivo corrompido); ignorado."))
                continue
            }
            media.add(PlannedSignMedia(mediaEntry, dirKey, name, type, ext, shaOf(mediaEntry)))
        }
        folder.signMedia = media
        counter.signFolders++
        counter.signs += file.records.count { !it.rejected }
        counter.signMedia += media.size
    }

    private fun loadTheory(
        zip: ZipFile,
        node: DirNode,
        target: PlannedFolder,
        label: String,
        issues: MutableList<PlanIssue>,
        counter: Counter
    ) {
        val entry = node.teoriaTxt ?: return
        val where = "$label/teoria.txt"
        val bytes = readLimited(zip.getInputStream(entry), 16 * 1024 * 1024)
        if (bytes == null) {
            issues.add(PlanIssue(where, 0, Severity.ERROR, "teoria.txt grande demais; textos e vídeos desta pasta ignorados."))
            return
        }
        val file = TheoryTxt.parse(TxtDecoder.decode(bytes).text)
        file.issues.forEach { issues.add(PlanIssue(where, it.line, it.severity, it.message)) }
        if (file.fatal) return
        target.theory = file
        target.theoryThumbs = node.thumbs.map { PlannedThumb(it.first, it.second) }
        counter.theoryBlocks += file.blocks.size
    }

    private fun loadGrammar(
        zip: ZipFile,
        node: DirNode,
        folder: PlannedFolder,
        label: String,
        issues: MutableList<PlanIssue>,
        counter: Counter
    ) {
        val entry = node.grammarTxt ?: return
        val where = "$label/__gramatica__/gramatica.txt"
        val bytes = readLimited(zip.getInputStream(entry), 32 * 1024 * 1024)
        if (bytes == null) {
            issues.add(PlanIssue(where, 0, Severity.ERROR, "gramatica.txt grande demais; pasta de gramática ignorada."))
            return
        }
        val file = GrammarTxt.parse(TxtDecoder.decode(bytes).text)
        file.issues.forEach { issues.add(PlanIssue(where, it.line, it.severity, it.message)) }
        if (file.fatal) return
        folder.kind = FolderKind.GRAMMAR
        folder.grammarFile = file
        folder.grammarThumbs = node.grammarThumbs.map { PlannedThumb(it.first, it.second) }
        counter.grammarFolders++
        counter.grammarSets += file.setCount
        counter.grammarQuestions += file.questionCount
    }

    private fun fill(
        zip: ZipFile,
        node: DirNode,
        target: PlannedFolder,
        label: String,
        issues: MutableList<PlanIssue>,
        counter: Counter
    ) {
        for (sub in node.dirs.values.sortedBy { it.name.lowercase() }) {
            val folder = PlannedFolder(UUID.randomUUID().toString(), sub.name)
            counter.folders++
            target.folders.add(folder)
            val subLabel = "$label/${sub.name}"
            when {
                sub.signsTxt != null -> loadSigns(zip, sub, folder, subLabel, issues, counter)
                sub.grammarTxt != null -> loadGrammar(zip, sub, folder, subLabel, issues, counter)
                else -> fill(zip, sub, folder, subLabel, issues, counter)
            }
        }

        node.teoriaTxt?.let { loadTheory(zip, node, target, label, issues, counter) }

        for (txt in node.txts.sortedBy { it.name.lowercase() }) {
            val fileName = txt.name.replace('\\', '/').substringAfterLast('/')
            val where = "$label/$fileName"
            val bytes = readLimited(zip.getInputStream(txt), TxtLimits.MAX_BYTES)
            if (bytes == null) {
                issues.add(PlanIssue(where, 0, Severity.ERROR, "Arquivo TXT grande demais (limite de 2 MB); exercício ignorado."))
                continue
            }
            val decoded = TxtDecoder.decode(bytes)
            if (decoded.usedFallback) {
                issues.add(
                    PlanIssue(where, 0, Severity.WARNING, "Não estava em UTF-8; lido como Windows-1252. Confira os acentos.")
                )
            }
            val kind = TxtKinds.detect(decoded.text)
            if (kind != TxtKind.EXERCISE) {
                issues.add(
                    PlanIssue(
                        where, 0, Severity.WARNING,
                        "Este arquivo é de ${TxtKinds.label(kind)}, mas não está no local esperado do pacote; foi ignorado."
                    )
                )
                continue
            }
            val result = TxtParser.parse(decoded.text)
            result.issues.forEach { issues.add(PlanIssue(where, it.line, it.severity, it.message)) }
            if (result.questions.isEmpty()) {
                issues.add(PlanIssue(where, 0, Severity.ERROR, "Nenhuma questão válida; o exercício não será importado."))
                continue
            }

            val exerciseName = ExerciseNaming.nameFromFile(fileName)
            val questions = result.questions.map { PlannedQuestion(UUID.randomUUID().toString(), it) }

            val files = node.media[exerciseName.trim().lowercase()].orEmpty()
            for (mediaEntry in files) {
                val mediaName = mediaEntry.name.replace('\\', '/').substringAfterLast('/')
                val mediaWhere = "$label/media/$exerciseName/$mediaName"
                val ext = MediaNaming.extensionOf(mediaName)
                val type = MediaNaming.typeForExtension(ext)
                if (type == null) {
                    issues.add(PlanIssue(mediaWhere, 0, Severity.WARNING, "Formato de mídia não suportado; foi ignorado."))
                    continue
                }
                val code = MediaNaming.codeOf(mediaName)
                if (code == null) {
                    issues.add(PlanIssue(mediaWhere, 0, Severity.WARNING, "Nome fora do padrão E<número> (ex.: E1.jpg); foi ignorado."))
                    continue
                }
                val question = questions.firstOrNull { it.parsed.mediaCode == code }
                if (question == null) {
                    issues.add(PlanIssue(mediaWhere, 0, Severity.WARNING, "Nenhuma questão do TXT tem o código [E$code]; mídia ignorada."))
                    continue
                }
                if (!sizeMatches(mediaEntry)) {
                    issues.add(PlanIssue(mediaWhere, 0, Severity.WARNING, "Tamanho diferente do manifesto (arquivo corrompido); ignorado."))
                    continue
                }
                question.media.add(PlannedMedia(mediaEntry, type, mediaName, ext))
            }
            questions.forEach { q ->
                q.media.sortWith(
                    compareBy<PlannedMedia>({ MediaNaming.sequenceOf(it.originalName) }, { it.originalName.lowercase() })
                )
            }

            val exercise = PlannedExercise(UUID.randomUUID().toString(), exerciseName, fileName, questions, result.support)
            target.exercises.add(exercise)
            counter.exercises++
            counter.questions += questions.size
            counter.media += questions.sumOf { it.media.size }
        }
    }

    /** Lê até `max` bytes; retorna null se o conteúdo for maior que isso. */
    private fun readLimited(stream: InputStream, max: Int): ByteArray? {
        return stream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(8 * 1024)
            var total = 0
            var tooLarge = false
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                total += n
                if (total > max) {
                    tooLarge = true
                    break
                }
                out.write(chunk, 0, n)
            }
            if (tooLarge) null else out.toByteArray()
        }
    }
}
