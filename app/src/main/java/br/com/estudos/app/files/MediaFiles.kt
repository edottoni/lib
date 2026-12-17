package br.com.estudos.app.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import br.com.estudos.app.domain.txt.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class StoredMedia(val fileName: String, val originalName: String, val type: String)

object UriNames {
    fun displayName(context: Context, uri: Uri): String? {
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

/**
 * Armazenamento de fotos e vídeos: arquivos no armazenamento PRIVADO do app
 * (filesDir/media/<exerciseId>/), copiados em fluxo (sem carregar na memória) e
 * sem limite de quantidade ou tamanho além do espaço livre do aparelho.
 * O banco (Room/SQLite) guarda só os metadados e o vínculo com a questão.
 */
object MediaFiles {
    private const val ROOT = "media"
    private const val BUFFER = 64 * 1024

    fun dir(context: Context, exerciseId: String): File = File(File(context.filesDir, ROOT), exerciseId)

    fun file(context: Context, exerciseId: String, fileName: String): File =
        File(dir(context, exerciseId), fileName)

    fun deleteFile(context: Context, exerciseId: String, fileName: String) {
        try {
            file(context, exerciseId, fileName).delete()
        } catch (e: Exception) {
            // Ignorado: arquivo órfão não afeta o funcionamento.
        }
    }

    fun deleteExerciseDir(context: Context, exerciseId: String) {
        try {
            dir(context, exerciseId).deleteRecursively()
        } catch (e: Exception) {
            // Ignorado.
        }
    }

    fun extensionFor(original: String, mime: String, type: String): String {
        val fromName = original.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }.take(5)
        if (fromName.isNotEmpty()) return fromName
        val fromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
        if (!fromMime.isNullOrBlank()) return fromMime
        return if (type == MediaType.VIDEO) "mp4" else "jpg"
    }

    /** Copia a foto/vídeo escolhido para o armazenamento do app. Retorna null se não for possível. */
    suspend fun importFromUri(context: Context, uri: Uri, exerciseId: String): StoredMedia? =
        withContext(Dispatchers.IO) {
            var target: File? = null
            try {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri).orEmpty().lowercase()
                val type = when {
                    mime.startsWith("video/") -> MediaType.VIDEO
                    mime.startsWith("image/") -> MediaType.IMAGE
                    else -> return@withContext null
                }
                val original = UriNames.displayName(context, uri) ?: "midia"
                val extension = extensionFor(original, mime, type)
                val directory = dir(context, exerciseId)
                if (!directory.exists() && !directory.mkdirs()) return@withContext null
                val name = UUID.randomUUID().toString() + "." + extension
                val outFile = File(directory, name)
                target = outFile
                val input = resolver.openInputStream(uri) ?: return@withContext null
                input.use { source ->
                    FileOutputStream(outFile).use { sink -> source.copyTo(sink, BUFFER) }
                }
                StoredMedia(name, original, type)
            } catch (e: Exception) {
                target?.delete()
                null
            }
        }
}
