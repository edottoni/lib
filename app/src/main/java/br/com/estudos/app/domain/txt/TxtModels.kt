package br.com.estudos.app.domain.txt

enum class Severity { ERROR, WARNING }

/** `line` é 1-based; 0 significa problema geral do arquivo. */
data class ParseIssue(val line: Int, val severity: Severity, val message: String)

data class ParsedQuestion(
    val sourceLine: Int,
    val text: String,
    val correct: String,
    val wrongAnswers: List<String>,
    val hints: List<String>,
    /** Número X do código [EX] escrito logo antes da questão (liga a questão às mídias EX.*). */
    val mediaCode: Int? = null
)

data class ParseResult(
    val questions: List<ParsedQuestion>,
    val issues: List<ParseIssue>,
    /** Quantas linhas [Pergunta] foram encontradas (válidas ou não). */
    val detectedQuestions: Int,
    /** Material de apoio geral do exercício (linha [Apoio], texto formatado ou simples). */
    val support: String = ""
) {
    val invalidQuestions: Int get() = detectedQuestions - questions.size
}
