package br.com.estudos.app.ui.components

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.estudos.app.data.CoverChange
import br.com.estudos.app.files.ImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ------------------------------------------------------------------ capas

class CoverState(val loading: Boolean, val bitmap: ImageBitmap?)

@Composable
fun rememberCover(cover: String?, sample: Int = 1): CoverState {
    val context = LocalContext.current.applicationContext
    val state = produceState(initialValue = CoverState(cover != null, null), cover, sample) {
        value = if (cover == null) {
            CoverState(false, null)
        } else {
            CoverState(false, loadBitmap(context, cover, sample))
        }
    }
    return state.value
}

private suspend fun loadBitmap(context: android.content.Context, name: String, sample: Int): ImageBitmap? =
    withContext(Dispatchers.IO) {
        try {
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(ImageStore.file(context, name).absolutePath, options)?.asImageBitmap()
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

/** Banner de capa. Não desenha nada se não houver imagem utilizável. */
@Composable
fun CoverBanner(cover: String?, height: Int = 160) {
    if (cover == null) return
    val state = rememberCover(cover)
    val bitmap = state.bitmap
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "Capa",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(height.dp)
                .clip(RoundedCornerShape(12.dp))
        )
    } else if (state.loading) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(height.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
    }
}

@Composable
private fun Leading(cover: String?, fallbackIcon: Int?) {
    val state = rememberCover(cover, sample = 4)
    val bitmap = state.bitmap
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(8.dp))
        )
    } else if (state.loading) {
        Box(
            Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
    } else if (fallbackIcon != null) {
        Icon(
            painter = painterResource(fallbackIcon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(8.dp)
                .size(32.dp)
        )
    }
}

// ------------------------------------------------------------------ cartões

data class MenuAction(val label: String, val enabled: Boolean = true, val onClick: () -> Unit)

@Composable
fun EntryCard(
    title: String,
    subtitle: String?,
    cover: String?,
    fallbackIcon: Int?,
    onClick: () -> Unit,
    actions: List<MenuAction>
) {
    var menu by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Leading(cover, fallbackIcon)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Mais opções de $title")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    actions.forEach { action ->
                        DropdownMenuItem(
                            text = { Text(action.label) },
                            enabled = action.enabled,
                            onClick = {
                                menu = false
                                action.onClick()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp)
    )
}

// ------------------------------------------------------------------ diálogos

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

/**
 * Diálogo de nome + capa opcional (usado para cursos, pastas e exercícios).
 * A imagem escolhida é copiada para o armazenamento privado na hora; se o usuário
 * cancelar, o arquivo copiado é apagado.
 */
@Composable
fun NameCoverDialog(
    title: String,
    nameLabel: String,
    initialName: String,
    initialCover: String?,
    onDismiss: () -> Unit,
    onConfirm: (String, CoverChange) -> Unit
) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(initialName) }
    var newCover by remember { mutableStateOf<String?>(null) }
    var removeCover by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var committed by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            if (!committed) ImageStore.deleteFile(context, newCover)
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val file = ImageStore.importImage(context, uri)
                busy = false
                if (file == null) {
                    error = "Não foi possível usar essa imagem. Tente outra."
                } else {
                    ImageStore.deleteFile(context, newCover)
                    newCover = file
                    removeCover = false
                    error = null
                }
            }
        }
    }

    val shown: String? = if (removeCover) null else (newCover ?: initialCover)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(nameLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )
                CoverBanner(cover = shown, height = 120)
                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        when {
                            busy -> "Carregando imagem…"
                            shown != null -> "Trocar imagem"
                            else -> "Escolher imagem (opcional)"
                        }
                    )
                }
                if (shown != null) {
                    TextButton(
                        onClick = {
                            ImageStore.deleteFile(context, newCover)
                            newCover = null
                            removeCover = initialCover != null
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Remover imagem") }
                }
                val message = error
                if (message != null) {
                    Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && !busy,
                onClick = {
                    val cover = newCover
                    val change: CoverChange = when {
                        cover != null -> CoverChange.Replace(cover)
                        removeCover -> CoverChange.Remove
                        else -> CoverChange.Keep
                    }
                    committed = true
                    onConfirm(name.trim(), change)
                }
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
