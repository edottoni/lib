package br.com.estudos.app.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Copia imagens escolhidas pelo usuário para o armazenamento PRIVADO do app
 * (filesDir/covers), reduzidas a no máximo 1024 px, para que não dependam de
 * URIs temporárias do seletor. No banco guardamos apenas o nome do arquivo.
 */
object ImageStore {
    private const val MAX_SIDE = 1024
    private const val DIR = "covers"

    fun file(context: Context, name: String): File = File(File(context.filesDir, DIR), name)

    /** Retorna o nome do arquivo salvo, ou null se a imagem não puder ser usada. */
    suspend fun importImage(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val boundsStream = resolver.openInputStream(uri) ?: return@withContext null
            boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            var sample = 1
            while (bounds.outWidth / sample > MAX_SIDE * 2 || bounds.outHeight / sample > MAX_SIDE * 2) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val decodeStream = resolver.openInputStream(uri) ?: return@withContext null
            val decoded = decodeStream.use { BitmapFactory.decodeStream(it, null, options) }
                ?: return@withContext null

            val rotation = readRotation(context, uri)
            val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height))
            var bitmap: Bitmap = decoded
            if (scale < 1f || rotation != 0) {
                val matrix = Matrix()
                matrix.postScale(scale, scale)
                matrix.postRotate(rotation.toFloat())
                bitmap = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            }

            val dir = File(context.filesDir, DIR)
            if (!dir.exists() && !dir.mkdirs()) return@withContext null
            val png = bitmap.hasAlpha()
            val name = UUID.randomUUID().toString() + if (png) ".png" else ".jpg"
            val target = File(dir, name)
            val ok = FileOutputStream(target).use { out ->
                bitmap.compress(
                    if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG,
                    88,
                    out
                )
            }
            if (!ok) {
                target.delete()
                return@withContext null
            }
            name
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    fun deleteFile(context: Context, name: String?) {
        if (name == null) return
        try {
            file(context, name).delete()
        } catch (e: Exception) {
            // Ignorado: arquivo órfão não afeta o funcionamento.
        }
    }

    private fun readRotation(context: Context, uri: Uri): Int {
        return try {
            val stream = context.contentResolver.openInputStream(uri) ?: return 0
            stream.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            }
        } catch (e: Exception) {
            0
        }
    }
}
