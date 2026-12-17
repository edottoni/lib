package br.com.estudos.app.domain.lib

import br.com.estudos.app.domain.rich.LineKind
import br.com.estudos.app.domain.rich.RichCodec
import br.com.estudos.app.domain.rich.RichDoc

/** Converte materiais antigos da gramática (Título e Link) em texto formatado, sem perder o conteúdo. */
object LegacyMaterial {
    fun toCode(type: String, title: String, content: String, url: String): String {
        val doc = when (type) {
            "TITLE" -> RichDoc.plain(title.trim()).updateLines(0..0) { it.copy(kind = LineKind.H1) }
            else -> {
                val head = title.trim().ifEmpty { "Link" }
                val body = listOf(content.trim(), url.trim()).filter { it.isNotEmpty() }
                val text = (listOf(head) + body).joinToString("\n")
                RichDoc.plain(text).applyStyle(0, head.length) { it.copy(bold = true) }
            }
        }
        return RichCodec.encode(doc)
    }
}
