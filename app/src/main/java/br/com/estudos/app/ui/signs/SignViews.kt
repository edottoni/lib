package br.com.estudos.app.ui.signs

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import br.com.estudos.app.data.SignMediaEntity
import br.com.estudos.app.domain.txt.MediaType
import br.com.estudos.app.files.MediaFiles
import br.com.estudos.app.ui.components.CoverState
import br.com.estudos.app.ui.components.rememberFileBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun rememberSignFile(media: SignMediaEntity): File {
    val context = LocalContext.current.applicationContext
    return remember(media.id) { MediaFiles.file(context, media.signId, media.fileName) }
}

/** Primeiro quadro de um vídeo, para miniaturas. */
@Composable
fun rememberVideoFrame(file: File): CoverState {
    val state = produceState(initialValue = CoverState(true, null), file.absolutePath) {
        value = CoverState(false, withContext(Dispatchers.IO) { loadVideoFrame(file) })
    }
    return state.value
}

private fun loadVideoFrame(file: File): androidx.compose.ui.graphics.ImageBitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.absolutePath)
        val frame: Bitmap? = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        if (frame == null) {
            null
        } else {
            val side = maxOf(frame.width, frame.height)
            if (side > 512) {
                val ratio = 512f / side
                Bitmap.createScaledBitmap(
                    frame,
                    (frame.width * ratio).toInt().coerceAtLeast(1),
                    (frame.height * ratio).toInt().coerceAtLeast(1),
                    true
                ).asImageBitmap()
            } else {
                frame.asImageBitmap()
            }
        }
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    } finally {
        try {
            retriever.release()
        } catch (e: Exception) {
            // Ignorado.
        }
    }
}

/** Miniatura quadrada compacta (foto, ou primeiro quadro do vídeo com ▶). */
@Composable
fun SignThumb(media: SignMediaEntity?, size: Dp) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (media != null) {
            val file = rememberSignFile(media)
            val isVideo = media.type == MediaType.VIDEO
            val state = if (isVideo) rememberVideoFrame(file) else rememberFileBitmap(file, 256)
            val bitmap = state.bitmap
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (isVideo) {
                Text("▶", color = Color.White, fontSize = 16.sp)
            }
        }
    }
}

/** Vídeo que toca em repetição, sem som por padrão. Toque opcional para pausar/continuar. */
@Composable
fun LoopingVideo(file: File, modifier: Modifier = Modifier, muted: Boolean = true, tapToPause: Boolean = false) {
    key(file.absolutePath) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                val frame = FrameLayout(ctx)
                val video = VideoView(ctx)
                video.layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER
                )
                video.setVideoPath(file.absolutePath)
                video.setOnPreparedListener { player ->
                    player.isLooping = true
                    if (muted) player.setVolume(0f, 0f)
                    video.start()
                }
                if (tapToPause) {
                    video.setOnClickListener { if (video.isPlaying) video.pause() else video.start() }
                }
                frame.addView(video)
                frame
            },
            onRelease = { frame -> (frame.getChildAt(0) as? VideoView)?.stopPlayback() }
        )
    }
}

/** Conteúdo de uma mídia preenchendo o espaço (foto ajustada ou vídeo em repetição). */
@Composable
fun SignMediaContent(media: SignMediaEntity, modifier: Modifier = Modifier, tapToPause: Boolean = false) {
    val file = rememberSignFile(media)
    if (media.type == MediaType.VIDEO) {
        LoopingVideo(file, modifier, muted = true, tapToPause = tapToPause)
    } else {
        val state = rememberFileBitmap(file, 1200)
        val bitmap = state.bitmap
        Box(modifier, contentAlignment = Alignment.Center) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Foto do sinal",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (!state.loading) {
                Text("Não foi possível exibir esta imagem.", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Mídia quadrada com setinhas ‹ › quando o sinal tem mais de uma foto/vídeo. */
@Composable
fun SignMediaPager(items: List<SignMediaEntity>, modifier: Modifier = Modifier, maxWidth: Dp = 340.dp) {
    if (items.isEmpty()) return
    var index by remember(items.map { it.id }) { mutableStateOf(0) }
    val safe = index.coerceIn(0, items.lastIndex)
    Box(
        modifier
            .widthIn(max = maxWidth)
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        key(items[safe].id) {
            SignMediaContent(items[safe], Modifier.fillMaxSize(), tapToPause = true)
        }
        if (items.size > 1) {
            PagerArrow("‹", Modifier.align(Alignment.CenterStart)) {
                index = if (safe == 0) items.lastIndex else safe - 1
            }
            PagerArrow("›", Modifier.align(Alignment.CenterEnd)) {
                index = if (safe == items.lastIndex) 0 else safe + 1
            }
            Text(
                "${safe + 1}/${items.size}",
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x99000000))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun PagerArrow(symbol: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .padding(6.dp)
            .size(40.dp)
            .clip(CircleShape)
            .background(Color(0x99000000))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(symbol, color = Color.White, fontSize = 26.sp)
    }
}

/** Barra de nível/progresso simples (0..1). */
@Composable
fun LevelBar(level: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(level.coerceIn(0f, 1f))
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}
