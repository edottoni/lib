package br.com.estudos.app.ui.components

import android.graphics.BitmapFactory
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import br.com.estudos.app.data.MediaEntity
import br.com.estudos.app.domain.txt.MediaType
import br.com.estudos.app.files.MediaFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun mediaFile(media: MediaEntity): File {
    val context = LocalContext.current.applicationContext
    return remember(media.id) { MediaFiles.file(context, media.exerciseId, media.fileName) }
}

internal fun decodeSampled(file: File, maxSide: Int): ImageBitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            null
        } else {
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxSide || bounds.outHeight / (sample * 2) >= maxSide) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, options)?.asImageBitmap()
        }
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }
}

@Composable
internal fun rememberFileBitmap(file: File, maxSide: Int): CoverState {
    val state = produceState(initialValue = CoverState(true, null), file.absolutePath, maxSide) {
        value = CoverState(false, withContext(Dispatchers.IO) { decodeSampled(file, maxSide) })
    }
    return state.value
}

/** Foto em tamanho de leitura (largura total, proporção preservada). */
@Composable
fun MediaImage(file: File, modifier: Modifier = Modifier, maxSidePx: Int = 1600) {
    val state = rememberFileBitmap(file, maxSidePx)
    val bitmap = state.bitmap
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "Foto da questão",
            contentScale = ContentScale.Fit,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(max = 340.dp)
                .clip(RoundedCornerShape(12.dp))
        )
    } else if (state.loading) {
        Box(
            modifier
                .fillMaxWidth()
                .height(160.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
    } else {
        Text(
            "Não foi possível exibir esta imagem.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
    }
}

/** Miniatura quadrada para listas de gerenciamento. */
@Composable
fun MediaThumb(media: MediaEntity, size: Int = 56) {
    val file = mediaFile(media)
    if (media.type == MediaType.VIDEO) {
        Box(
            Modifier
                .size(size.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text("▶", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    } else {
        val state = rememberFileBitmap(file, 256)
        val bitmap = state.bitmap
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
        } else {
            Box(
                Modifier
                    .size(size.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (!state.loading) Text("?", textAlign = TextAlign.Center)
            }
        }
    }
}

/** Player de vídeo local com controles do sistema (toque no vídeo para ver play/pausa/barra). */
@Composable
fun MediaVideo(file: File, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(240.dp)
            .clip(RoundedCornerShape(12.dp)),
        factory = { ctx ->
            VideoView(ctx).apply {
                val controller = MediaController(ctx)
                controller.setAnchorView(this)
                setMediaController(controller)
                setVideoPath(file.absolutePath)
                setOnPreparedListener { seekTo(1) } // mostra o primeiro quadro em vez de tela preta
            }
        }
    )
}

/** Todas as mídias de uma questão, uma abaixo da outra. */
@Composable
fun MediaGallery(media: List<MediaEntity>) {
    if (media.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        media.forEach { item ->
            val file = mediaFile(item)
            if (item.type == MediaType.VIDEO) MediaVideo(file) else MediaImage(file)
        }
    }
}
