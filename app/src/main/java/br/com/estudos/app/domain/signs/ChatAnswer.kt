package br.com.estudos.app.domain.signs

/** Texto que o botão "Perguntar ao chat" copia, com o nome do sinal. */
object ChatPrompt {
    fun build(signName: String): String {
        val name = signName.trim().ifEmpty { "(nome do sinal)" }
        return """
            Você é especialista em Libras (Língua Brasileira de Sinais). Responda em português do Brasil sobre o sinal "$name".
            Use EXATAMENTE os rótulos abaixo, um por linha. Se o sinal tiver mais de um significado, repita o bloco com SIGNIFICADO 2, SIGNIFICADO 3 e assim por diante.

            SIGNIFICADO 1: (nome curto do significado)
            DEFINICAO 1: (definição em uma ou duas frases)
            EXEMPLO 1: (uma frase de exemplo)
            EXEMPLO 1: (outra frase de exemplo, se houver)
            CLASSIFICACAO 1: (uma ou mais entre: Outro; Substantivo; Verbo; Adjetivo; Advérbio; Pronome; Numeral; Articulador de pergunta; Conjunção; Preposição; Interjeição; Classificador)
            OBSERVACAO 1: (observação sobre este significado, se houver)
            OBSERVACOES GERAIS: (observações sobre o sinal como um todo, se houver)

            Não escreva nada fora desses rótulos.
        """.trimIndent()
    }
}

data class ChatMeaning(
    val title: String,
    val definition: String,
    val examples: List<String>,
    val classCodes: List<Int>,
    val notes: String
)

data class ChatResult(
    val meanings: List<ChatMeaning>,
    val generalNotes: String,
    val warnings: List<String>
) {
    val isEmpty: Boolean get() = meanings.isEmpty() && generalNotes.isBlank()
}

/**
 * Lê só os campos que o app reconhece no texto colado; o resto (introdução, markdown, comentários) é ignorado.
 * Rótulos aceitos (sem diferenciar maiúsculas, acentos ou enfeites como **, - ou #): SIGNIFICADO, DEFINICAO,
 * EXEMPLO, CLASSIFICACAO (ou CLASSE), OBSERVACAO (do significado) e OBSERVACOES / OBSERVACOES GERAIS (do sinal).
 */
object ChatAnswerParser {
    private val LINE = Regex("^[\\s>*#\\-•·]*(?:\\*\\*|__)?\\s*([A-Za-zÀ-ÿ ]{3,22}?)\\s*(\\d{1,2})?\\s*(?:\\*\\*|__)?\\s*[:：]\\s*(?:\\*\\*|__)?\\s*(.*)$")

    private class Builder {
        var title = ""
        var definition = ""
        val examples = mutableListOf<String>()
        val classes = mutableListOf<Int>()
        var notes = ""
        fun touched(): Boolean = title.isNotEmpty() || definition.isNotEmpty() || examples.isNotEmpty() || classes.isNotEmpty() || notes.isNotEmpty()
    }

    private val CLASS_WORDS: Map<String, Int> = mapOf(
        "outro" to 0, "outros" to 0,
        "substantivo" to 1, "nome" to 1,
        "verbo" to 2,
        "adjetivo" to 3,
        "adverbio" to 4,
        "pronome" to 5,
        "numeral" to 6, "numero" to 6,
        "articulador de pergunta" to 7, "pergunta" to 7, "interrogativo" to 7,
        "conjuncao" to 8,
        "preposicao" to 9,
        "interjeicao" to 10,
        "classificador" to 11, "construcao classificadora" to 11,
        "classificador / construcao classificadora" to 11
    )

    fun parse(raw: String): ChatResult {
        val warnings = mutableListOf<String>()
        val byNumber = linkedMapOf<Int, Builder>()
        var current: Builder? = null
        var nextImplicit = 1
        var general = ""

        fun builderFor(number: Int?): Builder {
            if (number != null) return byNumber.getOrPut(number) { Builder() }
            val cur = current
            if (cur != null) return cur
            return byNumber.getOrPut(nextImplicit) { Builder() }
        }

        for (line in raw.replace("\r", "").split('\n')) {
            val m = LINE.find(line) ?: continue
            val label = TextNorm.normalize(m.groupValues[1]).replace(Regex("\\s+"), " ")
            val number = m.groupValues[2].toIntOrNull()
            val value = m.groupValues[3].trim().trim('*', '_').trim()
            if (value.isEmpty()) continue
            when (label) {
                "significado" -> {
                    val b = if (number != null) byNumber.getOrPut(number) { Builder() } else Builder().also { byNumber[nextImplicit] = it }
                    if (b.title.isEmpty()) b.title = value
                    current = b
                    nextImplicit = (byNumber.keys.maxOrNull() ?: 0) + 1
                }
                "definicao" -> builderFor(number).also { if (it.definition.isEmpty()) it.definition = value; current = it }
                "exemplo", "exemplos" -> builderFor(number).also { it.examples.add(value); current = it }
                "classificacao", "classe", "classe gramatical", "classificacao gramatical" -> {
                    val b = builderFor(number)
                    current = b
                    for (code in parseClasses(value, warnings)) if (code !in b.classes) b.classes.add(code)
                }
                "observacao" -> builderFor(number).also { it.notes = if (it.notes.isEmpty()) value else it.notes + "\n" + value; current = it }
                "observacoes gerais", "observacoes", "observacao geral" -> general = if (general.isEmpty()) value else general + "\n" + value
                else -> {}
            }
        }
        val meanings = byNumber.entries.sortedBy { it.key }.map { it.value }.filter { it.touched() }.map {
            ChatMeaning(it.title, it.definition, it.examples.toList(), it.classes.sorted(), it.notes)
        }
        return ChatResult(meanings, general, warnings)
    }

    private fun parseClasses(value: String, warnings: MutableList<String>): List<Int> {
        val out = mutableListOf<Int>()
        val parts = value.split(';', ',', '|').map { it.trim().trim('.', ' ', '(', ')') }.filter { it.isNotEmpty() }
        for (part in parts) {
            val key = TextNorm.normalize(part).replace(Regex("\\s+"), " ")
            val number = key.toIntOrNull()
            val code = when {
                number != null && SignClass.fromCode(number) != null -> number
                else -> CLASS_WORDS[key] ?: CLASS_WORDS.entries.firstOrNull { key.startsWith(it.key) && it.key.length >= 5 }?.value
            }
            if (code == null) warnings.add("Classificação não reconhecida: \"$part\".") else out.add(code)
        }
        return out
    }
}
