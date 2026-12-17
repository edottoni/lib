package br.com.estudos.app.domain.rich

import br.com.estudos.app.domain.common.Esc
import br.com.estudos.app.domain.txt.ParseIssue
import br.com.estudos.app.domain.txt.Severity
import br.com.estudos.app.domain.video.YouTubeUrl
import java.util.UUID

/** Bloco de Teoria em memória: texto formatado (TEXT) ou vídeo do YouTube (VIDEO). */
data class TheoryBlockData(
    val id: String,
    val type: String,
    val title: String,
    /** Código LIBTEXTO (TEXT). */
    val content: String,
    val url: String,
    val videoId: String,
    /** Nome do arquivo da miniatura DENTRO DO PACOTE (ex.: abc.jpg); vazio se não houver. */
    val thumb: String,
    val titleManual: Boolean,
    val favorite: Boolean
)

data class TheoryFile(
    val version: Int,
    val folderName: String,
    val blocks: List<TheoryBlockData>,
    val issues: List<ParseIssue>,
    val fatal: Boolean
)

/**
 * TXT da Teoria de uma pasta (versão 1):
 *   [TIPO_ARQUIVO] TEORIA_LIBRAS / [VERSAO_FORMATO] 1 / [NOME_PASTA] ...
 *   [INICIO_BLOCO] [ID] [TIPO] TEXTO|VIDEO [TITULO] [CONTEUDO] (código LIBTEXTO) [URL] [ID_VIDEO]
 *   [TITULO_MANUAL] [MINIATURA] [FAVORITO] [FIM_BLOCO]
 */
object TheoryTxt {
    const val TYPE = "TEORIA_LIBRAS"
    const val VERSION = 1
    const val FILE_NAME = "teoria.txt"

    fun write(blocks: List<TheoryBlockData>, folderName: String): String {
        val sb = StringBuilder()
        fun put(key: String, value: String) {
            sb.append('[').append(key).append("] ").append(value).append('\n')
        }
        put("TIPO_ARQUIVO", TYPE)
        put("VERSAO_FORMATO", VERSION.toString())
        put("NOME_PASTA", Esc.text(folderName))
        sb.append('\n')
        for (b in blocks) {
            put("INICIO_BLOCO", "")
            put("ID", b.id)
            put("TIPO", if (b.type == "VIDEO") "VIDEO" else "TEXTO")
            put("TITULO", Esc.text(b.title))
            put("CONTEUDO", Esc.text(b.content))
            put("URL", Esc.text(b.url))
            put("ID_VIDEO", b.videoId)
            put("TITULO_MANUAL", if (b.titleManual) "1" else "0")
            put("MINIATURA", Esc.text(b.thumb))
            put("FAVORITO", if (b.favorite) "1" else "0")
            put("FIM_BLOCO", "")
            sb.append('\n')
        }
        return sb.toString()
    }

    private val MARKER = Regex("^\\[([A-Za-z_]+)\\]")

    private class B {
        var id = ""; var type = ""; var title = ""; var content = ""; var url = ""; var videoId = ""
        var thumb = ""; var manual = false; var favorite = false; var line = 0
    }

    fun parse(raw: String): TheoryFile {
        val issues = mutableListOf<ParseIssue>()
        fun error(line: Int, message: String) { issues.add(ParseIssue(line, Severity.ERROR, message)) }
        fun warn(line: Int, message: String) { issues.add(ParseIssue(line, Severity.WARNING, message)) }
        var version = 1
        var folderName = ""
        var fatal = false
        var typeOk = false
        val blocks = mutableListOf<TheoryBlockData>()
        var current: B? = null

        fun close() {
            val b = current ?: return
            current = null
            when (b.type.trim().uppercase()) {
                "TEXTO" -> {
                    if (b.title.isBlank() && b.content.isBlank()) {
                        error(b.line, "Bloco de texto sem título nem conteúdo.")
                        return
                    }
                    blocks.add(TheoryBlockData(b.id.ifBlank { UUID.randomUUID().toString() }, "TEXT", b.title, b.content, "", "", "", false, b.favorite))
                }
                "VIDEO" -> {
                    val ref = YouTubeUrl.parse(b.url)
                    if (ref == null) {
                        error(b.line, "Vídeo com link do YouTube inválido (\"${b.url}\").")
                        return
                    }
                    blocks.add(
                        TheoryBlockData(
                            b.id.ifBlank { UUID.randomUUID().toString() }, "VIDEO", b.title, "", ref.canonicalUrl,
                            ref.id, b.thumb, b.manual, b.favorite
                        )
                    )
                }
                else -> error(b.line, "Bloco com tipo inválido (\"${b.type}\"). Use TEXTO ou VIDEO.")
            }
        }

        for ((index, rawLine) in raw.removePrefix("\uFEFF").lines().withIndex()) {
            val lineNo = index + 1
            val line = rawLine.trimStart()
            if (line.isBlank()) continue
            val m = MARKER.find(line)
            if (m == null) { warn(lineNo, "Linha sem marcador ignorada."); continue }
            val key = m.groupValues[1].uppercase()
            val rest = line.substring(m.range.last + 1)
            val value = if (rest.startsWith(" ")) rest.substring(1) else rest
            val b = current
            when (key) {
                "INICIO_BLOCO" -> {
                    if (b != null) { fatal = true; error(lineNo, "[INICIO_BLOCO] dentro de outro bloco.") }
                    current = B().also { it.line = lineNo }
                }
                "FIM_BLOCO" -> {
                    if (b == null) { fatal = true; error(lineNo, "[FIM_BLOCO] sem [INICIO_BLOCO].") } else close()
                }
                else -> if (b == null) {
                    when (key) {
                        "TIPO_ARQUIVO" -> {
                            typeOk = value.trim().uppercase() == TYPE
                            if (!typeOk) { fatal = true; error(lineNo, "Este arquivo não é de teoria (tipo \"${value.trim()}\").") }
                        }
                        "VERSAO_FORMATO" -> {
                            val v = value.trim().toIntOrNull()
                            if (v == null || v < 1) warn(lineNo, "Versão do formato inválida; lida como versão 1.")
                            else {
                                version = v
                                if (v > VERSION) { fatal = true; error(lineNo, "Formato versão $v é mais novo que o suportado (versão $VERSION).") }
                            }
                        }
                        "NOME_PASTA" -> folderName = Esc.untext(value)
                        else -> warn(lineNo, "Cabeçalho desconhecido [$key] ignorado.")
                    }
                } else {
                    when (key) {
                        "ID" -> b.id = value.trim()
                        "TIPO" -> b.type = value
                        "TITULO" -> b.title = Esc.untext(value)
                        "CONTEUDO" -> b.content = Esc.untext(value)
                        "URL" -> b.url = Esc.untext(value).trim()
                        "ID_VIDEO" -> b.videoId = value.trim()
                        "TITULO_MANUAL" -> b.manual = value.trim() == "1"
                        "MINIATURA" -> b.thumb = Esc.untext(value).trim()
                        "FAVORITO" -> b.favorite = value.trim() == "1"
                        else -> warn(lineNo, "Campo [$key] ignorado em bloco.")
                    }
                }
            }
        }
        if (current != null) { fatal = true; error(0, "Arquivo terminou com um bloco aberto (falta [FIM_BLOCO]).") }
        if (!typeOk && !fatal) { fatal = true; error(0, "Arquivo sem [TIPO_ARQUIVO] $TYPE.") }
        return TheoryFile(version, folderName, blocks.toList(), issues.sortedBy { it.line }, fatal)
    }
}
