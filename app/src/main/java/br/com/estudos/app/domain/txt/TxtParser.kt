package br.com.estudos.app.domain.txt

import br.com.estudos.app.domain.common.Esc

/**
 * Lê o formato de exercícios em TXT. Marcadores e conteúdo ficam na MESMA linha:
 * [E1] (opcional, logo antes da pergunta), [Pergunta], [correta], [1errada], [2errada]..., [1dica]...
 *
 * [E1] liga a questão às mídias da pasta media/<exercício>/ cujo nome começa com E1.
 * Pode vir sozinho na linha anterior ao [Pergunta] ou na mesma linha: "[E1] [Pergunta] texto".
 *
 * Política: nada é descartado em silêncio. Qualquer linha que não possa ser
 * interpretada gera um ERRO e invalida a questão a que pertence. Duplicidades
 * de numeração e códigos [E] problemáticos geram AVISO.
 */
object TxtParser {
    private val WRONG_MARKER = Regex("^(\\d+)\\s*errada$")
    private val HINT_MARKER = Regex("^(\\d+)\\s*dica$")
    private val CODE_MARKER = Regex("^e(\\d+)$")

    private class Numbered(val number: Int, val line: Int, val text: String)

    private class Draft(val line: Int, val text: String) {
        var correct: String? = null
        var code: Int? = null
        val wrongs = mutableListOf<Numbered>()
        val hints = mutableListOf<Numbered>()
        var invalid = false
    }

    fun parse(raw: String): ParseResult {
        val issues = mutableListOf<ParseIssue>()
        val valid = mutableListOf<ParsedQuestion>()
        val usedCodes = mutableSetOf<Int>()
        var detected = 0
        var current: Draft? = null
        var pendingCode: Int? = null
        var pendingCodeLine = 0
        var support = ""

        fun error(line: Int, message: String) {
            issues.add(ParseIssue(line, Severity.ERROR, message))
        }

        fun warning(line: Int, message: String) {
            issues.add(ParseIssue(line, Severity.WARNING, message))
        }

        fun finish() {
            val d = current ?: return
            current = null
            val correct = d.correct
            var ok = !d.invalid
            if (correct == null) {
                error(d.line, "A questão não tem alternativa correta ([correta]).")
                ok = false
            }
            if (d.wrongs.isEmpty()) {
                error(d.line, "A questão não tem nenhuma alternativa incorreta ([1errada]).")
                ok = false
            }
            if (ok && correct != null) {
                d.wrongs
                    .filter { it.text.equals(correct, ignoreCase = true) }
                    .forEach { warning(it.line, "Uma alternativa errada é igual à correta.") }
                valid.add(
                    ParsedQuestion(
                        sourceLine = d.line,
                        text = d.text,
                        correct = correct,
                        wrongAnswers = d.wrongs.sortedBy { it.number }.map { it.text },
                        hints = d.hints.sortedBy { it.number }.map { it.text },
                        mediaCode = d.code
                    )
                )
            }
        }

        fun handle(lineNo: Int, line: String) {
            if (line.isEmpty()) return

            if (!line.startsWith("[")) {
                val d = current
                if (d == null) {
                    error(lineNo, "Conteúdo sem questão associada: a linha vem antes do primeiro [Pergunta].")
                } else {
                    d.invalid = true
                    error(
                        lineNo,
                        "Linha sem marcador. Cada marcador e o seu texto precisam estar na mesma linha (ex.: [correta] texto)."
                    )
                }
                return
            }

            val close = line.indexOf(']')
            if (close < 0) {
                val d = current
                if (d == null) {
                    error(lineNo, "Conteúdo sem questão associada: a linha vem antes do primeiro [Pergunta].")
                } else {
                    d.invalid = true
                    error(lineNo, "Marcador sem o fechamento \"]\".")
                }
                return
            }

            val markerRaw = line.substring(1, close).trim()
            val marker = markerRaw.lowercase()
            val content = line.substring(close + 1).trim()
            val wrongNumber = WRONG_MARKER.matchEntire(marker)?.groupValues?.get(1)?.toIntOrNull()
            val hintNumber = HINT_MARKER.matchEntire(marker)?.groupValues?.get(1)?.toIntOrNull()
            val codeNumber = CODE_MARKER.matchEntire(marker)?.groupValues?.get(1)?.toIntOrNull()

            // Um [E..] só vale se o próximo marcador for [Pergunta].
            val waiting = pendingCode
            if (codeNumber == null && marker != "pergunta" && waiting != null) {
                warning(pendingCodeLine, "[E$waiting] precisa vir logo antes de [Pergunta]; foi ignorado.")
                pendingCode = null
            }

            when {
                codeNumber != null -> {
                    if (pendingCode != null) {
                        warning(lineNo, "Mais de um código [E..] antes da mesma questão; vale o último.")
                    }
                    pendingCode = codeNumber
                    pendingCodeLine = lineNo
                    if (content.isNotEmpty()) handle(lineNo, content)
                }

                marker == "pergunta" -> {
                    finish()
                    detected++
                    val d = Draft(lineNo, content)
                    val code = pendingCode
                    pendingCode = null
                    if (code != null) {
                        if (usedCodes.add(code)) {
                            d.code = code
                        } else {
                            warning(
                                pendingCodeLine,
                                "Código [E$code] repetido neste arquivo: as mídias E$code ficam ligadas só à primeira questão que o usa."
                            )
                        }
                    }
                    if (content.isEmpty()) {
                        d.invalid = true
                        error(lineNo, "Questão vazia: o [Pergunta] não tem enunciado.")
                    }
                    current = d
                }

                marker == "apoio" -> {
                    support = Esc.untext(content)
                }

                marker == "correta" -> {
                    val d = current
                    if (d == null) {
                        error(lineNo, "[correta] aparece antes de qualquer [Pergunta].")
                    } else if (d.correct != null) {
                        d.invalid = true
                        error(lineNo, "Há mais de um [correta] na mesma questão.")
                    } else if (content.isEmpty()) {
                        d.invalid = true
                        error(lineNo, "[correta] sem texto.")
                    } else {
                        d.correct = content
                    }
                }

                wrongNumber != null -> {
                    val d = current
                    if (d == null) {
                        error(lineNo, "[${wrongNumber}errada] aparece antes de qualquer [Pergunta].")
                    } else if (content.isEmpty()) {
                        warning(lineNo, "Alternativa vazia ignorada ([${wrongNumber}errada] sem texto).")
                    } else {
                        val previous = d.wrongs.firstOrNull { it.number == wrongNumber }
                        if (previous != null) {
                            warning(
                                lineNo,
                                "Marcador [${wrongNumber}errada] repetido (já usado na linha ${previous.line}). As duas alternativas foram mantidas."
                            )
                        }
                        d.wrongs.add(Numbered(wrongNumber, lineNo, content))
                    }
                }

                hintNumber != null -> {
                    val d = current
                    if (d == null) {
                        error(lineNo, "[${hintNumber}dica] aparece antes de qualquer [Pergunta].")
                    } else if (content.isEmpty()) {
                        warning(lineNo, "Dica vazia ignorada ([${hintNumber}dica] sem texto).")
                    } else {
                        val previous = d.hints.firstOrNull { it.number == hintNumber }
                        if (previous != null) {
                            warning(
                                lineNo,
                                "Marcador [${hintNumber}dica] repetido (já usado na linha ${previous.line}). As duas dicas foram mantidas."
                            )
                        }
                        d.hints.add(Numbered(hintNumber, lineNo, content))
                    }
                }

                else -> {
                    val d = current
                    if (d == null) {
                        error(lineNo, "Conteúdo sem questão associada: a linha vem antes do primeiro [Pergunta].")
                    } else {
                        d.invalid = true
                        error(
                            lineNo,
                            "Marcador desconhecido [$markerRaw]. Use [E1], [Pergunta], [correta], [1errada] ou [1dica] (com número)."
                        )
                    }
                }
            }
        }

        val text = raw.removePrefix("\uFEFF")
        for ((index, rawLine) in text.lines().withIndex()) {
            handle(index + 1, rawLine.trim())
        }
        finish()

        val leftover = pendingCode
        if (leftover != null) {
            warning(pendingCodeLine, "[E$leftover] no fim do arquivo, sem [Pergunta] depois; foi ignorado.")
        }
        if (detected == 0) {
            error(0, "Nenhuma questão encontrada. O arquivo precisa ter linhas começando com [Pergunta].")
        }

        return ParseResult(valid, issues.sortedBy { it.line }, detected, support)
    }
}
