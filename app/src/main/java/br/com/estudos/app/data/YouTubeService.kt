package br.com.estudos.app.data

import android.content.Context
import br.com.estudos.app.domain.video.OEmbed
import br.com.estudos.app.domain.video.YouTubeRef
import br.com.estudos.app.domain.video.YouTubeUrl
import br.com.estudos.app.files.ThumbStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/** O que a busca de um vídeo trouxe. [problem] explica, em português, o que faltou (miniatura ou título). */
data class VideoFetch(
    val ref: YouTubeRef,
    val fetchedTitle: String?,
    val thumbFile: String?,
    val offline: Boolean,
    val unavailable: Boolean,
    val problem: String?
)

/**
 * Busca título e miniatura de um vídeo do YouTube SEM chave de API (endpoint público oEmbed e miniaturas
 * i.ytimg.com). Nada é reproduzido no app; o vídeo só abre no YouTube. Sem internet, devolve [VideoFetch.offline]
 * e o chamador oferece digitar o título e tentar de novo depois.
 */
class YouTubeService(private val context: Context) {

    suspend fun fetch(ref: YouTubeRef): VideoFetch = withContext(Dispatchers.IO) {
        var title: String? = null
        var thumbUrl: String? = null
        var offline = false
        var unavailable = false
        try {
            val response = get(YouTubeUrl.oEmbedUrl(ref), 256 * 1024)
            if (response.code == 200) {
                val info = OEmbed.parse(response.body.toString(Charsets.UTF_8))
                title = info?.title
                thumbUrl = info?.thumbnailUrl
            } else if (response.code in listOf(400, 401, 403, 404)) {
                unavailable = true
            }
        } catch (e: IOException) {
            offline = isNetworkError(e)
        }

        var thumbFile: String? = null
        if (!offline) {
            val candidates = listOfNotNull(thumbUrl) + ref.thumbnailUrls
            for (url in candidates.distinct()) {
                try {
                    val response = get(url, 2 * 1024 * 1024)
                    if (response.code == 200) {
                        thumbFile = ThumbStore.saveBytes(context, response.body)
                        if (thumbFile != null) break
                    }
                } catch (e: IOException) {
                    if (isNetworkError(e)) {
                        offline = true
                        break
                    }
                }
            }
        }
        val problem = when {
            offline -> "Sem internet: não foi possível buscar a miniatura e o título. Você pode digitar o título e buscar depois."
            unavailable -> "O YouTube informou que este vídeo não está disponível (privado, removido ou restrito)."
            thumbFile == null && title == null -> "Não foi possível obter a miniatura nem o título deste vídeo."
            thumbFile == null -> "Não foi possível obter a miniatura."
            title == null -> "Não foi possível obter o título."
            else -> null
        }
        VideoFetch(ref, title, thumbFile, offline, unavailable, problem)
    }

    private class Response(val code: Int, val body: ByteArray)

    private fun isNetworkError(e: IOException): Boolean =
        e is UnknownHostException || e is ConnectException || e is SocketTimeoutException ||
            e.message?.contains("Unable to resolve", true) == true

    private fun get(address: String, maxBytes: Int): Response {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "Lib/0.6 (Android)")
            val code = connection.responseCode
            if (code != 200) return Response(code, ByteArray(0))
            val out = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) throw IOException("Resposta grande demais.")
                    out.write(buffer, 0, n)
                }
            }
            return Response(code, out.toByteArray())
        } finally {
            connection.disconnect()
        }
    }
}
