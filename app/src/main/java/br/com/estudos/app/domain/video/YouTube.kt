package br.com.estudos.app.domain.video

enum class YouTubeKind { VIDEO, PLAYLIST }

/** Referência extraída de um link do YouTube, sem os parâmetros extras (tempo, lista, rastreio). */
data class YouTubeRef(val kind: YouTubeKind, val id: String, val playlistId: String?) {
    /** Endereço canônico usado para abrir no YouTube. */
    val canonicalUrl: String
        get() = if (kind == YouTubeKind.VIDEO) "https://www.youtube.com/watch?v=$id" else "https://www.youtube.com/playlist?list=$id"

    val thumbnailUrls: List<String>
        get() = if (kind == YouTubeKind.VIDEO) {
            listOf(
                "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                "https://i.ytimg.com/vi/$id/mqdefault.jpg",
                "https://i.ytimg.com/vi/$id/default.jpg"
            )
        } else {
            emptyList()
        }
}

object YouTubeUrl {
    private val VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")
    private val PLAYLIST_ID = Regex("^[A-Za-z0-9_-]{10,64}$")
    private val HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtube-nocookie.com", "www.youtube-nocookie.com")

    /** Aceita watch, youtu.be, shorts, embed, live e playlist; com ou sem https://. Devolve null se não for do YouTube. */
    fun parse(input: String): YouTubeRef? {
        var text = input.trim()
        if (text.isEmpty() || text.any { it.isWhitespace() }) return null
        val schemeEnd = text.indexOf("://")
        if (schemeEnd >= 0) {
            val scheme = text.substring(0, schemeEnd).lowercase()
            if (scheme != "http" && scheme != "https") return null
            text = text.substring(schemeEnd + 3)
        }
        val fragmentless = text.substringBefore('#')
        val pathAndQuery = fragmentless.substringAfter('/', "")
        val hostPart = fragmentless.substringBefore('/').substringBefore('?').lowercase().substringAfter('@').substringBefore(':')
        val hasPath = fragmentless.contains('/')
        val path = if (hasPath) pathAndQuery.substringBefore('?') else ""
        val query = if (fragmentless.contains('?')) fragmentless.substringAfter('?') else ""
        val params = parseQuery(query)

        if (hostPart == "youtu.be") {
            val id = path.substringBefore('/')
            if (!VIDEO_ID.matches(id)) return null
            return YouTubeRef(YouTubeKind.VIDEO, id, params["list"]?.takeIf { PLAYLIST_ID.matches(it) })
        }
        if (hostPart !in HOSTS) return null

        val segments = path.split('/').filter { it.isNotEmpty() }
        val list = params["list"]?.takeIf { PLAYLIST_ID.matches(it) }
        when {
            segments.firstOrNull() == "watch" -> {
                val v = params["v"]
                if (v != null && VIDEO_ID.matches(v)) return YouTubeRef(YouTubeKind.VIDEO, v, list)
                if (list != null) return YouTubeRef(YouTubeKind.PLAYLIST, list, null)
                return null
            }
            segments.firstOrNull() == "playlist" -> return if (list != null) YouTubeRef(YouTubeKind.PLAYLIST, list, null) else null
            segments.size >= 2 && segments[0] in setOf("shorts", "embed", "live", "v") -> {
                val id = segments[1]
                return if (VIDEO_ID.matches(id)) YouTubeRef(YouTubeKind.VIDEO, id, list) else null
            }
        }
        return null
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isEmpty()) return emptyMap()
        val map = mutableMapOf<String, String>()
        for (pair in query.split('&')) {
            val key = pair.substringBefore('=')
            val value = pair.substringAfter('=', "")
            if (key.isNotEmpty() && key !in map) map[key] = value
        }
        return map
    }

    fun oEmbedUrl(ref: YouTubeRef): String =
        "https://www.youtube.com/oembed?format=json&url=" + java.net.URLEncoder.encode(ref.canonicalUrl, "UTF-8")
}

data class OEmbedInfo(val title: String, val thumbnailUrl: String?)

/** Leitura mínima da resposta JSON do oEmbed (só título e miniatura), sem depender de org.json. */
object OEmbed {
    private val TITLE = Regex("\"title\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
    private val THUMB = Regex("\"thumbnail_url\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")

    fun parse(json: String): OEmbedInfo? {
        val title = TITLE.find(json)?.groupValues?.get(1)?.let { unescape(it) }?.trim()
        if (title.isNullOrEmpty()) return null
        val thumb = THUMB.find(json)?.groupValues?.get(1)?.let { unescape(it) }?.trim()?.ifEmpty { null }
        return OEmbedInfo(title, thumb)
    }

    private fun unescape(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) {
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    'u' -> {
                        val code = if (i + 6 <= s.length) s.substring(i + 2, i + 6).toIntOrNull(16) else null
                        if (code != null) { sb.append(code.toChar()); i += 6 } else { sb.append(n); i += 2 }
                    }
                    else -> { sb.append(n); i += 2 }
                }
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}

object VideoTitle {
    data class Choice(val title: String, val manual: Boolean)

    /** O título digitado SEMPRE vale; o do YouTube só entra quando o campo está vazio. */
    fun resolve(typed: String, fetched: String?, fallback: String = "Vídeo do YouTube"): Choice {
        val manual = typed.trim()
        if (manual.isNotEmpty()) return Choice(manual, true)
        val auto = fetched?.trim().orEmpty()
        return if (auto.isNotEmpty()) Choice(auto, false) else Choice(fallback, false)
    }
}
