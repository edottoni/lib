package br.com.estudos.app.domain.txt

object MediaType {
    const val IMAGE = "IMAGE"
    const val VIDEO = "VIDEO"
}

/** Convenção de nomes das mídias: E<número>.ext, E<número>_2.ext, E<número>_3.ext ... */
object MediaNaming {
    private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")
    private val VIDEO_EXT = setOf("mp4", "m4v", "mov", "3gp", "webm", "mkv", "avi")
    private val CODE_NAME = Regex("^[Ee](\\d+)(?:[_\\- ].*)?$")
    private val SEQUENCE_NAME = Regex("^[Ee]\\d+[_\\- ](\\d+)$")
    private val PLAIN_NAME = Regex("^[Ee]\\d+$")

    fun extensionOf(fileName: String): String =
        if (fileName.contains('.')) fileName.substringAfterLast('.').lowercase() else ""

    fun baseOf(fileName: String): String =
        if (fileName.contains('.')) fileName.substringBeforeLast('.') else fileName

    /** IMAGE, VIDEO ou null (formato não suportado). */
    fun typeForExtension(ext: String): String? = when (ext.lowercase()) {
        in IMAGE_EXT -> MediaType.IMAGE
        in VIDEO_EXT -> MediaType.VIDEO
        else -> null
    }

    /** "E3.jpg" -> 3; "e12_2.mp4" -> 12; nome fora do padrão -> null. */
    fun codeOf(fileName: String): Int? =
        CODE_NAME.matchEntire(baseOf(fileName))?.groupValues?.get(1)?.toIntOrNull()

    /** Ordem de exibição de várias mídias da mesma questão. */
    fun sequenceOf(fileName: String): Int {
        val base = baseOf(fileName)
        if (PLAIN_NAME.matches(base)) return 1
        return SEQUENCE_NAME.matchEntire(base)?.groupValues?.get(1)?.toIntOrNull() ?: Int.MAX_VALUE
    }

    /** Nome usado ao exportar: a primeira mídia é E1.jpg, as seguintes E1_2.jpg, E1_3.png... */
    fun exportName(code: Int, index: Int, ext: String): String {
        val suffix = if (index == 0) "" else "_${index + 1}"
        val cleanExt = ext.lowercase().filter { it.isLetterOrDigit() }
        return "E$code$suffix" + if (cleanExt.isEmpty()) "" else ".$cleanExt"
    }
}

/** Nomes seguros para pastas/arquivos dentro do ZIP. */
object PathNames {
    private val ILLEGAL = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")
    private val SPACES = Regex("\\s+")

    fun sanitize(raw: String, fallback: String): String {
        var s = raw.replace(ILLEGAL, " ").replace(SPACES, " ").trim()
        s = s.trimStart('.').trimEnd('.', ' ')
        if (s.length > 100) s = s.take(100).trim()
        return s.ifBlank { fallback }
    }

    /** Garante nome único (sem diferenciar maiúsculas) dentro de `used`. */
    fun unique(used: MutableSet<String>, base: String): String {
        var candidate = base
        var n = 2
        while (!used.add(candidate.lowercase())) {
            candidate = "$base ($n)"
            n++
        }
        return candidate
    }
}

data class ExportQuestionText(
    val code: Int?,
    val text: String,
    val correct: String,
    val wrongAnswers: List<String>,
    val hints: List<String>
)

/** Gera o TXT de um exercício no mesmo formato que o parser lê. */
object TxtWriter {
    private fun oneLine(s: String): String = s.replace(Regex("\\s*[\\r\\n]+\\s*"), " ").trim()

    fun write(questions: List<ExportQuestionText>, support: String = ""): String {
        val sb = StringBuilder()
        if (support.isNotBlank()) sb.append("[Apoio] ").append(br.com.estudos.app.domain.common.Esc.text(support)).append("\n\n")
        questions.forEachIndexed { index, q ->
            if (index > 0) sb.append("\n")
            if (q.code != null) sb.append("[E").append(q.code).append("]\n")
            sb.append("[Pergunta] ").append(oneLine(q.text)).append("\n")
            sb.append("[correta] ").append(oneLine(q.correct)).append("\n")
            q.wrongAnswers.forEachIndexed { i, w -> sb.append("[").append(i + 1).append("errada] ").append(oneLine(w)).append("\n") }
            q.hints.forEachIndexed { i, h -> sb.append("[").append(i + 1).append("dica] ").append(oneLine(h)).append("\n") }
        }
        return sb.toString()
    }
}
