package br.com.estudos.app.ui.video

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.estudos.app.data.VideoFetch
import br.com.estudos.app.data.YouTubeService
import br.com.estudos.app.domain.video.VideoTitle
import br.com.estudos.app.domain.video.YouTubeKind
import br.com.estudos.app.domain.video.YouTubeRef
import br.com.estudos.app.domain.video.YouTubeUrl
import br.com.estudos.app.files.ThumbStore
import br.com.estudos.app.ui.components.MenuAction
import br.com.estudos.app.ui.components.rememberFileBitmap
import kotlinx.coroutines.launch

/** Miniatura guardada no aparelho (nada é baixado ao exibir). Sem arquivo, mostra um espaço reservado discreto. */
@Composable
fun ThumbImage(thumbFile: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val file = remember(thumbFile) { if (thumbFile.isNullOrEmpty()) null else ThumbStore.file(context, thumbFile) }
    val state = if (file != null) rememberFileBitmap(file, 640) else null
    val bitmap = state?.bitmap
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            Image(bitmap = bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else if (state?.loading == true) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        } else {
            Text("🎬", fontSize = 34.sp)
        }
    }
}

/**
 * Cartão de vídeo do YouTube: miniatura + título (nunca o link). Tocar abre o YouTube FORA do app.
 */
@Composable
fun VideoCard(
    title: String,
    thumbFile: String?,
    saved: Boolean,
    favorite: Boolean,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    actions: List<MenuAction>,
    modifier: Modifier = Modifier
) {
    var menu by remember { mutableStateOf(false) }
    Card(modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                ThumbImage(thumbFile, Modifier.fillMaxSize())
                Box(
                    Modifier.align(Alignment.Center).size(52.dp).clip(CircleShape).background(Color(0x99000000)),
                    contentAlignment = Alignment.Center
                ) { Text("▶", color = Color.White, fontSize = 22.sp) }
                Text(
                    if (saved) "Salvo no aparelho" else "Sem miniatura salva",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (saved) Color(0xCC2E7D32) else Color(0xCC73748B))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("Abre no YouTube", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onToggleFavorite) {
                    Text(if (favorite) "★" else "☆", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Mais opções do vídeo") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        actions.forEach { a ->
                            DropdownMenuItem(text = { Text(a.label) }, enabled = a.enabled, onClick = { menu = false; a.onClick() })
                        }
                    }
                }
            }
        }
    }
}

data class VideoDraft(val ref: YouTubeRef, val title: String, val manual: Boolean, val thumbFile: String?)

/**
 * Adicionar vídeo: cola o link, o app busca miniatura e título e mostra a prévia ANTES de salvar.
 * O título digitado sempre vale; o do YouTube só é usado quando o campo fica vazio.
 */
@Composable
fun VideoAddDialog(onDismiss: () -> Unit, onSave: (VideoDraft) -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf("") }
    var typedTitle by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var fetch by remember { mutableStateOf<VideoFetch?>(null) }
    var committed by remember { mutableStateOf(false) }

    val ref = remember(link) { YouTubeUrl.parse(link) }
    val invalid = link.isNotBlank() && ref == null

    DisposableEffect(Unit) {
        onDispose { if (!committed) ThumbStore.delete(context, fetch?.thumbFile) }
    }

    fun runFetch() {
        val r = ref ?: return
        ThumbStore.delete(context, fetch?.thumbFile)
        fetch = null
        loading = true
        scope.launch {
            fetch = YouTubeService(context).fetch(r)
            loading = false
        }
    }

    val choice = VideoTitle.resolve(typedTitle, fetch?.fetchedTitle)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adicionar vídeo do YouTube") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = link,
                    onValueChange = {
                        link = it
                        if (fetch != null) {
                            ThumbStore.delete(context, fetch?.thumbFile)
                            fetch = null
                        }
                    },
                    label = { Text("Link do YouTube") },
                    singleLine = true,
                    isError = invalid,
                    supportingText = { if (invalid) Text("Link inválido. Use um link de vídeo ou playlist do YouTube.") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = typedTitle,
                    onValueChange = { typedTitle = it },
                    label = { Text("Título (opcional)") },
                    supportingText = { Text("Se ficar vazio, o título do YouTube é usado.") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = { runFetch() }, enabled = ref != null && !loading, modifier = Modifier.fillMaxWidth()) {
                    Text(if (loading) "Buscando…" else if (fetch == null) "Buscar miniatura e título" else "Buscar de novo")
                }
                if (loading) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                val result = fetch
                if (result != null) {
                    Card(Modifier.fillMaxWidth()) {
                        Column {
                            ThumbImage(result.thumbFile, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                            Column(Modifier.padding(10.dp)) {
                                Text(choice.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (choice.manual) "Título digitado por você" else "Título do YouTube",
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (ref?.kind == YouTubeKind.PLAYLIST) {
                                    Text("Playlist: ao tocar, o YouTube abre a lista inteira.", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    result.problem?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        Text("Você ainda pode salvar o vídeo; depois é possível buscar a miniatura de novo.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = ref != null && !loading,
                onClick = {
                    val r = ref ?: return@TextButton
                    committed = true
                    onSave(VideoDraft(r, choice.title, choice.manual, fetch?.thumbFile))
                }
            ) { Text("Salvar vídeo") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
