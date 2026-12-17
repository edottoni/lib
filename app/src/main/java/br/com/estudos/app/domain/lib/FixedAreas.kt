package br.com.estudos.app.domain.lib

/**
 * As TRÊS áreas fixas do Lib. Cada uma é um registro de "curso" interno com ID fixo (o usuário nunca vê a
 * palavra curso): Sinais guarda a biblioteca de sinais, Gramática guarda a gramática e Teoria é a única
 * área onde o usuário cria pastas.
 */
object FixedAreas {
    const val SIGNS_COURSE = "lib-fixed-signs"
    const val GRAMMAR_COURSE = "lib-fixed-grammar"
    const val THEORY_COURSE = "lib-fixed-theory"

    /** Pasta interna (kind SIGNS) que contém TODOS os sinais. */
    const val SIGNS_FOLDER = "lib-fixed-signs-folder"

    /** Pasta interna (kind GRAMMAR) com os modos básico e espacial. */
    const val GRAMMAR_FOLDER = "lib-fixed-grammar-folder"
    const val GRAMMAR_BASIC_MODE = "lib-fixed-grammar-basic"
    const val GRAMMAR_SPACE_MODE = "lib-fixed-grammar-space"

    val COURSE_IDS = setOf(SIGNS_COURSE, GRAMMAR_COURSE, THEORY_COURSE)

    fun isFixedCourse(id: String): Boolean = id in COURSE_IDS

    fun isFixedFolder(id: String): Boolean = id == SIGNS_FOLDER || id == GRAMMAR_FOLDER

    /** Nomes de pasta de primeiro nível de um ZIP que representam as áreas fixas (sem diferenciar acentos/maiúsculas). */
    fun areaOfName(name: String): String? = when (name.trim().lowercase().replace("á", "a")) {
        "teoria" -> THEORY_COURSE
        "sinais" -> SIGNS_COURSE
        "gramatica" -> GRAMMAR_COURSE
        else -> null
    }
}
