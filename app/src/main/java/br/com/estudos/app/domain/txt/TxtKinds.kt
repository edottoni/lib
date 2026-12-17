package br.com.estudos.app.domain.txt

enum class TxtKind { EXERCISE, SIGNS, GRAMMAR }

/** Descobre o tipo de um TXT para não importar um arquivo no lugar errado. */
object TxtKinds {
    private val TYPE_LINE = Regex("^\\[\\s*TIPO_ARQUIVO\\s*\\]\\s*(.*)$", RegexOption.IGNORE_CASE)
    private val SIGN_LINE = Regex("^\\[\\s*\\d+\\s*sinal\\s*\\]", RegexOption.IGNORE_CASE)
    private val QUESTION_LINE = Regex("^\\[\\s*pergunta\\s*\\]", RegexOption.IGNORE_CASE)

    fun detect(raw: String): TxtKind {
        var seen = 0
        for (line in raw.removePrefix("\uFEFF").lines()) {
            val t = line.trim()
            if (t.isEmpty()) continue
            if (++seen > 300) break
            val type = TYPE_LINE.find(t)
            if (type != null) {
                val value = type.groupValues[1].trim().uppercase()
                if (value == "GRAMATICA_LIBRAS") return TxtKind.GRAMMAR
                if (value == "SINAIS_LIBRAS") return TxtKind.SIGNS
            }
            if (SIGN_LINE.containsMatchIn(t)) return TxtKind.SIGNS
            if (QUESTION_LINE.containsMatchIn(t)) return TxtKind.EXERCISE
        }
        return TxtKind.EXERCISE
    }

    fun label(kind: TxtKind): String = when (kind) {
        TxtKind.EXERCISE -> "exercício"
        TxtKind.SIGNS -> "sinais de Libras"
        TxtKind.GRAMMAR -> "gramática da Libras"
    }
}
