package br.com.estudos.app.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Miniaturas dos vídeos do YouTube, guardadas no aparelho (filesDir/thumbs) para funcionarem offline e
 * irem na exportação. A gravação é atômica: escreve num arquivo temporário e só então renomeia.
 */
object ThumbStore {
    private const val DIR = "thumbs"
    private const val MAX_SIDE = 640

    fun dir(context: Context): File = File(context.filesDir, DIR)

    fun file(context: Context, name: String): File = File(dir(context), name)

    /** Valida os bytes como imagem, reduz e grava em JPEG. Devolve o nome do arquivo ou null se não for imagem. */
    fun saveBytes(context: Context, bytes: ByteArray): String? {
        val bitmap = decodeScaled(bytes) ?: return null
        return writeBitmap(context, bitmap)
    }

    /** Miniatura escolhida pelo usuário na galeria (substituir a do vídeo). */
    suspend fun saveFromUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
            saveBytes(context, bytes)
        } catch (e: Exception) {
            null
        }
    }

    private fun decodeScaled(bytes: ByteArray): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > MAX_SIDE * 2 || bounds.outHeight / sample > MAX_SIDE * 2) sample *= 2
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return null
            val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height))
            if (scale < 1f) {
                Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt().coerceAtLeast(1), (decoded.height * scale).toInt().coerceAtLeast(1), true)
            } else {
                decoded
            }
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    private fun writeBitmap(context: Context, bitmap: Bitmap): String? {
        val dir = dir(context)
        if (!dir.exists() && !dir.mkdirs()) return null
        val name = UUID.randomUUID().toString() + ".jpg"
        val temp = File(dir, "$name.tmp")
        val target = File(dir, name)
        return try {
            val out = ByteArrayOutputStream()
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)) return null
            FileOutputStream(temp).use { it.write(out.toByteArray()) }
            if (temp.renameTo(target)) name else {
                temp.delete()
                null
            }
        } catch (e: Exception) {
            temp.delete()
            null
        }
    }

    fun delete(context: Context, name: String?) {
        if (name.isNullOrEmpty()) return
        try {
            file(context, name).delete()
        } catch (e: Exception) {
            // Ignorado: arquivo órfão não afeta o funcionamento.
        }
    }
}
