package br.com.estudos.app.domain.grammar

import br.com.estudos.app.domain.common.Esc
import br.com.estudos.app.domain.txt.ParseIssue
import br.com.estudos.app.domain.txt.Severity
import br.com.estudos.app.domain.lib.LegacyMaterial
import br.com.estudos.app.domain.video.YouTubeUrl
import java.util.UUID

data class GMaterial(
    val id: String,
    val type: String,
    val title: String,
    val content: String,
    val url: String,
    val videoId: String = "",
    /** Nome do arquivo da miniatura dentro do pacote (vazio se não houver). */
    val thumb: String = "",
    val titleManual: Boolean = false,
    val favorite: Boolean = false
)

data class GSet(
    val id: String,
    val name: String,
    val difficulty: String,
    val shuffle: Boolean,
    val targetCount: Int?,
    val questions: List<GQuestion>
)

data class GModeData(val key: String, val materials: List<GMaterial>, val sets: List<GSet>)

data class GrammarFile(
    val version: Int,
    /** "PASTA" (os dois modos) ou "MODO" (um modo só). */
    val scope: String,
    val folderName: String,
    val modes: List<GModeData>,
    val issues: List<ParseIssue>,
    val fatal: Boolean
) {
    val materialCount: Int get() = modes.sumOf { it.materials.size }
    val setCount: Int get() = modes.sumOf { it.sets.size }
    val questionCount: Int get() = modes.sumOf { m -> m.sets.sumOf { it.questions.size } }
}

/**
 * TXT da Gramática da Libras (versão 1): cabeçalho + blocos [INICIO_x]/[FIM_x].
 * Todo texto livre usa o escape de uma linha (Esc); listas de IDs usam ";".
 */
object GrammarTxt {
    const val TYPE = "GRAMATICA_LIBRAS"
    const val VERSION = 1

    // ------------------------------------------------------------------ escrita

    fun write(modes: List<GModeData>, scopeIsMode: Boolean, folderName: String): String {
        val sb = StringBuilder()
        fun put(key: String, value: String) {
            sb.append('[').append(key).append("] ").append(value).append('\n')
        }
        put("TIPO_ARQUIVO", TYPE)
        put("VERSAO_FORMATO", VERSION.toString())
        put("ESCOPO", if (scopeIsMode) "MODO" else "PASTA")
        put("NOME_PASTA", Esc.text(folderName))
        if (scopeIsMode && modes.isNotEmpty()) put("MODO", GrammarModeKey.toTxt(modes[0].key))
        sb.append('\n')
        for (mode in modes) {
            put("INICIO_MODO", "")
            put("CHAVE", GrammarModeKey.toTxt(mode.key))
            for (m in mode.materials) {
                put("INICIO_MATERIAL", "")
                put("ID", m.id)
                put("TIPO", MaterialType.from(m.type).txt)
                put("TITULO", Esc.text(m.title))
                put("CONTEUDO", Esc.text(m.content))
                put("URL", Esc.text(m.url))
                put("ID_VIDEO", m.videoId)
                put("TITULO_MANUAL", if (m.titleManual) "1" else "0")
                put("MINIATURA", Esc.text(m.thumb))
                put("FAVORITO", if (m.favorite) "1" else "0")
                put("FIM_MATERIAL", "")
            }
            for (s in mode.sets) {
                put("INICIO_EXERCICIO", "")
                put("ID", s.id)
                put("NOME", Esc.text(s.name))
                put("DIFICULDADE", Difficulty.from(s.difficulty).txt)
                put("EMBARALHAR", if (s.shuffle) "1" else "0")
                put("QUANTIDADE_ALVO", s.targetCount?.toString().orEmpty())
                for (q in s.questions) writeQuestion(q, ::put)
                put("FIM_EXERCICIO", "")
            }
            put("FIM_MODO", "")
            sb.append('\n')
        }
        return sb.toString()
    }

    private fun writeQuestion(q: GQuestion, put: (String, String) -> Unit) {
        put("INICIO_QUESTAO", "")
        put("ID", q.id)
        put("FRASE_PORTUGUES", Esc.text(q.sentence))
        put("INSTRUCAO", Esc.text(q.instruction))
        put("EXPLICACAO", Esc.text(q.explanation))
        q.hints.forEach { put("DICA", Esc.text(it)) }
        put("OBSERVACAO_RESPONSAVEL", Esc.text(q.ownerNote))
        for (p in q.pieces) {
            put("INICIO_PECA", "")
            put("ID", p.id)
            put("TEXTO", Esc.text(p.label))
            put("CATEGORIA", Esc.text(p.category))
            put("DISTRATOR", if (p.distractor) "1" else "0")
            put("FIM_PECA", "")
        }
        put("ORDEM_CORRETA", Esc.joinList(q.answers.firstOrNull().orEmpty()))
        q.answers.drop(1).forEach { put("ORDEM_ALTERNATIVA", Esc.joinList(it)) }
        put("AVALIAR_SEQUENCIA", if (q.evalSequence) "1" else "0")
        put("MODO_ESPACIAL", SpaceMode.from(q.spaceMode).txt)
        put("AVALIAR_ESPACO", if (q.evalSpace) "1" else "0")
        put("REGRA_ESPACIAL", Esc.text(q.spaceRule))
        for (r in q.referents) {
            put("INICIO_REFERENTE", "")
            put("ID", r.id)
            put("TEXTO", Esc.text(r.label))
            put("X", r.startX.toString())
            put("Y", r.startY.toString())
            put("ZONA", r.zone?.encode().orEmpty())
            put("FIM_REFERENTE", "")
        }
        for (r in q.relations) {
            put("INICIO_RELACAO", "")
            put("ID", r.id)
            put("A", r.a)
            put("RELACAO", r.kind)
            put("B", r.b)
            put("FIM_RELACAO", "")
        }
        put("FIM_QUESTAO", "")
    }

    // ------------------------------------------------------------------ leitura

    private val MARKER = Regex("^\\[([A-Za-z_]+)\\]")

    private enum class Ctx { TOP, MODE, MATERIAL, SET, QUESTION, PIECE, REFERENT, RELATION }

    private class MatB { var id = ""; var type = ""; var title = ""; var content = ""; var url = ""; var line = 0; var videoId = ""; var thumb = ""; var manual = false; var favorite = false }
    private class PieceB { var id = ""; var text = ""; var category = ""; var distractor = false; var line = 0 }
    private class RefB { var id = ""; var text = ""; var x = "0.5"; var y = "0.5"; var zone = ""; var line = 0 }
    private class RelB { var id = ""; var a = ""; var rel = ""; var b = ""; var line = 0 }
    private class QB {
        var id = ""; var sentence = ""; var instruction = ""; var explanation = ""; var owner = ""; var line = 0
        val hints = mutableListOf<String>()
        val pieces = mutableListOf<Piece>()
        val answers = mutableListOf<List<String>>()
        var evalSeq = true; var spaceMode = "NENHUM"; var evalSpace = false; var rule = ""
        val referents = mutableListOf<Referent>()
        val relations = mutableListOf<Relation>()
    }
    private class SetB { var id = ""; var name = ""; var diff = ""; var shuffle = true; var target: Int? = null; var line = 0; val questions = mutableListOf<GQuestion>() }
    private class ModeB { var key = ""; var line = 0; val materials = mutableListOf<GMaterial>(); val sets = mutableListOf<GSet>() }

    private fun bool(v: String, default: Boolean): Boolean? = when (v.trim().lowercase()) {
        "1", "sim", "true" -> true
        "0", "nao", "não", "false" -> false
        "" -> default
        else -> null
    }

    fun parse(raw: String): GrammarFile {
        val issues = mutableListOf<ParseIssue>()
        fun error(line: Int, msg: String) { issues.add(ParseIssue(line, Severity.ERROR, msg)) }
        fun warn(line: Int, msg: String) { issues.add(ParseIssue(line, Severity.WARNING, msg)) }

        var version = 1
        var scope = ""
        var folderName = ""
        var headerMode = ""
        var typeOk = false
        var fatal = false
        val modes = mutableListOf<GModeData>()

        var ctx = Ctx.TOP
        var mode: ModeB? = null
        var mat: MatB? = null
        var set: SetB? = null
        var q: QB? = null
        var piece: PieceB? = null
        var ref: RefB? = null
        var rel: RelB? = null

        fun structural(line: Int, msg: String) { fatal = true; error(line, msg) }

        fun closeMaterial() {
            val m = mat ?: return
            mat = null
            val type = MaterialType.fromTxt(m.type)
            val id = m.id.ifBlank { UUID.randomUUID().toString().also { warn(m.line, "Material sem ID; gerado um novo.") } }
            when (type) {
                null -> error(m.line, "Material com tipo inválido \"${m.type}\".")
                // Tipos antigos (versões anteriores do Lib): viram texto formatado, sem perder o conteúdo.
                MaterialType.TITLE, MaterialType.LINK -> {
                    if (m.title.isBlank() && m.content.isBlank() && m.url.isBlank()) {
                        error(m.line, "Material \"${type.txt}\" vazio.")
                    } else {
                        warn(m.line, "Material do tipo antigo ${type.txt} convertido para TEXTO.")
                        val code = LegacyMaterial.toCode(type.key, m.title, m.content, m.url)
                        mode?.materials?.add(GMaterial(id, MaterialType.TEXT.key, m.title, code, "", favorite = m.favorite))
                    }
                }
                MaterialType.TEXT -> {
                    if (m.title.isBlank() && m.content.isBlank()) error(m.line, "Material \"TEXTO\" sem título nem conteúdo.")
                    else mode?.materials?.add(GMaterial(id, MaterialType.TEXT.key, m.title, m.content, "", favorite = m.favorite))
                }
                MaterialType.VIDEO -> {
                    val ref = YouTubeUrl.parse(m.url)
                    if (ref == null) {
                        error(m.line, "Material \"VIDEO\" com link do YouTube inválido (\"${m.url}\").")
                    } else {
                        mode?.materials?.add(
                            GMaterial(id, MaterialType.VIDEO.key, m.title, m.content, ref.canonicalUrl, ref.id, m.thumb, m.manual, m.favorite)
                        )
                    }
                }
            }
        }

        fun closeQuestion() {
            val b = q ?: return
            q = null
            val ids = b.pieces.map { it.id }
            if (ids.toSet().size != ids.size) { error(b.line, "Questão com peças de ID repetido."); return }
            val space = SpaceMode.fromTxt(b.spaceMode)
            if (space == null) { error(b.line, "Modo espacial inválido (\"${b.spaceMode}\")."); return }
            val validAnswers = b.answers.filter { a ->
                val unknown = a.filter { it !in ids }
                if (unknown.isNotEmpty()) warn(b.line, "Uma resposta aceita cita peça inexistente (${unknown.first()}); a resposta foi descartada.")
                unknown.isEmpty()
            }
            val rids = b.referents.map { it.id }.toSet()
            val validRelations = b.relations.filter { r ->
                val good = r.a in rids && r.b in rids && RelationKind.from(r.kind) != null
                if (!good) warn(b.line, "Uma relação espacial inválida foi descartada.")
                good
            }
            val id = b.id.ifBlank { UUID.randomUUID().toString().also { warn(b.line, "Questão sem ID; gerado um novo.") } }
            set?.questions?.add(
                GQuestion(
                    id = id, position = set?.questions?.size ?: 0, sentence = b.sentence, instruction = b.instruction,
                    explanation = b.explanation, hints = b.hints.toList(), ownerNote = b.owner, pieces = b.pieces.toList(),
                    answers = validAnswers, evalSequence = b.evalSeq, spaceMode = space.key, evalSpace = b.evalSpace,
                    referents = b.referents.toList(), relations = validRelations, spaceRule = b.rule
                )
            )
        }

        fun closeSet() {
            val s = set ?: return
            set = null
            val diff = Difficulty.fromTxt(s.diff)
            if (diff == null) { error(s.line, "Exercício \"${s.name}\" com dificuldade inválida (\"${s.diff}\")."); return }
            if (s.name.isBlank()) { error(s.line, "Exercício sem nome."); return }
            val id = s.id.ifBlank { UUID.randomUUID().toString().also { warn(s.line, "Exercício sem ID; gerado um novo.") } }
            mode?.sets?.add(GSet(id, s.name, diff.key, s.shuffle, s.target, s.questions.toList()))
        }

        val text = raw.removePrefix("\uFEFF")
        for ((index, rawLine) in text.lines().withIndex()) {
            val lineNo = index + 1
            val line = rawLine.trimStart()
            if (line.isBlank()) continue
            val m = MARKER.find(line)
            if (m == null) { warn(lineNo, "Linha sem marcador ignorada."); continue }
            val key = m.groupValues[1].uppercase()
            val rest = line.substring(m.range.last + 1)
            val value = if (rest.startsWith(" ")) rest.substring(1) else rest

            when (key) {
                "INICIO_MODO" -> {
                    if (ctx != Ctx.TOP) { structural(lineNo, "[INICIO_MODO] dentro de outro bloco."); continue }
                    mode = ModeB().also { it.line = lineNo }; ctx = Ctx.MODE; continue
                }
                "FIM_MODO" -> {
                    if (ctx != Ctx.MODE) { structural(lineNo, "[FIM_MODO] sem [INICIO_MODO] correspondente."); continue }
                    val b = mode
                    if (b != null) {
                        val k = GrammarModeKey.fromTxt(b.key.ifBlank { headerMode })
                        if (k == null) error(b.line, "Modo com chave inválida (\"${b.key}\").")
                        else modes.add(GModeData(k, b.materials.toList(), b.sets.toList()))
                    }
                    mode = null; ctx = Ctx.TOP; continue
                }
                "INICIO_MATERIAL" -> {
                    if (ctx != Ctx.MODE) { structural(lineNo, "[INICIO_MATERIAL] fora de um modo."); continue }
                    mat = MatB().also { it.line = lineNo }; ctx = Ctx.MATERIAL; continue
                }
                "FIM_MATERIAL" -> {
                    if (ctx != Ctx.MATERIAL) { structural(lineNo, "[FIM_MATERIAL] sem [INICIO_MATERIAL]."); continue }
                    closeMaterial(); ctx = Ctx.MODE; continue
                }
                "INICIO_EXERCICIO" -> {
                    if (ctx != Ctx.MODE) { structural(lineNo, "[INICIO_EXERCICIO] fora de um modo."); continue }
                    set = SetB().also { it.line = lineNo }; ctx = Ctx.SET; continue
                }
                "FIM_EXERCICIO" -> {
                    if (ctx != Ctx.SET) { structural(lineNo, "[FIM_EXERCICIO] sem [INICIO_EXERCICIO]."); continue }
                    closeSet(); ctx = Ctx.MODE; continue
                }
                "INICIO_QUESTAO" -> {
                    if (ctx != Ctx.SET) { structural(lineNo, "[INICIO_QUESTAO] fora de um exercício."); continue }
                    q = QB().also { it.line = lineNo }; ctx = Ctx.QUESTION; continue
                }
                "FIM_QUESTAO" -> {
                    if (ctx != Ctx.QUESTION) { structural(lineNo, "[FIM_QUESTAO] sem [INICIO_QUESTAO]."); continue }
                    closeQuestion(); ctx = Ctx.SET; continue
                }
                "INICIO_PECA" -> {
                    if (ctx != Ctx.QUESTION) { structural(lineNo, "[INICIO_PECA] fora de uma questão."); continue }
                    piece = PieceB().also { it.line = lineNo }; ctx = Ctx.PIECE; continue
                }
                "FIM_PECA" -> {
                    if (ctx != Ctx.PIECE) { structural(lineNo, "[FIM_PECA] sem [INICIO_PECA]."); continue }
                    val p = piece
                    if (p != null) {
                        val id = p.id.ifBlank { UUID.randomUUID().toString().also { warn(p.line, "Peça sem ID; gerado um novo.") } }
                        q?.pieces?.add(Piece(id, p.text, p.category, p.distractor))
                    }
                    piece = null; ctx = Ctx.QUESTION; continue
                }
                "INICIO_REFERENTE" -> {
                    if (ctx != Ctx.QUESTION) { structural(lineNo, "[INICIO_REFERENTE] fora de uma questão."); continue }
                    ref = RefB().also { it.line = lineNo }; ctx = Ctx.REFERENT; continue
                }
                "FIM_REFERENTE" -> {
                    if (ctx != Ctx.REFERENT) { structural(lineNo, "[FIM_REFERENTE] sem [INICIO_REFERENTE]."); continue }
                    val r = ref
                    if (r != null) {
                        val id = r.id.ifBlank { UUID.randomUUID().toString().also { warn(r.line, "Referente sem ID; gerado um novo.") } }
                        val x = r.x.trim().toFloatOrNull()
                        val y = r.y.trim().toFloatOrNull()
                        if (x == null || y == null) warn(r.line, "Posição inválida do referente \"${r.text}\"; usado o centro.")
                        val zone = if (r.zone.isBlank()) null else Zone.decode(r.zone).also {
                            if (it == null) warn(r.line, "Zona inválida do referente \"${r.text}\"; ignorada.")
                        }
                        q?.referents?.add(Referent(id, r.text, (x ?: 0.5f).coerceIn(0f, 1f), (y ?: 0.5f).coerceIn(0f, 1f), zone))
                    }
                    ref = null; ctx = Ctx.QUESTION; continue
                }
                "INICIO_RELACAO" -> {
                    if (ctx != Ctx.QUESTION) { structural(lineNo, "[INICIO_RELACAO] fora de uma questão."); continue }
                    rel = RelB().also { it.line = lineNo }; ctx = Ctx.RELATION; continue
                }
                "FIM_RELACAO" -> {
                    if (ctx != Ctx.RELATION) { structural(lineNo, "[FIM_RELACAO] sem [INICIO_RELACAO]."); continue }
                    val r = rel
                    if (r != null) {
                        val id = r.id.ifBlank { UUID.randomUUID().toString() }
                        q?.relations?.add(Relation(id, r.a.trim(), r.rel.trim().uppercase(), r.b.trim()))
                    }
                    rel = null; ctx = Ctx.QUESTION; continue
                }
            }

            when (ctx) {
                Ctx.TOP -> when (key) {
                    "TIPO_ARQUIVO" -> {
                        typeOk = value.trim().uppercase() == TYPE
                        if (!typeOk) structural(lineNo, "Este arquivo não é de gramática da Libras (tipo \"${value.trim()}\").")
                    }
                    "VERSAO_FORMATO" -> {
                        val v = value.trim().toIntOrNull()
                        if (v == null || v < 1) warn(lineNo, "Versão do formato inválida; lida como versão 1.")
                        else {
                            version = v
                            if (v > VERSION) structural(lineNo, "Formato versão $v é mais novo que o suportado (versão $VERSION). Atualize o app.")
                        }
                    }
                    "ESCOPO" -> {
                        scope = value.trim().uppercase()
                        if (scope != "PASTA" && scope != "MODO") { structural(lineNo, "Escopo inválido (\"${value.trim()}\"). Use PASTA ou MODO."); scope = "" }
                    }
                    "NOME_PASTA" -> folderName = Esc.untext(value)
                    "MODO" -> headerMode = value.trim()
                    else -> warn(lineNo, "Cabeçalho desconhecido [$key] ignorado.")
                }
                Ctx.MODE -> if (key == "CHAVE") mode?.key = value.trim() else warn(lineNo, "Campo [$key] ignorado dentro do modo.")
                Ctx.MATERIAL -> {
                    val b = mat
                    when (key) {
                        "ID" -> b?.id = value.trim()
                        "TIPO" -> b?.type = value.trim()
                        "TITULO" -> b?.title = Esc.untext(value)
                        "CONTEUDO" -> b?.content = Esc.untext(value)
                        "URL" -> b?.url = Esc.untext(value).trim()
                        "ID_VIDEO" -> b?.videoId = value.trim()
                        "TITULO_MANUAL" -> b?.manual = value.trim() == "1"
                        "MINIATURA" -> b?.thumb = Esc.untext(value).trim()
                        "FAVORITO" -> b?.favorite = value.trim() == "1"
                        else -> warn(lineNo, "Campo [$key] ignorado em material.")
                    }
                }
                Ctx.SET -> {
                    val b = set
                    when (key) {
                        "ID" -> b?.id = value.trim()
                        "NOME" -> b?.name = Esc.untext(value).trim()
                        "DIFICULDADE" -> b?.diff = value.trim()
                        "EMBARALHAR" -> {
                            val v = bool(value, true)
                            if (v == null) warn(lineNo, "Valor de [EMBARALHAR] inválido; usado 1.")
                            b?.shuffle = v ?: true
                        }
                        "QUANTIDADE_ALVO" -> {
                            val t = value.trim()
                            val n = t.toIntOrNull()
                            if (t.isNotEmpty() && (n == null || n < 0)) warn(lineNo, "Quantidade-alvo inválida; ignorada.")
                            b?.target = if (n != null && n >= 0) n else null
                        }
                        else -> warn(lineNo, "Campo [$key] ignorado em exercício.")
                    }
                }
                Ctx.QUESTION -> {
                    val b = q
                    when (key) {
                        "ID" -> b?.id = value.trim()
                        "FRASE_PORTUGUES" -> b?.sentence = Esc.untext(value)
                        "INSTRUCAO" -> b?.instruction = Esc.untext(value)
                        "EXPLICACAO" -> b?.explanation = Esc.untext(value)
                        "DICA" -> if (value.isNotBlank()) b?.hints?.add(Esc.untext(value))
                        "OBSERVACAO_RESPONSAVEL" -> b?.owner = Esc.untext(value)
                        "ORDEM_CORRETA", "ORDEM_ALTERNATIVA" -> {
                            val ids = Esc.splitList(value).map { it.trim() }.filter { it.isNotEmpty() }
                            if (ids.isNotEmpty()) b?.answers?.add(ids)
                        }
                        "AVALIAR_SEQUENCIA" -> {
                            val v = bool(value, true)
                            if (v == null) warn(lineNo, "Valor de [AVALIAR_SEQUENCIA] inválido; usado 1.")
                            b?.evalSeq = v ?: true
                        }
                        "MODO_ESPACIAL" -> b?.spaceMode = value.trim().ifEmpty { "NENHUM" }
                        "AVALIAR_ESPACO" -> {
                            val v = bool(value, false)
                            if (v == null) warn(lineNo, "Valor de [AVALIAR_ESPACO] inválido; usado 0.")
                            b?.evalSpace = v ?: false
                        }
                        "REGRA_ESPACIAL" -> b?.rule = Esc.untext(value)
                        else -> warn(lineNo, "Campo [$key] ignorado em questão.")
                    }
                }
                Ctx.PIECE -> {
                    val b = piece
                    when (key) {
                        "ID" -> b?.id = value.trim()
                        "TEXTO" -> b?.text = Esc.untext(value)
                        "CATEGORIA" -> b?.category = Esc.untext(value)
                        "DISTRATOR" -> b?.distractor = bool(value, false) ?: false
                        else -> warn(lineNo, "Campo [$key] ignorado em peça.")
                    }
                }
                Ctx.REFERENT -> {
                    val b = ref
                    when (key) {
                        "ID" -> b?.id = value.trim()
                        "TEXTO" -> b?.text = Esc.untext(value)
                        "X" -> b?.x = value
                        "Y" -> b?.y = value
                        "ZONA" -> b?.zone = value.trim()
                        else -> warn(lineNo, "Campo [$key] ignorado em referente.")
                    }
                }
                Ctx.RELATION -> {
                    val b = rel
                    when (key) {
                        "ID" -> b?.id = value.trim()
                        "A" -> b?.a = value
                        "RELACAO" -> b?.rel = value
                        "B" -> b?.b = value
                        else -> warn(lineNo, "Campo [$key] ignorado em relação.")
                    }
                }
            }
        }

        if (ctx != Ctx.TOP) structural(0, "Arquivo terminou com um bloco aberto (falta o marcador [FIM_...]).")
        if (!typeOk && !fatal) structural(0, "Arquivo sem [TIPO_ARQUIVO] $TYPE: não é um TXT de gramática da Libras.")
        if (scope.isEmpty() && !fatal) structural(0, "Arquivo sem [ESCOPO] (PASTA ou MODO).")
        if (!fatal && modes.isEmpty()) structural(0, "Nenhum modo válido encontrado no arquivo.")
        return GrammarFile(version, scope, folderName, modes.toList(), issues.sortedBy { it.line }, fatal)
    }
}
