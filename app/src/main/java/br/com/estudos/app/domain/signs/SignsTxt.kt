package br.com.estudos.app.domain.signs

import br.com.estudos.app.domain.common.Esc
import br.com.estudos.app.domain.txt.ParseIssue
import br.com.estudos.app.domain.txt.Severity

data class SignMeaningRecord(
    val title: String,
    val definition: String,
    val examples: List<String>,
    val classCodes: List<Int>,
    val notes: String
)

/** Um sinal lido de (ou a ser gravado em) um TXT de sinais. */
data class SignRecord(
    val number: Int,
    val line: Int,
    val id: String?,
    val name: String,
    val mediaNames: List<String>,
    val simple: Boolean,
    val componentNames: List<String>,
    val componentIds: List<String>,
    val classCodes: List<Int>,
    val meanings: List<SignMeaningRecord>,
    val notes: String,
    val contextText: String,
    val learned: Boolean,
    val folderName: String,
    val problems: List<ParseIssue>
) {
    val rejected: Boolean get() = problems.any { it.severity == Severity.ERROR }
}

data class SignsFile(
    val version: Int,
    val folderName: String,
    val records: List<SignRecord>,
    val issues: List<ParseIssue>,
    /** Arquivo inteiro inutilizável (tipo ou versão incompatível). */
    val fatal: Boolean
)

/**
 * TXT de sinais (versão 2). Cada sinal é um bloco de marcadores numerados:
 *   [1sinal] [1media] [1simples] [1composto] [1classificação] [1significados]   (ordem fixa do formato original)
 * seguidos de campos adicionais da versão 2:
 *   [1m.nome] [1m.def] [1m.ex]* [1m.cl] [1m.obs]  (um grupo por significado; m.nome abre um novo significado)
 *   [1id] [1composto_ids] [1contexto] [1aprendido] [1observacoes] [1pasta]
 * Arquivos antigos (só com os seis primeiros marcadores, sem cabeçalho) continuam sendo lidos.
 */
object SignsTxt {
    const val TYPE = "SINAIS_LIBRAS"
    const val VERSION = 2

    // ------------------------------------------------------------------ escrita

    fun write(records: List<SignRecord>, folderName: String): String {
        val sb = StringBuilder()
        sb.append("[TIPO_ARQUIVO] ").append(TYPE).append('\n')
        sb.append("[VERSAO_FORMATO] ").append(VERSION).append('\n')
        sb.append("[NOME_PASTA] ").append(Esc.text(folderName)).append('\n')
        sb.append('\n')
        records.forEachIndexed { index, r ->
            val n = index + 1
            val union = r.meanings.flatMap { it.classCodes }.ifEmpty { r.classCodes }
            sb.append("[${n}sinal] ").append(Esc.text(r.name)).append('\n')
            sb.append("[${n}media] ").append(Esc.joinList(r.mediaNames)).append('\n')
            sb.append("[${n}simples] ").append(if (r.simple) "1" else "0").append('\n')
            sb.append("[${n}composto] ").append(if (r.simple) "" else Esc.joinList(r.componentNames)).append('\n')
            sb.append("[${n}classificação] ").append(ClassCodes.format(union)).append('\n')
            sb.append("[${n}significados] ").append(r.meanings.size).append('\n')
            for (m in r.meanings) {
                sb.append("[${n}m.nome] ").append(Esc.text(m.title)).append('\n')
                sb.append("[${n}m.def] ").append(Esc.text(m.definition)).append('\n')
                for (ex in m.examples) sb.append("[${n}m.ex] ").append(Esc.text(ex)).append('\n')
                sb.append("[${n}m.cl] ").append(ClassCodes.format(m.classCodes)).append('\n')
                sb.append("[${n}m.obs] ").append(Esc.text(m.notes)).append('\n')
            }
            sb.append("[${n}id] ").append(r.id.orEmpty()).append('\n')
            sb.append("[${n}composto_ids] ").append(if (r.simple) "" else Esc.joinList(r.componentIds)).append('\n')
            sb.append("[${n}contexto] ").append(Esc.text(r.contextText)).append('\n')
            sb.append("[${n}aprendido] ").append(if (r.learned) "1" else "0").append('\n')
            sb.append("[${n}observacoes] ").append(Esc.text(r.notes)).append('\n')
            sb.append("[${n}pasta] ").append(Esc.text(r.folderName)).append('\n')
            sb.append('\n')
        }
        return sb.toString()
    }

    // ------------------------------------------------------------------ leitura

    private val RECORD_MARKER = Regex("^\\[(\\d+)([^\\]]*)\\]")
    private val HEADER_MARKER = Regex("^\\[([A-Za-z_]+)\\]")

    private class MeaningBuilder {
        var title = ""
        var definition = ""
        val examples = mutableListOf<String>()
        var classes = ""
        var notes = ""
    }

    private class RecordBuilder(val number: Int, val line: Int) {
        val fields = mutableMapOf<String, String>()
        val meanings = mutableListOf<MeaningBuilder>()
        val problems = mutableListOf<ParseIssue>()
    }

    private fun valueAfter(line: String, closeIndex: Int): String {
        val rest = line.substring(closeIndex + 1)
        return if (rest.startsWith(" ")) rest.substring(1) else rest
    }

    private fun parseBool(value: String?): Boolean? = when (value?.trim()?.lowercase()) {
        "1", "sim", "s", "true", "verdadeiro" -> true
        "0", "nao", "não", "n", "false", "falso" -> false
        else -> null
    }

    fun parse(raw: String): SignsFile {
        val issues = mutableListOf<ParseIssue>()
        var version = 1
        var folderName = ""
        var fatal = false
        val builders = mutableListOf<RecordBuilder>()
        var current: RecordBuilder? = null

        val text = raw.removePrefix("\uFEFF")
        for ((index, rawLine) in text.lines().withIndex()) {
            val lineNo = index + 1
            val line = rawLine.trimStart()
            if (line.isBlank()) continue

            val record = RECORD_MARKER.find(line)
            if (record != null) {
                val number = record.groupValues[1].toIntOrNull() ?: 0
                val field = TextNorm.normalize(record.groupValues[2])
                val value = valueAfter(line, record.range.last)
                var rb = current
                if (rb == null || rb.number != number) {
                    rb = RecordBuilder(number, lineNo)
                    builders.add(rb)
                    current = rb
                }
                when (field) {
                    "m.nome" -> rb.meanings.add(MeaningBuilder().also { it.title = Esc.untext(value) })
                    "m.def", "m.ex", "m.cl", "m.obs" -> {
                        if (rb.meanings.isEmpty()) {
                            rb.meanings.add(MeaningBuilder())
                            rb.problems.add(
                                ParseIssue(lineNo, Severity.WARNING, "Campo de significado sem [${number}m.nome] antes; criado um significado sem nome.")
                            )
                        }
                        val m = rb.meanings.last()
                        when (field) {
                            "m.def" -> m.definition = Esc.untext(value)
                            "m.ex" -> m.examples.add(Esc.untext(value))
                            "m.cl" -> m.classes = value
                            else -> m.notes = Esc.untext(value)
                        }
                    }
                    "sinal", "media", "simples", "composto", "classificacao", "significados",
                    "id", "composto_ids", "contexto", "aprendido", "observacoes", "pasta" -> rb.fields[field] = value
                    else -> rb.problems.add(
                        ParseIssue(lineNo, Severity.WARNING, "Campo desconhecido [${number}${record.groupValues[2]}] ignorado.")
                    )
                }
                continue
            }

            val header = HEADER_MARKER.find(line)
            if (header != null && current == null) {
                val key = header.groupValues[1].uppercase()
                val value = valueAfter(line, header.range.last).trim()
                when (key) {
                    "TIPO_ARQUIVO" -> if (value.uppercase() != TYPE) {
                        fatal = true
                        issues.add(ParseIssue(lineNo, Severity.ERROR, "Este arquivo não é de sinais (tipo \"$value\")."))
                    }
                    "VERSAO_FORMATO" -> {
                        val v = value.toIntOrNull()
                        if (v == null || v < 1) {
                            issues.add(ParseIssue(lineNo, Severity.WARNING, "Versão do formato inválida (\"$value\"); lido como versão 1."))
                        } else {
                            version = v
                            if (v > VERSION) {
                                fatal = true
                                issues.add(
                                    ParseIssue(lineNo, Severity.ERROR, "Formato versão $v é mais novo que o suportado (versão $VERSION). Atualize o app.")
                                )
                            }
                        }
                    }
                    "NOME_PASTA" -> folderName = Esc.untext(valueAfter(line, header.range.last))
                    else -> issues.add(ParseIssue(lineNo, Severity.WARNING, "Cabeçalho desconhecido [${header.groupValues[1]}] ignorado."))
                }
                continue
            }

            val target = current
            if (target != null) {
                target.problems.add(ParseIssue(lineNo, Severity.WARNING, "Linha sem marcador ignorada."))
            } else {
                issues.add(ParseIssue(lineNo, Severity.WARNING, "Linha ignorada (fora de qualquer sinal)."))
            }
        }

        val records = builders.map { finish(it) }
        records.forEach { issues.addAll(it.problems) }
        if (!fatal && records.isEmpty()) {
            fatal = true
            issues.add(ParseIssue(0, Severity.ERROR, "Nenhum sinal encontrado. O arquivo precisa ter linhas como [1sinal] nome."))
        }
        return SignsFile(version, folderName, records, issues.sortedBy { it.line }, fatal)
    }

    private fun finish(b: RecordBuilder): SignRecord {
        val problems = b.problems
        val f = b.fields
        val name = Esc.untext(f["sinal"] ?: "").trim()
        if (name.isEmpty()) {
            problems.add(ParseIssue(b.line, Severity.ERROR, "Registro ${b.number} sem nome ([${b.number}sinal])."))
        }
        val mediaNames = Esc.splitList(f["media"] ?: "").filter { it.isNotBlank() }
        val componentNames = Esc.splitList(f["composto"] ?: "").filter { it.isNotBlank() }
        val componentIds = Esc.splitList(f["composto_ids"] ?: "").filter { it.isNotBlank() }

        val declared = parseBool(f["simples"])
        if (f["simples"] != null && f["simples"]!!.isNotBlank() && declared == null) {
            problems.add(ParseIssue(b.line, Severity.WARNING, "Valor de [${b.number}simples] inválido (\"${f["simples"]}\"); o tipo foi deduzido dos componentes."))
        }
        val hasComponents = componentNames.isNotEmpty() || componentIds.isNotEmpty()
        val simple = declared ?: !hasComponents
        if (!simple && !hasComponents) {
            problems.add(ParseIssue(b.line, Severity.ERROR, "Sinal composto \"$name\" sem componentes."))
        }
        if (simple && hasComponents) {
            problems.add(ParseIssue(b.line, Severity.WARNING, "Sinal simples \"$name\" tinha componentes; foram ignorados."))
        }

        fun codes(text: String, where: String): List<Int> {
            val parsed = ClassCodes.parse(text)
            parsed.invalid.forEach {
                problems.add(ParseIssue(b.line, Severity.WARNING, "Classificação inválida \"$it\" em $where; ignorada."))
            }
            parsed.unknown.forEach {
                problems.add(ParseIssue(b.line, Severity.WARNING, "Código de classificação desconhecido ($it) em $where; ignorado."))
            }
            return parsed.valid
        }

        val signCodes = codes(f["classificacao"] ?: "", "[${b.number}classificação]")
        var meanings = b.meanings.mapIndexed { i, m ->
            SignMeaningRecord(m.title, m.definition, m.examples.toList(), codes(m.classes, "significado ${i + 1}"), m.notes)
        }
        if (meanings.isEmpty() && signCodes.isNotEmpty()) {
            // Arquivo da versão 1: a classificação do sinal vira um significado padrão.
            meanings = listOf(SignMeaningRecord("", "", emptyList(), signCodes, ""))
        }
        return SignRecord(
            number = b.number,
            line = b.line,
            id = (f["id"] ?: "").trim().ifEmpty { null },
            name = name,
            mediaNames = mediaNames,
            simple = simple,
            componentNames = if (simple) emptyList() else componentNames,
            componentIds = if (simple) emptyList() else componentIds,
            classCodes = signCodes,
            meanings = meanings,
            notes = Esc.untext(f["observacoes"] ?: ""),
            contextText = Esc.untext(f["contexto"] ?: ""),
            learned = parseBool(f["aprendido"]) ?: false,
            folderName = Esc.untext(f["pasta"] ?: ""),
            problems = problems.toList()
        )
    }
}
