@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.estudos.app.ui.grammar

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.estudos.app.data.GrammarMaterialEntity
import br.com.estudos.app.domain.grammar.GrammarModeKey
import br.com.estudos.app.ui.components.ConfirmDialog
import br.com.estudos.app.ui.components.MenuAction
import br.com.estudos.app.ui.rich.RichTextCard
import br.com.estudos.app.ui.video.VideoAddDialog
import br.com.estudos.app.ui.video.VideoCard
import kotlinx.coroutines.launch

/** Material de estudo da Gramática: só TEXTO (formatado, recolhido por padrão) e VÍDEO (cartão que abre o YouTube). */
@Composable
fun GrammarMaterialScreen(
    vm: GrammarMaterialViewModel,
    modeKey: String,
    onBack: () -> Unit,
    onEditText: (String?) -> Unit
) {
    val materials by vm.materials.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    var addMenu by remember { mutableStateOf(false) }
    var addingVideo by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<GrammarMaterialEntity?>(null) }
    var deleting by remember { mutableStateOf<GrammarMaterialEntity?>(null) }
    var thumbTarget by remember { mutableStateOf<GrammarMaterialEntity?>(null) }

    val thumbPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val target = thumbTarget
        if (uri != null && target != null) vm.replaceThumb(target, uri)
        thumbTarget = null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Material — ${GrammarModeKey.label(modeKey)}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar") }
                },
                actions = {
                    Box {
                        TextButton(onClick = { addMenu = true }) { Text("+ Adicionar") }
                        DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                            DropdownMenuItem(text = { Text("Novo texto") }, onClick = { addMenu = false; onEditText(null) })
                            DropdownMenuItem(text = { Text("Vídeo do YouTube") }, onClick = { addMenu = false; addingVideo = true })
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val list = materials
        if (list == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "O material de estudo ainda está vazio.\nToque em “+ Adicionar” para criar um texto formatado ou guardar um vídeo do YouTube.",
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(list, key = { _, m -> m.id }) { index, m ->
                    val move = listOf(
                        MenuAction("Subir", enabled = index > 0) { vm.move(m.id, -1) },
                        MenuAction("Descer", enabled = index < list.size - 1) { vm.move(m.id, 1) },
                        MenuAction("Excluir") { deleting = m }
                    )
                    if (m.type == "VIDEO") {
                        VideoCard(
                            title = m.title.ifBlank { "Vídeo do YouTube" },
                            thumbFile = m.thumbFile.ifEmpty { null },
                            saved = m.thumbFile.isNotEmpty(),
                            favorite = m.favorite,
                            onOpen = {
                                if (!openExternal(context, m.url)) {
                                    scope.launch { snackbar.showSnackbar("Nenhum aplicativo conseguiu abrir este vídeo.") }
                                }
                            },
                            onToggleFavorite = { vm.toggleFavorite(m) },
                            actions = listOf(
                                MenuAction("Editar título") { renaming = m },
                                MenuAction("Trocar miniatura (galeria)") {
                                    thumbTarget = m
                                    thumbPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                MenuAction("Buscar miniatura de novo", enabled = m.thumbFile.isEmpty()) { vm.refetchThumb(m) }
                            ) + move
                        )
                    } else {
                        RichTextCard(
                            title = m.title,
                            code = m.content,
                            favorite = m.favorite,
                            onToggleFavorite = { vm.toggleFavorite(m) },
                            actions = listOf(MenuAction("Editar texto") { onEditText(m.id) }) + move
                        )
                    }
                }
            }
        }
    }

    if (addingVideo) {
        VideoAddDialog(onDismiss = { addingVideo = false }, onSave = { draft -> addingVideo = false; vm.addVideo(draft) })
    }
    val toRename = renaming
    if (toRename != null) {
        var text by remember(toRename.id) { mutableStateOf(toRename.title) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Título do vídeo") },
            text = {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, singleLine = true,
                    label = { Text("Título") }, modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("Se apagar o título, o do YouTube volta na próxima busca da miniatura.") }
                )
            },
            confirmButton = { TextButton(onClick = { vm.renameVideo(toRename, text); renaming = null }) { Text("Salvar") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancelar") } }
        )
    }
    val toDelete = deleting
    if (toDelete != null) {
        ConfirmDialog(
            title = if (toDelete.type == "VIDEO") "Excluir vídeo?" else "Excluir texto?",
            text = "“${toDelete.title.ifBlank { "sem título" }}” será removido permanentemente" +
                (if (toDelete.type == "VIDEO") ", junto com a miniatura guardada no aparelho." else ".") + " Essa ação não pode ser desfeita.",
            confirmLabel = "Excluir",
            onConfirm = { vm.delete(toDelete.id); deleting = null },
            onDismiss = { deleting = null }
        )
    }
}
