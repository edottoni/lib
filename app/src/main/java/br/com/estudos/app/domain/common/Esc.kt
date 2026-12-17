package br.com.estudos.app.domain.common

/**
 * Escape reversível usado nos TXT de sinais e de gramática (e nos dados compostos do banco).
 *
 *   \  -> \\      quebra de linha -> \n      retorno de carro -> \r      tab -> \t
 *   ;  -> \;      (somente dentro de listas separadas por ponto e vírgula)
 *
 * Com isso um valor sempre cabe em UMA linha, e textos com colchetes, ponto e vírgula, barras
 * invertidas ou até com a aparência de marcadores ("[1sinal] x") voltam idênticos ao original.
 */
object Esc {
    fun text(value: String): String = escape(value, false)

    fun untext(value: String): String = unescape(value)

    private fun escape(value: String, escapeSemicolon: Boolean): String {
        val sb = StringBuilder(value.length + 8)
        for (c in value) {
            when (c) {
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                ';' -> if (escapeSemicolon) sb.append("\\;") else sb.append(c)
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun unescape(value: String): String {
        val sb = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                when (val n = value[i + 1]) {
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    else -> sb.append(n) // \\ -> \ , \; -> ; , \x -> x
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    /** Junta itens com ";" escapando o ";" dentro de cada item. */
    fun joinList(items: List<String>): String = items.joinToString(";") { escape(it, true) }

    /** Separa por ";" que não esteja escapado e desfaz o escape de cada item. Texto vazio = lista vazia. */
    fun splitList(value: String): List<String> {
        if (value.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                current.append(c).append(value[i + 1])
                i += 2
            } else if (c == ';') {
                result.add(unescape(current.toString()))
                current.setLength(0)
                i++
            } else {
                current.append(c)
                i++
            }
        }
        result.add(unescape(current.toString()))
        return result
    }

    /** Tabelas pequenas (linhas x campos) usadas nas colunas estruturadas do banco. */
    fun encodeTable(rows: List<List<String>>): String =
        rows.joinToString("\n") { row -> row.joinToString("\t") { escape(it, false) } }

    fun decodeTable(data: String): List<List<String>> {
        if (data.isEmpty()) return emptyList()
        return data.split("\n").map { line -> line.split("\t").map { unescape(it) } }
    }
}
