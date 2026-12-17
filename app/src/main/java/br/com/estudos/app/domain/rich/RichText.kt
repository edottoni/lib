package br.com.estudos.app.domain.rich

/** Estilo de um trecho de texto formatado. Cores são RGB (0xRRGGBB); tamanho em sp (10 a 40). */
data class RichStyle(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val size: Int? = null,
    val color: Int? = null,
    val highlight: Int? = null
) {
    val isPlain: Boolean get() = this == PLAIN

    companion object {
        val PLAIN = RichStyle()
        const val MIN_SIZE = 10
        const val MAX_SIZE = 40
    }
}

/** Trecho contínuo de texto com o mesmo estilo. A soma dos comprimentos é sempre o tamanho do texto. */
data class Run(val length: Int, val style: RichStyle)

enum class LineKind { NORMAL, H1, H2, H3, BULLET, NUMBER }

enum class LineAlign { START, CENTER, END, JUSTIFY }

/** Formatação de PARÁGRAFO (uma linha do texto). */
data class LineFormat(val kind: LineKind = LineKind.NORMAL, val align: LineAlign = LineAlign.START, val indent: Int = 0) {
    companion object {
        const val MAX_INDENT = 6
    }
}

/**
 * Documento de texto formatado: texto puro + estilos por trecho (runs) + formato por linha.
 * É imutável; cada operação devolve um novo documento. Nenhuma classe do Android é usada aqui.
 */
data class RichDoc(val text: String, val runs: List<Run>, val lines: List<LineFormat>) {

    val lineCount: Int get() = lines.size

    fun styleBefore(pos: Int): RichStyle {
        if (text.isEmpty()) return RichStyle.PLAIN
        val index = if (pos <= 0) 0 else minOf(pos, text.length) - 1
        return styleAt(index)
    }

    fun styleAt(index: Int): RichStyle {
        var offset = 0
        for (run in runs) {
            if (index < offset + run.length) return run.style
            offset += run.length
        }
        return RichStyle.PLAIN
    }

    /** Verdadeiro se TODOS os caracteres do intervalo satisfazem o teste (intervalo vazio = falso). */
    fun allInRange(start: Int, end: Int, test: (RichStyle) -> Boolean): Boolean {
        val s = start.coerceIn(0, text.length)
        val e = end.coerceIn(0, text.length)
        if (e <= s) return false
        var offset = 0
        for (run in runs) {
            val runEnd = offset + run.length
            if (runEnd > s && offset < e && !test(run.style)) return false
            offset = runEnd
            if (offset >= e) break
        }
        return true
    }

    fun applyStyle(start: Int, end: Int, change: (RichStyle) -> RichStyle): RichDoc {
        val s = start.coerceIn(0, text.length)
        val e = end.coerceIn(0, text.length)
        if (e <= s) return this
        val result = mutableListOf<Run>()
        var offset = 0
        for (run in runs) {
            val runEnd = offset + run.length
            val a = maxOf(s, offset)
            val b = minOf(e, runEnd)
            if (b <= a) {
                result.add(run)
            } else {
                if (a > offset) result.add(Run(a - offset, run.style))
                result.add(Run(b - a, change(run.style)))
                if (runEnd > b) result.add(Run(runEnd - b, run.style))
            }
            offset = runEnd
        }
        return RichDoc(text, mergeRuns(result), lines)
    }

    fun lineIndexOf(offset: Int): Int {
        val limit = offset.coerceIn(0, text.length)
        var count = 0
        for (i in 0 until limit) if (text[i] == '\n') count++
        return count.coerceAtMost(lines.size - 1)
    }

    /** Linhas tocadas pela seleção. Seleção que termina logo depois de uma quebra não inclui a linha seguinte. */
    fun lineRange(selStart: Int, selEnd: Int): IntRange {
        val a = minOf(selStart, selEnd)
        val b = maxOf(selStart, selEnd)
        val first = lineIndexOf(a)
        var last = lineIndexOf(b)
        if (b > a && b > 0 && b <= text.length && text[b - 1] == '\n' && last > first) last--
        return first..last
    }

    fun updateLines(range: IntRange, change: (LineFormat) -> LineFormat): RichDoc {
        val updated = lines.mapIndexed { i, f -> if (i in range) change(f) else f }
        return copy(lines = updated)
    }

    /**
     * Troca o texto mantendo estilos e formatos de linha. Descobre o trecho alterado pelo prefixo e sufixo
     * em comum. O texto novo herda o estilo de [typing] ou, se não houver, do caractere anterior.
     */
    fun edit(newText: String, typing: RichStyle? = null): RichDoc {
        if (newText == text) return this
        val oldLen = text.length
        val newLen = newText.length
        var p = 0
        val maxP = minOf(oldLen, newLen)
        while (p < maxP && text[p] == newText[p]) p++
        var s = 0
        val maxS = minOf(oldLen - p, newLen - p)
        while (s < maxS && text[oldLen - 1 - s] == newText[newLen - 1 - s]) s++
        val removedEnd = oldLen - s
        val inserted = newText.substring(p, newLen - s)

        val newRuns = mutableListOf<Run>()
        newRuns.addAll(sliceRuns(0, p))
        if (inserted.isNotEmpty()) newRuns.add(Run(inserted.length, typing ?: styleBefore(p)))
        newRuns.addAll(sliceRuns(removedEnd, oldLen))

        val before = countNewlines(text, 0, p)
        val removed = countNewlines(text, p, removedEnd)
        val added = countNewlines(inserted, 0, inserted.length)
        val head = lines.take(before + 1)
        val tail = lines.drop(before + removed + 1)
        val base = head.lastOrNull() ?: LineFormat()
        val inherited = if (base.kind == LineKind.H1 || base.kind == LineKind.H2 || base.kind == LineKind.H3) base.copy(kind = LineKind.NORMAL) else base
        val newLines = head + List(added) { inherited } + tail
        return normalized(newText, newRuns, newLines)
    }

    private fun sliceRuns(from: Int, to: Int): List<Run> {
        val out = mutableListOf<Run>()
        var offset = 0
        for (run in runs) {
            val runEnd = offset + run.length
            val a = maxOf(from, offset)
            val b = minOf(to, runEnd)
            if (b > a) out.add(Run(b - a, run.style))
            offset = runEnd
        }
        return out
    }

    private fun countNewlines(source: String, from: Int, to: Int): Int {
        var n = 0
        for (i in from until minOf(to, source.length)) if (source[i] == '\n') n++
        return n
    }

    val plainText: String get() = text

    /** Trecho do começo para a leitura recolhida: sem quebras de linha, com reticências se cortado. */
    fun snippet(maxChars: Int = 140): String {
        val flat = text.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        return if (flat.length <= maxChars) flat else flat.substring(0, maxChars).trimEnd() + "…"
    }

    companion object {
        fun plain(text: String): RichDoc = normalized(text, if (text.isEmpty()) emptyList() else listOf(Run(text.length, RichStyle.PLAIN)), emptyList())

        fun mergeRuns(runs: List<Run>): List<Run> {
            val out = mutableListOf<Run>()
            for (run in runs) {
                if (run.length <= 0) continue
                val last = out.lastOrNull()
                if (last != null && last.style == run.style) out[out.size - 1] = Run(last.length + run.length, run.style) else out.add(run)
            }
            return out
        }

        /** Garante as invariantes: runs cobrem o texto e há uma linha de formato por linha de texto. */
        fun normalized(text: String, runs: List<Run>, lines: List<LineFormat>): RichDoc {
            val merged = mergeRuns(runs)
            val covered = merged.sumOf { it.length }
            val fixedRuns = when {
                covered == text.length -> merged
                text.isEmpty() -> emptyList()
                covered > text.length -> mergeRuns(trimRuns(merged, text.length))
                else -> mergeRuns(merged + Run(text.length - covered, RichStyle.PLAIN))
            }
            val needed = text.count { it == '\n' } + 1
            val fixedLines = when {
                lines.size == needed -> lines
                lines.size > needed -> lines.take(needed)
                else -> lines + List(needed - lines.size) { LineFormat() }
            }
            return RichDoc(text, fixedRuns, fixedLines)
        }

        private fun trimRuns(runs: List<Run>, limit: Int): List<Run> {
            val out = mutableListOf<Run>()
            var used = 0
            for (run in runs) {
                if (used >= limit) break
                val take = minOf(run.length, limit - used)
                out.add(Run(take, run.style))
                used += take
            }
            return out
        }
    }
}

/**
 * Código textual do texto formatado (gravado no banco, no TXT e no ZIP). Formato "LIBTEXTO=1":
 *
 *   [LIBTEXTO=1]                              primeira linha (cabeçalho)
 *   [#T1][#CENTRO]"Título"                     uma linha do texto por linha do código
 *   [#LISTA]"Item com "[NEGRITO]"negrito"       diretivas de linha começam com [#
 *   [NEGRITO+ITALICO+COR=#4338CA]"texto"       estilos de trecho vêm antes do texto entre aspas
 *   "texto sem estilo"                         trecho simples
 *
 * Dentro das aspas, \" é uma aspa e \\ é uma barra invertida. Estilos: NEGRITO, ITALICO, SUBLINHADO, TACHADO,
 * TAMANHO=n, COR=#RRGGBB, DESTAQUE=#RRGGBB. Diretivas: T1, T2, T3, LISTA, NUM, CENTRO, DIREITA, JUSTIFICADO, RECUO=n.
 */
object RichCodec {
    const val HEADER = "[LIBTEXTO=1]"

    data class Decoded(val doc: RichDoc, val warnings: List<String>)

    fun isCode(content: String): Boolean = content.startsWith("[LIBTEXTO=")

    /** Lê um conteúdo guardado: código novo ou texto simples antigo (sem cabeçalho). */
    fun parseStored(content: String): RichDoc =
        if (isCode(content)) decode(content).doc else RichDoc.plain(content.replace("\r", ""))

    fun encode(doc: RichDoc): String {
        val sb = StringBuilder(HEADER)
        val textLines = doc.text.split('\n')
        var offset = 0
        textLines.forEachIndexed { index, line ->
            sb.append('\n')
            val format = doc.lines.getOrElse(index) { LineFormat() }
            sb.append(directives(format))
            appendLine(sb, doc, offset, offset + line.length)
            offset += line.length + 1
        }
        return sb.toString()
    }

    private fun directives(f: LineFormat): String {
        val sb = StringBuilder()
        when (f.kind) {
            LineKind.H1 -> sb.append("[#T1]")
            LineKind.H2 -> sb.append("[#T2]")
            LineKind.H3 -> sb.append("[#T3]")
            LineKind.BULLET -> sb.append("[#LISTA]")
            LineKind.NUMBER -> sb.append("[#NUM]")
            LineKind.NORMAL -> {}
        }
        when (f.align) {
            LineAlign.CENTER -> sb.append("[#CENTRO]")
            LineAlign.END -> sb.append("[#DIREITA]")
            LineAlign.JUSTIFY -> sb.append("[#JUSTIFICADO]")
            LineAlign.START -> {}
        }
        if (f.indent > 0) sb.append("[#RECUO=").append(f.indent.coerceIn(0, LineFormat.MAX_INDENT)).append(']')
        return sb.toString()
    }

    private fun appendLine(sb: StringBuilder, doc: RichDoc, from: Int, to: Int) {
        var offset = 0
        for (run in doc.runs) {
            val runEnd = offset + run.length
            val a = maxOf(from, offset)
            val b = minOf(to, runEnd)
            if (b > a) {
                sb.append(styleCodes(run.style)).append('"').append(escape(doc.text.substring(a, b))).append('"')
            }
            offset = runEnd
        }
    }

    private fun styleCodes(s: RichStyle): String {
        val parts = mutableListOf<String>()
        if (s.bold) parts.add("NEGRITO")
        if (s.italic) parts.add("ITALICO")
        if (s.underline) parts.add("SUBLINHADO")
        if (s.strike) parts.add("TACHADO")
        if (s.size != null) parts.add("TAMANHO=" + s.size.coerceIn(RichStyle.MIN_SIZE, RichStyle.MAX_SIZE))
        if (s.color != null) parts.add("COR=" + hex(s.color))
        if (s.highlight != null) parts.add("DESTAQUE=" + hex(s.highlight))
        return if (parts.isEmpty()) "" else "[" + parts.joinToString("+") + "]"
    }

    private fun hex(rgb: Int): String = "#" + "%06X".format(rgb and 0xFFFFFF)

    private fun escape(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"")

    fun decode(code: String): Decoded {
        val warnings = mutableListOf<String>()
        val lines = code.replace("\r", "").split('\n').toMutableList()
        if (lines.isNotEmpty() && lines[0].startsWith("[LIBTEXTO=")) {
            val version = lines[0].removePrefix("[LIBTEXTO=").removeSuffix("]").toIntOrNull()
            if (version == null || version > 1) warnings.add("Versão do texto formatado desconhecida; lido como versão 1.")
            lines.removeAt(0)
        }
        val text = StringBuilder()
        val runs = mutableListOf<Run>()
        val formats = mutableListOf<LineFormat>()
        lines.forEachIndexed { lineNo, raw ->
            if (lineNo > 0) {
                text.append('\n')
                runs.add(Run(1, RichStyle.PLAIN))
            }
            var i = 0
            var format = LineFormat()
            while (raw.startsWith("[#", i)) {
                val close = raw.indexOf(']', i)
                if (close < 0) break
                format = applyDirective(format, raw.substring(i + 2, close), warnings)
                i = close + 1
            }
            while (i < raw.length) {
                var style = RichStyle.PLAIN
                if (raw[i] == '[') {
                    val close = raw.indexOf(']', i)
                    if (close > i && close + 1 < raw.length && raw[close + 1] == '"') {
                        style = parseStyle(raw.substring(i + 1, close), warnings)
                        i = close + 1
                    } else {
                        val next = nextSpecial(raw, i + 1)
                        append(text, runs, raw.substring(i, next), RichStyle.PLAIN)
                        i = next
                        warnings.add("Trecho fora do formato na linha ${lineNo + 1}; mantido como texto simples.")
                        continue
                    }
                }
                if (i < raw.length && raw[i] == '"') {
                    val sb = StringBuilder()
                    var j = i + 1
                    var closed = false
                    while (j < raw.length) {
                        val c = raw[j]
                        if (c == '\\' && j + 1 < raw.length) {
                            sb.append(raw[j + 1])
                            j += 2
                        } else if (c == '"') {
                            closed = true
                            j++
                            break
                        } else {
                            sb.append(c)
                            j++
                        }
                    }
                    if (!closed) warnings.add("Aspas sem fechamento na linha ${lineNo + 1}; o resto da linha foi mantido.")
                    append(text, runs, sb.toString(), style)
                    i = j
                } else if (i < raw.length) {
                    val next = nextSpecial(raw, i)
                    append(text, runs, raw.substring(i, maxOf(next, i + 1)), RichStyle.PLAIN)
                    i = maxOf(next, i + 1)
                }
            }
            formats.add(format)
        }
        if (formats.isEmpty()) formats.add(LineFormat())
        return Decoded(RichDoc.normalized(text.toString(), runs, formats), warnings)
    }

    private fun nextSpecial(raw: String, from: Int): Int {
        var k = from
        while (k < raw.length && raw[k] != '"' && raw[k] != '[') k++
        return k
    }

    private fun append(text: StringBuilder, runs: MutableList<Run>, piece: String, style: RichStyle) {
        if (piece.isEmpty()) return
        text.append(piece)
        runs.add(Run(piece.length, style))
    }

    private fun applyDirective(f: LineFormat, code: String, warnings: MutableList<String>): LineFormat = when {
        code == "T1" -> f.copy(kind = LineKind.H1)
        code == "T2" -> f.copy(kind = LineKind.H2)
        code == "T3" -> f.copy(kind = LineKind.H3)
        code == "LISTA" -> f.copy(kind = LineKind.BULLET)
        code == "NUM" -> f.copy(kind = LineKind.NUMBER)
        code == "CENTRO" -> f.copy(align = LineAlign.CENTER)
        code == "DIREITA" -> f.copy(align = LineAlign.END)
        code == "JUSTIFICADO" -> f.copy(align = LineAlign.JUSTIFY)
        code.startsWith("RECUO=") -> {
            val n = code.removePrefix("RECUO=").toIntOrNull()
            if (n == null) {
                warnings.add("Recuo inválido: $code")
                f
            } else {
                f.copy(indent = n.coerceIn(0, LineFormat.MAX_INDENT))
            }
        }
        else -> {
            warnings.add("Diretiva desconhecida ignorada: [#$code]")
            f
        }
    }

    private fun parseStyle(codes: String, warnings: MutableList<String>): RichStyle {
        var s = RichStyle.PLAIN
        for (part in codes.split('+')) {
            val code = part.trim()
            when {
                code == "NEGRITO" -> s = s.copy(bold = true)
                code == "ITALICO" -> s = s.copy(italic = true)
                code == "SUBLINHADO" -> s = s.copy(underline = true)
                code == "TACHADO" -> s = s.copy(strike = true)
                code.startsWith("TAMANHO=") -> {
                    val n = code.removePrefix("TAMANHO=").toIntOrNull()
                    if (n == null) warnings.add("Tamanho inválido: $code") else s = s.copy(size = n.coerceIn(RichStyle.MIN_SIZE, RichStyle.MAX_SIZE))
                }
                code.startsWith("COR=") -> {
                    val c = parseColor(code.removePrefix("COR="))
                    if (c == null) warnings.add("Cor inválida: $code") else s = s.copy(color = c)
                }
                code.startsWith("DESTAQUE=") -> {
                    val c = parseColor(code.removePrefix("DESTAQUE="))
                    if (c == null) warnings.add("Cor de destaque inválida: $code") else s = s.copy(highlight = c)
                }
                code.isEmpty() -> {}
                else -> warnings.add("Estilo desconhecido ignorado: $code")
            }
        }
        return s
    }

    private fun parseColor(text: String): Int? {
        if (text.length != 7 || text[0] != '#') return null
        return text.substring(1).toIntOrNull(16)
    }
}
