package br.com.estudos.app.domain.signs

import br.com.estudos.app.data.SignEntity
import br.com.estudos.app.data.SignMediaEntity
import br.com.estudos.app.data.SignMeaningEntity

/** Classificações gramaticais, com os códigos EXATOS do formato de intercâmbio. 0 (Outro) é uma classe válida. */
enum class SignClass(val code: Int, val label: String) {
    OTHER(0, "Outro"),
    NOUN(1, "Substantivo"),
    VERB(2, "Verbo"),
    ADJECTIVE(3, "Adjetivo"),
    ADVERB(4, "Advérbio"),
    PRONOUN(5, "Pronome"),
    NUMERAL(6, "Numeral"),
    QUESTION(7, "Articulador de pergunta"),
    CONJUNCTION(8, "Conjunção"),
    PREPOSITION(9, "Preposição"),
    INTERJECTION(10, "Interjeição"),
    CLASSIFIER(11, "Classificador / construção classificadora");

    companion object {
        fun fromCode(code: Int): SignClass? = values().firstOrNull { it.code == code }
        fun label(code: Int): String = fromCode(code)?.label ?: "Código $code"
    }
}

object ClassCodes {
    data class Parsed(val valid: List<Int>, val invalid: List<String>, val unknown: List<Int>)

    /** "1;2;x;99" -> válidos [1,2], inválidos ["x"], desconhecidos [99]. Não converte nada em outra classe. */
    fun parse(text: String): Parsed {
        val valid = mutableListOf<Int>()
        val invalid = mutableListOf<String>()
        val unknown = mutableListOf<Int>()
        text.split(';').map { it.trim() }.filter { it.isNotEmpty() }.forEach { token ->
            val n = token.toIntOrNull()
            when {
                n == null -> invalid.add(token)
                SignClass.fromCode(n) == null -> unknown.add(n)
                n !in valid -> valid.add(n)
            }
        }
        return Parsed(valid, invalid, unknown)
    }

    fun format(codes: Collection<Int>): String = codes.distinct().sorted().joinToString(";")

    fun of(meaning: SignMeaningEntity): List<Int> = parse(meaning.classCodes).valid
}

/** Verificações sobre os componentes de um sinal composto (sempre por ID interno). */
object SignGraph {
    /**
     * `true` se definir [newComponents] como componentes de [signId] criaria um ciclo
     * (o sinal ser componente de si mesmo, direta ou indiretamente).
     */
    fun hasCycle(signId: String, newComponents: List<String>, componentsOf: (String) -> List<String>): Boolean {
        if (signId in newComponents) return true
        val seen = mutableSetOf<String>()
        val stack = ArrayDeque<String>()
        stack.addAll(newComponents)
        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            if (current == signId) return true
            if (!seen.add(current)) continue
            stack.addAll(componentsOf(current))
        }
        return false
    }
}

/**
 * Nomes dos arquivos de mídia no padrão  nomedosinal + ft|vd + med + número + extensão
 * (ex.: correrftmed1.jpg, corrervdmed1.mp4). Fotos e vídeos têm sequências INDEPENDENTES, sempre de 1
 * e sem lacunas: os nomes são calculados a partir da ordem atual das mídias, então remover ou
 * reordenar renumera automaticamente e renomear o sinal renomeia todos. O arquivo físico guarda um
 * nome interno estável (a ligação com o sinal nunca depende do nome do arquivo).
 */
object SignMediaNaming {
    const val IMAGE = "IMAGE"

    /** Nome-base normalizado: minúsculas, sem acentos, só letras e números ("Pai da mãe" -> "paidamae"). */
    fun baseName(signName: String): String {
        val normalized = TextNorm.normalize(signName).filter { it in 'a'..'z' || it in '0'..'9' }
        return normalized.ifEmpty { "sinal" }.take(60)
    }

    data class Item(val type: String, val extension: String)

    /** Nomes na MESMA ordem da lista recebida. */
    fun names(signName: String, items: List<Item>): List<String> {
        val base = baseName(signName)
        var photos = 0
        var videos = 0
        return items.map { item ->
            val ext = item.extension.lowercase().trimStart('.').ifEmpty { "bin" }
            if (item.type == IMAGE) {
                photos++
                "${base}ftmed$photos.$ext"
            } else {
                videos++
                "${base}vdmed$videos.$ext"
            }
        }
    }

    fun extensionOf(fileName: String): String = fileName.substringAfterLast('.', "").lowercase()

    /** Ordem recomendada na exportação: primeiro as fotos, depois os vídeos, cada tipo em ordem crescente. */
    fun exportOrder(media: List<SignMediaEntity>): List<SignMediaEntity> {
        val sorted = media.sortedBy { it.position }
        return sorted.filter { it.type == IMAGE } + sorted.filter { it.type != IMAGE }
    }

    /** Nome de exportação de cada mídia (por id), considerando a ordem atual do sinal. */
    fun nameById(signName: String, media: List<SignMediaEntity>): Map<String, String> {
        val ordered = media.sortedBy { it.position }
        val list = names(signName, ordered.map { Item(it.type, extensionOf(it.fileName)) })
        return ordered.mapIndexed { index, m -> m.id to list[index] }.toMap()
    }
}

/** Filtros da lista de sinais. */
data class SignFilter(
    val classCode: Int? = null,
    val type: SignType? = null,
    val withPhotos: Boolean = false,
    val withVideos: Boolean = false,
    val withMeanings: Boolean = false
) {
    val isActive: Boolean
        get() = classCode != null || type != null || withPhotos || withVideos || withMeanings

    fun matches(sign: SignEntity, media: List<SignMediaEntity>, meanings: List<SignMeaningEntity>): Boolean {
        if (type != null && SignType.from(sign.type) != type) return false
        if (withPhotos && media.none { it.type == SignMediaNaming.IMAGE }) return false
        if (withVideos && media.none { it.type != SignMediaNaming.IMAGE }) return false
        if (withMeanings && meanings.isEmpty()) return false
        if (classCode != null && meanings.none { classCode in ClassCodes.of(it) }) return false
        return true
    }
}

/** Busca que também olha significados, definições, exemplos e observações. */
object SignDeepSearch {
    fun score(sign: SignEntity, meanings: List<SignMeaningEntity>, query: String): Int {
        val base = SignSearch.score(sign.name, sign.contextText, query)
        if (base > 0) return base
        val q = TextNorm.normalize(query)
        if (q.isEmpty()) return 0
        val inMeanings = meanings.any { m ->
            TextNorm.normalize(m.title).contains(q) ||
                TextNorm.normalize(m.definition).contains(q) ||
                m.examples.any { TextNorm.normalize(it).contains(q) } ||
                TextNorm.normalize(m.notes).contains(q)
        }
        if (inMeanings) return 15
        return if (TextNorm.normalize(sign.notes).contains(q)) 10 else 0
    }

    fun <T> rank(
        items: List<T>,
        query: String,
        sign: (T) -> SignEntity,
        meanings: (T) -> List<SignMeaningEntity>
    ): List<T> = items.map { it to score(sign(it), meanings(it), query) }
        .filter { it.second > 0 }
        .sortedWith(
            compareByDescending<Pair<T, Int>> { it.second }
                .thenBy { TextNorm.normalize(sign(it.first).name) }
        )
        .map { it.first }
}
