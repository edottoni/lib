package br.com.estudos.app.domain.signs

import br.com.estudos.app.data.SignEntity
import kotlin.random.Random

/** Quatro combinações de sinais; [correctIndex] aponta a certa. Cada combinação é uma lista de IDs de sinais, em ordem. */
data class CompositeResult(val options: List<List<String>>, val correctIndex: Int)

object SignSimilarity {
    /** Quanto o sinal [b] se parece com o sinal [a] (classes, contexto, tipo e nome). */
    fun score(a: SignEntity, b: SignEntity, classesById: Map<String, Set<Int>>): Int {
        var score = 0
        val ca = classesById[a.id].orEmpty()
        val cb = classesById[b.id].orEmpty()
        score += 3 * ca.intersect(cb).size
        if (a.contextText.isNotBlank() && TextNorm.normalize(a.contextText) == TextNorm.normalize(b.contextText)) score += 2
        if (a.type == b.type) score += 1
        val na = TextNorm.normalize(a.name)
        val nb = TextNorm.normalize(b.name)
        if (na.length >= 3 && nb.length >= 3 && na.take(3) == nb.take(3)) score += 2
        if (editDistance(na, nb) <= 2) score += 2
        return score
    }

    fun editDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val current = IntArray(b.length + 1)
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
            }
            previous = current
        }
        return previous[b.length]
    }
}

object CompositeOptions {
    private const val OPTIONS = 4
    private const val MAX_PERMUTATION_TRIES = 30

    /**
     * Monta as combinações da prática de um sinal composto: uma correta e três erradas, todas diferentes.
     * As erradas variam a ORDEM dos componentes e/ou trocam um componente por um sinal PARECIDO.
     * Devolve null quando não há como montar alternativas suficientes (a prática avisa e segue).
     */
    fun build(
        target: SignEntity,
        correct: List<String>,
        universe: List<SignEntity>,
        classesById: Map<String, Set<Int>>,
        random: Random
    ): CompositeResult? {
        if (correct.isEmpty() || correct.distinct().size != correct.size) return null
        val byId = universe.associateBy { it.id }
        if (correct.any { it !in byId }) return null
        val correctKey = correct.joinToString("|")
        val wrong = linkedMapOf<String, List<String>>()
        fun offer(candidate: List<String>) {
            val key = candidate.joinToString("|")
            if (key != correctKey && candidate.distinct().size == candidate.size) wrong.putIfAbsent(key, candidate)
        }

        // 1) mesmas peças, outra ordem
        val orders = mutableListOf<List<String>>()
        if (correct.size >= 2) {
            if (correct.size <= 4) {
                permutations(correct).forEach { orders.add(it) }
            } else {
                repeat(MAX_PERMUTATION_TRIES) { orders.add(correct.shuffled(random)) }
            }
        }
        val orderChoices = orders.filter { it.joinToString("|") != correctKey }.shuffled(random)
        orderChoices.take(2).forEach { offer(it) }

        // 2) um componente trocado por um sinal parecido
        val used = correct.toSet() + target.id
        val candidates = universe.filter { it.id !in used }
        val substitutions = mutableListOf<List<String>>()
        correct.forEachIndexed { index, componentId ->
            val original = byId.getValue(componentId)
            // Desempate aleatório sorteado UMA vez por candidato (um comparador aleatório quebraria o sort).
            val ranked = candidates
                .map { Triple(it, SignSimilarity.score(original, it, classesById), random.nextInt()) }
                .sortedWith(compareByDescending<Triple<SignEntity, Int, Int>> { it.second }.thenBy { it.third })
            val best = ranked.filter { it.second > 0 }.ifEmpty { ranked }.take(3)
            best.forEach { (candidate, _, _) ->
                substitutions.add(correct.toMutableList().also { it[index] = candidate.id })
            }
        }
        substitutions.shuffled(random).forEach { offer(it) }

        // 3) troca + outra ordem, se ainda faltar
        if (wrong.size < OPTIONS - 1) {
            substitutions.take(6).forEach { sub ->
                if (sub.size >= 2) offer(sub.shuffled(random))
            }
        }
        if (wrong.size < OPTIONS - 1) orderChoices.drop(2).forEach { offer(it) }
        if (wrong.size < OPTIONS - 1) return null

        // Mistura: prefere pelo menos uma de ordem trocada e uma de sinal trocado quando existirem.
        val keys = wrong.keys.toList()
        val orderKeys = keys.filter { k -> wrong.getValue(k).toSet() == correct.toSet() }
        val subKeys = keys.filter { it !in orderKeys }
        val chosen = mutableListOf<String>()
        orderKeys.shuffled(random).firstOrNull()?.let { chosen.add(it) }
        subKeys.shuffled(random).firstOrNull()?.let { chosen.add(it) }
        for (k in keys.shuffled(random)) {
            if (chosen.size >= OPTIONS - 1) break
            if (k !in chosen) chosen.add(k)
        }
        val options = (chosen.take(OPTIONS - 1).map { wrong.getValue(it) } + listOf(correct)).shuffled(random)
        return CompositeResult(options, options.indexOfFirst { it.joinToString("|") == correctKey })
    }

    fun permutations(items: List<String>): List<List<String>> {
        if (items.size <= 1) return listOf(items)
        val out = mutableListOf<List<String>>()
        items.forEachIndexed { i, head ->
            val rest = items.filterIndexed { j, _ -> j != i }
            permutations(rest).forEach { out.add(listOf(head) + it) }
        }
        return out
    }
}
