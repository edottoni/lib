package br.com.estudos.app.domain.grammar

import br.com.estudos.app.data.GrammarQuestionEntity
import br.com.estudos.app.domain.common.Esc
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

object GrammarModeKey {
    const val BASIC = "BASIC"
    const val SPACE = "SPACE"

    fun label(key: String): String = if (key == SPACE) "Gramática espacial" else "Gramática básica"

    fun description(key: String): String =
        if (key == SPACE) "Uso do espaço de sinalização: posição, direção e relação entre referentes."
        else "Estrutura de frases: ordem dos sinais, tipos de sinais e construção de sentenças."

    fun toTxt(key: String): String = if (key == SPACE) "ESPACO" else "BASICO"

    fun fromTxt(value: String): String? = when (value.trim().uppercase()) {
        "BASICO" -> BASIC
        "ESPACO" -> SPACE
        else -> null
    }
}

enum class Difficulty(val key: String, val label: String, val txt: String) {
    EASY("EASY", "Fácil", "FACIL"),
    MEDIUM("MEDIUM", "Médio", "MEDIO"),
    HARD("HARD", "Difícil", "DIFICIL");

    companion object {
        fun from(key: String): Difficulty = values().firstOrNull { it.key == key } ?: EASY
        fun fromTxt(value: String): Difficulty? = values().firstOrNull { it.txt == value.trim().uppercase() }
    }
}

enum class MaterialType(val key: String, val label: String, val txt: String) {
    TITLE("TITLE", "Título", "TITULO"),
    TEXT("TEXT", "Texto", "TEXTO"),
    LINK("LINK", "Link", "LINK"),
    VIDEO("VIDEO", "Vídeo", "VIDEO");

    companion object {
        fun from(key: String): MaterialType = values().firstOrNull { it.key == key } ?: TEXT
        fun fromTxt(value: String): MaterialType? = values().firstOrNull { it.txt == value.trim().uppercase() }
    }
}

enum class SpaceMode(val key: String, val label: String, val txt: String, val help: String) {
    NONE("NONE", "Sem avaliação espacial", "NENHUM", "A questão só avalia a sequência."),
    ZONES("ZONES", "Zonas-alvo", "ZONAS", "Cada referente deve ficar dentro da sua zona."),
    RELATIVE("RELATIVE", "Posições relativas", "RELATIVO", "Regras como “A à esquerda de B”."),
    FREE("FREE", "Disposição livre", "LIVRE", "Todos os referentes devem ser posicionados; vale a regra descrita.");

    companion object {
        fun from(key: String): SpaceMode = values().firstOrNull { it.key == key } ?: NONE
        fun fromTxt(value: String): SpaceMode? = values().firstOrNull { it.txt == value.trim().uppercase() }
    }
}

enum class RelationKind(val key: String, val label: String) {
    LEFT_OF("LEFT_OF", "à esquerda de"),
    RIGHT_OF("RIGHT_OF", "à direita de"),
    ABOVE("ABOVE", "acima de"),
    BELOW("BELOW", "abaixo de"),
    NEAR("NEAR", "perto de"),
    FAR("FAR", "longe de");

    companion object {
        fun from(key: String): RelationKind? = values().firstOrNull { it.key == key }
    }
}

data class Piece(val id: String, val label: String, val category: String, val distractor: Boolean)

/** Retângulo normalizado (0..1) no espaço de sinalização. */
data class Zone(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun contains(x: Float, y: Float): Boolean = x in left..right && y in top..bottom

    fun encode(): String = "$left;$top;$right;$bottom"

    companion object {
        fun decode(text: String): Zone? {
            val p = text.split(';').map { it.trim().toFloatOrNull() }
            if (p.size != 4 || p.any { it == null }) return null
            return Zone(p[0]!!, p[1]!!, p[2]!!, p[3]!!)
        }
    }
}

data class Referent(val id: String, val label: String, val startX: Float, val startY: Float, val zone: Zone?)

data class Relation(val id: String, val a: String, val kind: String, val b: String)

/** Questão em memória, já com os dados estruturados decodificados. */
data class GQuestion(
    val id: String,
    val position: Int,
    val sentence: String,
    val instruction: String,
    val explanation: String,
    val hints: List<String>,
    val ownerNote: String,
    val pieces: List<Piece>,
    /** Respostas aceitas: cada uma é a lista de IDs de peças na ordem correta. */
    val answers: List<List<String>>,
    val evalSequence: Boolean,
    val spaceMode: String,
    val evalSpace: Boolean,
    val referents: List<Referent>,
    val relations: List<Relation>,
    val spaceRule: String
) {
    fun toEntity(setId: String, createdAt: Long, updatedAt: Long, position: Int = this.position) = GrammarQuestionEntity(
        id = id,
        setId = setId,
        position = position,
        sentence = sentence,
        instruction = instruction,
        explanation = explanation,
        hints = hints,
        ownerNote = ownerNote,
        piecesData = GrammarCodec.encodePieces(pieces),
        answersData = GrammarCodec.encodeAnswers(answers),
        evalSequence = evalSequence,
        spaceMode = spaceMode,
        evalSpace = evalSpace,
        referentsData = GrammarCodec.encodeReferents(referents),
        relationsData = GrammarCodec.encodeRelations(relations),
        spaceRule = spaceRule,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun empty(id: String, position: Int, spaceCapable: Boolean) = GQuestion(
            id = id, position = position, sentence = "", instruction = "", explanation = "", hints = emptyList(),
            ownerNote = "", pieces = emptyList(), answers = emptyList(), evalSequence = true,
            spaceMode = if (spaceCapable) SpaceMode.ZONES.key else SpaceMode.NONE.key,
            evalSpace = spaceCapable, referents = emptyList(), relations = emptyList(), spaceRule = ""
        )

        fun fromEntity(e: GrammarQuestionEntity) = GQuestion(
            id = e.id,
            position = e.position,
            sentence = e.sentence,
            instruction = e.instruction,
            explanation = e.explanation,
            hints = e.hints,
            ownerNote = e.ownerNote,
            pieces = GrammarCodec.decodePieces(e.piecesData),
            answers = GrammarCodec.decodeAnswers(e.answersData),
            evalSequence = e.evalSequence,
            spaceMode = e.spaceMode,
            evalSpace = e.evalSpace,
            referents = GrammarCodec.decodeReferents(e.referentsData),
            relations = GrammarCodec.decodeRelations(e.relationsData),
            spaceRule = e.spaceRule
        )
    }
}

/** Serialização estável das colunas estruturadas (tabelas escapadas; sempre por ID). */
object GrammarCodec {
    fun encodePieces(pieces: List<Piece>): String =
        Esc.encodeTable(pieces.map { listOf(it.id, it.label, it.category, if (it.distractor) "1" else "0") })

    fun decodePieces(data: String): List<Piece> = Esc.decodeTable(data).mapNotNull { r ->
        if (r.size < 4 || r[0].isBlank()) null else Piece(r[0], r[1], r[2], r[3] == "1")
    }

    fun encodeAnswers(answers: List<List<String>>): String = Esc.encodeTable(answers)

    fun decodeAnswers(data: String): List<List<String>> =
        Esc.decodeTable(data).map { row -> row.filter { it.isNotBlank() } }.filter { it.isNotEmpty() }

    fun encodeReferents(list: List<Referent>): String = Esc.encodeTable(
        list.map { listOf(it.id, it.label, it.startX.toString(), it.startY.toString(), it.zone?.encode().orEmpty()) }
    )

    fun decodeReferents(data: String): List<Referent> = Esc.decodeTable(data).mapNotNull { r ->
        if (r.size < 5 || r[0].isBlank()) null
        else Referent(r[0], r[1], r[2].toFloatOrNull() ?: 0.5f, r[3].toFloatOrNull() ?: 0.5f, Zone.decode(r[4]))
    }

    fun encodeRelations(list: List<Relation>): String = Esc.encodeTable(list.map { listOf(it.id, it.a, it.kind, it.b) })

    fun decodeRelations(data: String): List<Relation> = Esc.decodeTable(data).mapNotNull { r ->
        if (r.size < 4 || r[0].isBlank()) null else Relation(r[0], r[1], r[2], r[3])
    }
}

object GrammarValidation {
    /** Lista de problemas que impedem a questão de aparecer na prática. Vazia = completa. */
    fun problems(q: GQuestion, modeKey: String): List<String> {
        val result = mutableListOf<String>()
        if (q.sentence.isBlank()) result.add("Falta a frase em português.")
        val correctPieces = q.pieces.filter { !it.distractor }
        if (q.pieces.any { it.label.isBlank() }) result.add("Há peça sem texto.")
        if (q.pieces.map { it.id }.toSet().size != q.pieces.size) result.add("Há peças com identificador repetido.")
        if (q.evalSequence) {
            if (correctPieces.isEmpty()) result.add("Cadastre ao menos uma peça correta (não distratora).")
            if (q.answers.isEmpty()) {
                result.add("Defina ao menos uma resposta aceita.")
            } else {
                val expected = correctPieces.map { it.id }.toSet()
                q.answers.forEachIndexed { i, answer ->
                    val ids = answer.toSet()
                    when {
                        answer.size != ids.size -> result.add("A resposta aceita ${i + 1} repete uma peça.")
                        ids != expected ->
                            result.add("A resposta aceita ${i + 1} precisa usar exatamente as peças corretas (sem distratores).")
                    }
                }
            }
        }
        if (q.evalSpace) {
            if (modeKey != GrammarModeKey.SPACE) result.add("Avaliação espacial só existe no modo espacial.")
            when (SpaceMode.from(q.spaceMode)) {
                SpaceMode.NONE -> result.add("Escolha como o espaço será avaliado.")
                SpaceMode.ZONES -> {
                    if (q.referents.isEmpty()) result.add("Cadastre ao menos um referente.")
                    if (q.referents.none { it.zone != null }) result.add("Desenhe a zona-alvo de ao menos um referente.")
                }
                SpaceMode.RELATIVE -> {
                    if (q.referents.size < 2) result.add("Cadastre ao menos dois referentes.")
                    if (q.relations.isEmpty()) result.add("Cadastre ao menos uma relação espacial.")
                    val ids = q.referents.map { it.id }.toSet()
                    if (q.relations.any { it.a !in ids || it.b !in ids || it.a == it.b || RelationKind.from(it.kind) == null }) {
                        result.add("Há relação espacial inválida.")
                    }
                }
                SpaceMode.FREE -> if (q.referents.isEmpty()) result.add("Cadastre ao menos um referente.")
            }
        }
        if (!q.evalSequence && !q.evalSpace) result.add("Ative ao menos um critério de avaliação.")
        return result
    }

    fun isComplete(q: GQuestion, modeKey: String): Boolean = problems(q, modeKey).isEmpty()
}

data class Evaluation(val sequenceOk: Boolean?, val spaceOk: Boolean?) {
    val correct: Boolean get() = sequenceOk != false && spaceOk != false
}

object GrammarEvaluator {
    private const val SIDE_MARGIN = 0.05f
    private const val NEAR_MAX = 0.25f
    private const val FAR_MIN = 0.45f

    /** Compara por IDs das peças (nunca pelo texto visível). */
    fun sequence(q: GQuestion, answer: List<String>): Boolean = q.answers.any { it == answer }

    fun positionOf(r: Referent, positions: Map<String, Pair<Float, Float>>): Pair<Float, Float> =
        positions[r.id] ?: (r.startX to r.startY)

    fun space(q: GQuestion, positions: Map<String, Pair<Float, Float>>, moved: Set<String>): Boolean {
        val byId = q.referents.associateBy { it.id }
        return when (SpaceMode.from(q.spaceMode)) {
            SpaceMode.NONE -> true
            SpaceMode.ZONES -> q.referents.filter { it.zone != null }.all { r ->
                val (x, y) = positionOf(r, positions)
                r.zone!!.contains(x, y)
            }
            SpaceMode.RELATIVE -> q.relations.all { rel ->
                val a = byId[rel.a]
                val b = byId[rel.b]
                if (a == null || b == null) false else holds(rel.kind, positionOf(a, positions), positionOf(b, positions))
            }
            SpaceMode.FREE -> q.referents.all { it.id in moved }
        }
    }

    fun holds(kind: String, a: Pair<Float, Float>, b: Pair<Float, Float>): Boolean {
        val dx = a.first - b.first
        val dy = a.second - b.second
        return when (RelationKind.from(kind)) {
            RelationKind.LEFT_OF -> dx < -SIDE_MARGIN
            RelationKind.RIGHT_OF -> dx > SIDE_MARGIN
            RelationKind.ABOVE -> dy < -SIDE_MARGIN
            RelationKind.BELOW -> dy > SIDE_MARGIN
            RelationKind.NEAR -> sqrt(dx * dx + dy * dy) <= NEAR_MAX
            RelationKind.FAR -> sqrt(dx * dx + dy * dy) >= FAR_MIN
            null -> false
        }
    }

    fun evaluate(
        q: GQuestion,
        answer: List<String>,
        positions: Map<String, Pair<Float, Float>>,
        moved: Set<String>
    ): Evaluation = Evaluation(
        sequenceOk = if (q.evalSequence) sequence(q, answer) else null,
        spaceOk = if (q.evalSpace) space(q, positions, moved) else null
    )

    @Suppress("unused")
    fun distance(a: Pair<Float, Float>, b: Pair<Float, Float>): Float = abs(a.first - b.first) + abs(a.second - b.second)
}

data class PoolQuestion(val question: GQuestion, val setName: String, val difficulty: String)

/** Questão pronta para a sessão, com as peças já embaralhadas. */
data class GrammarSessionItem(val pool: PoolQuestion, val pieces: List<Piece>)

object GrammarPlanner {
    private fun shufflePieces(q: GQuestion, random: Random): List<Piece> {
        if (q.pieces.size < 2) return q.pieces
        var result = q.pieces.shuffled(random)
        // Evita entregar as peças já na ordem de uma resposta aceita.
        var tries = 0
        while (tries < 5 && q.answers.any { a -> a == result.filter { !it.distractor }.map { it.id } }) {
            result = q.pieces.shuffled(random)
            tries++
        }
        return result
    }

    fun forSet(pool: List<PoolQuestion>, shuffleQuestions: Boolean, random: Random): List<GrammarSessionItem> {
        val ordered = if (shuffleQuestions) pool.shuffled(random) else pool
        return ordered.map { GrammarSessionItem(it, shufflePieces(it.question, random)) }
    }

    fun forQuestions(pool: List<PoolQuestion>, random: Random): List<GrammarSessionItem> =
        pool.map { GrammarSessionItem(it, shufflePieces(it.question, random)) }

    /** Treino misto: sorteia sem repetir, respeitando o que existe em cada dificuldade. */
    fun mixed(pool: List<PoolQuestion>, easy: Int, medium: Int, hard: Int, random: Random): List<GrammarSessionItem> {
        fun pick(d: Difficulty, n: Int) = pool.filter { it.difficulty == d.key }.shuffled(random).take(n.coerceAtLeast(0))
        val chosen = pick(Difficulty.EASY, easy) + pick(Difficulty.MEDIUM, medium) + pick(Difficulty.HARD, hard)
        return chosen.shuffled(random).map { GrammarSessionItem(it, shufflePieces(it.question, random)) }
    }

    fun available(pool: List<PoolQuestion>, d: Difficulty): Int = pool.count { it.difficulty == d.key }
}

object UrlValidator {
    /** Devolve a URL http/https normalizada ou null se for inválida. */
    fun normalize(input: String): String? {
        val t = input.trim()
        if (t.isEmpty() || t.any { it.isWhitespace() }) return null
        val withScheme = if (t.contains("://")) t else "https://$t"
        val lower = withScheme.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null
        val host = withScheme.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
            .substringAfter('@').substringBefore(':')
        if (host.isEmpty() || !host.contains('.') || host.startsWith('.') || host.endsWith('.')) return null
        return withScheme
    }
}
