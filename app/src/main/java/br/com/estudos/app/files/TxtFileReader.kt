package br.com.estudos.app.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import br.com.estudos.app.domain.txt.TxtDecoder
import br.com.estudos.app.domain.txt.TxtLimits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

class FileTooLargeException : Exception()

data class TxtFile(val displayName: String?, val text: String, val usedFallbackCharset: Boolean)

object TxtFileReader {
    suspend fun read(context: Context, uri: Uri): TxtFile = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Não foi possível abrir o arquivo.")
        val bytes = stream.use { input ->
            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                total += n
                if (total > TxtLimits.MAX_BYTES) throw FileTooLargeException()
                buffer.write(chunk, 0, n)
            }
            buffer.toByteArray()
        }
        val decoded = TxtDecoder.decode(bytes)
        TxtFile(queryName(context, uri), decoded.text, decoded.usedFallback)
    }

    private fun queryName(context: Context, uri: Uri): String? {
        return try {
            val fromProvider = context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (column >= 0) cursor.getString(column) else null
                    } else {
                        null
                    }
                }
            fromProvider ?: uri.lastPathSegment
        } catch (e: Exception) {
            uri.lastPathSegment
        }
    }
}
