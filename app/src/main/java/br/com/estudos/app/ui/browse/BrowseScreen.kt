@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.estudos.app.ui.browse

import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.layout.width
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import br.com.estudos.app.data.TheoryBlockEntity
import br.com.estudos.app.ui.grammar.openExternal
import br.com.estudos.app.ui.rich.RichTextCard
import br.com.estudos.app.ui.video.VideoCard
import br.com.estudos.app.ui.video.VideoAddDialog
import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.estudos.app.R
import br.com.estudos.app.data.ExerciseWithCount
import br.com.estudos.app.data.FolderEntity
import br.com.estudos.app.data.plural
import br.com.estudos.app.domain.txt.Severity
import br.com.estudos.app.ui.components.ConfirmDialog
import br.com.estudos.app.ui.components.EntryCard
import br.com.estudos.app.ui.components.MenuAction
import br.com.estudos.app.ui.components.NameCoverDialog
import br.com.estudos.app.ui.components.SectionHeader
import br.com.estudos.app.domain.signs.FolderKind
import androidx.compose.material3.OutlinedButton

@Composable
fun BrowseScreen(
    vm: BrowseViewModel,
    isCourseRoot: Boolean,
    showBack: Boolean,
    onBack: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenExercise: (String) -> Unit,
    onEditText: (String?) -> Unit
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val pendingDelete by vm.pendingDelete.collectAsStateWithLifecycle()
    val moveDialog by vm.moveDialog.collectAsStateWithLifecycle()
    val preview by vm.importPreview.collectAsStateWithLifecycle()
    val importing by vm.importing.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    var addMenu by remember { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var showNewExercise by remember { mutableStateOf(false) }
    var addingVideo by remember { mutableStateOf(false) }
    var editFolder by remember { mutableStateOf<FolderEntity?>(null) }
    var editExercise by remember { mutableStateOf<ExerciseWithCount?>(null) }
    var renamingVideo by remember { mutableStateOf<TheoryBlockEntity?>(null) }
    var thumbTarget by remember { mutableStateOf<TheoryBlockEntity?>(null) }

    val txtPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.onTxtPicked(uri)
    }
    val thumbPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val target = thumbTarget
        if (uri != null && target != null) vm.replaceThumb(target, uri)
        thumbTarget = null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.title.ifBlank { if (isCourseRoot) "Teoria" else "Pasta" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    if (showBack) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            Box {
                ExtendedFloatingActionButton(onClick = { addMenu = true }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Adicionar")
                }
                DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (isCourseRoot) "Nova pasta" else "Nova subpasta") },
                        onClick = { addMenu = false; showNewFolder = true }
                    )
                    DropdownMenuItem(text = { Text("Novo texto") }, onClick = { addMenu = false; onEditText(null) })
                    DropdownMenuItem(text = { Text("Vídeo do YouTube") }, onClick = { addMenu = false; addingVideo = true })
                    DropdownMenuItem(text = { Text("Novo exercício") }, onClick = { addMenu = false; showNewExercise = true })
                    DropdownMenuItem(
                        text = { Text("Importar exercício (arquivo TXT)") },
                        enabled = !importing,
                        onClick = { addMenu = false; txtPicker.launch(arrayOf("*/*")) }
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (state.loading) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else if (state.folders.isEmpty() && state.exercises.isEmpty() && state.blocks.isEmpty()) {
                Text(
                    text = if (isCourseRoot) {
                        "A Teoria ainda está vazia.\nToque em “Adicionar” para criar pastas, textos formatados, vídeos do YouTube e exercícios."
                    } else {
                        "Esta pasta está vazia.\nToque em “Adicionar” para criar subpastas, textos, vídeos e exercícios."
                    },
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (state.folders.isNotEmpty()) {
                        item(key = "header-folders") { SectionHeader("Pastas") }
                        itemsIndexed(state.folders, key = { _, f -> f.id }) { index, folder ->
                            EntryCard(
                                title = folder.name,
                                subtitle = null,
                                cover = folder.cover,
                                fallbackIcon = R.drawable.ic_folder,
                                onClick = { onOpenFolder(folder.id) },
                                actions = listOf(
                                    MenuAction("Editar nome e capa") { editFolder = folder },
                                    MenuAction("Mover para…") { vm.requestMoveFolder(folder) },
                                    MenuAction("Subir na lista", enabled = index > 0) { vm.moveFolderPosition(folder.id, -1) },
                                    MenuAction("Descer na lista", enabled = index < state.folders.size - 1) {
                                        vm.moveFolderPosition(folder.id, 1)
                                    },
                                    MenuAction("Excluir pasta") { vm.requestDeleteFolder(folder) }
                                )
                            )
                        }
                    }
                    if (state.blocks.isNotEmpty()) {
                        item(key = "header-blocks") { SectionHeader("Textos e vídeos") }
                        itemsIndexed(state.blocks, key = { _, b -> b.id }) { index, block ->
                            val order = listOf(
                                MenuAction("Subir", enabled = index > 0) { vm.moveBlock(block, -1) },
                                MenuAction("Descer", enabled = index < state.blocks.size - 1) { vm.moveBlock(block, 1) },
                                MenuAction("Excluir") { vm.requestDeleteBlock(block) }
                            )
                            if (block.type == "VIDEO") {
                                VideoCard(
                                    title = block.title.ifBlank { "Vídeo do YouTube" },
                                    thumbFile = block.thumbFile.ifEmpty { null },
                                    saved = block.thumbFile.isNotEmpty(),
                                    favorite = block.favorite,
                                    onOpen = {
                                        if (!openExternal(context, block.url)) {
                                            scope.launch { snackbar.showSnackbar("Nenhum aplicativo conseguiu abrir este vídeo.") }
                                        }
                                    },
                                    onToggleFavorite = { vm.toggleFavorite(block) },
                                    actions = listOf(
                                        MenuAction("Editar título") { renamingVideo = block },
                                        MenuAction("Trocar miniatura (galeria)") {
                                            thumbTarget = block
                                            thumbPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                        MenuAction("Buscar miniatura de novo", enabled = block.thumbFile.isEmpty()) { vm.refetchThumb(block) }
                                    ) + order
                                )
                            } else {
                                RichTextCard(
                                    title = block.title,
                                    code = block.content,
                                    favorite = block.favorite,
                                    onToggleFavorite = { vm.toggleFavorite(block) },
                                    actions = listOf(MenuAction("Editar texto") { onEditText(block.id) }) + order
                                )
                            }
                        }
                    }
                    if (state.exercises.isNotEmpty()) {
                        item(key = "header-exercises") { SectionHeader("Exercícios") }
                        itemsIndexed(state.exercises, key = { _, e -> e.exercise.id }) { index, item ->
                            EntryCard(
                                title = item.exercise.name,
                                subtitle = plural(item.questionCount, "questão", "questões"),
                                cover = item.exercise.cover,
                                fallbackIcon = R.drawable.ic_exercise,
                                onClick = { onOpenExercise(item.exercise.id) },
                                actions = listOf(
                                    MenuAction("Editar nome e capa") { editExercise = item },
                                    MenuAction("Mover para…") { vm.requestMoveExercise(item) },
                                    MenuAction("Subir na lista", enabled = index > 0) { vm.moveExercisePosition(item.exercise.id, -1) },
                                    MenuAction("Descer na lista", enabled = index < state.exercises.size - 1) {
                                        vm.moveExercisePosition(item.exercise.id, 1)
                                    },
                                    MenuAction("Excluir exercício") { vm.requestDeleteExercise(item) }
                                )
                            )
                        }
                    }
                }
            }
            if (importing) {
                LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            }
        }
    }

    if (showNewFolder) {
        NameCoverDialog(
            title = if (isCourseRoot) "Nova pasta" else "Nova subpasta",
            nameLabel = "Nome da pasta",
            initialName = "",
            initialCover = null,
            onDismiss = { showNewFolder = false },
            onConfirm = { name, change ->
                showNewFolder = false
                vm.createFolder(name, change)
            }
        )
    }

    if (showNewExercise) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewExercise = false },
            title = { Text("Novo exercício") },
            text = {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Nome do exercício") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    showNewExercise = false
                    vm.createExercise(name) { id -> onOpenExercise(id) }
                }) { Text("Criar") }
            },
            dismissButton = { TextButton(onClick = { showNewExercise = false }) { Text("Cancelar") } }
        )
    }

    if (addingVideo) {
        VideoAddDialog(
            onDismiss = { addingVideo = false },
            onSave = { draft ->
                addingVideo = false
                vm.addVideo(draft.ref, draft.title, draft.manual, draft.thumbFile)
            }
        )
    }

    val videoToRename = renamingVideo
    if (videoToRename != null) {
        var text by remember(videoToRename.id) { mutableStateOf(videoToRename.title) }
        AlertDialog(
            onDismissRequest = { renamingVideo = null },
            title = { Text("Título do vídeo") },
            text = {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, singleLine = true,
                    label = { Text("Título") }, modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(enabled = text.isNotBlank(), onClick = { vm.renameVideo(videoToRename, text); renamingVideo = null }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { renamingVideo = null }) { Text("Cancelar") } }
        )
    }

    val folderToEdit = editFolder
    if (folderToEdit != null) {
        NameCoverDialog(
            title = "Editar pasta",
            nameLabel = "Nome da pasta",
            initialName = folderToEdit.name,
            initialCover = folderToEdit.cover,
            onDismiss = { editFolder = null },
            onConfirm = { name, change ->
                editFolder = null
                vm.updateFolder(folderToEdit.id, name, change)
            }
        )
    }

    val exerciseToEdit = editExercise
    if (exerciseToEdit != null) {
        NameCoverDialog(
            title = "Editar exercício",
            nameLabel = "Nome do exercício",
            initialName = exerciseToEdit.exercise.name,
            initialCover = exerciseToEdit.exercise.cover,
            onDismiss = { editExercise = null },
            onConfirm = { name, change ->
                editExercise = null
                vm.updateExercise(exerciseToEdit.exercise.id, name, change)
            }
        )
    }

    val pending = pendingDelete
    if (pending != null) {
        ConfirmDialog(
            title = pending.title,
            text = pending.message,
            confirmLabel = "Excluir",
            onConfirm = { vm.confirmDelete() },
            onDismiss = { vm.cancelDelete() }
        )
    }

    val move = moveDialog
    if (move != null) {
        MoveDialog(state = move, onSelect = { vm.confirmMove(it) }, onDismiss = { vm.cancelMove() })
    }

    val currentPreview = preview
    if (currentPreview != null) {
        ImportPreviewDialog(
            preview = currentPreview,
            onConfirm = { vm.confirmImport() },
            onCancel = { vm.cancelImport() }
        )
    }
}

@Composable
private fun MoveDialog(state: MoveDialogState, onSelect: (String?) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mover “${state.itemName}” para…") },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                item {
                    MoveRow(
                        label = "Raiz do curso",
                        depth = 0,
                        isCurrent = state.currentParentId == null,
                        onClick = { onSelect(null) }
                    )
                }
                items(state.targets, key = { it.id }) { target ->
                    MoveRow(
                        label = target.name,
                        depth = target.depth + 1,
                        isCurrent = state.currentParentId == target.id,
                        onClick = { onSelect(target.id) }
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun MoveRow(label: String, depth: Int, isCurrent: Boolean, onClick: () -> Unit) {
    Column {
        Text(
            text = if (isCurrent) "$label (local atual)" else label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (isCurrent) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !isCurrent, onClick = onClick)
                .padding(start = (16 * depth).dp, top = 14.dp, bottom = 14.dp, end = 8.dp)
        )
        HorizontalDivider()
    }
}

@Composable
private fun ImportPreviewDialog(preview: ImportPreview, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val result = preview.result
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Pré-visualização da importação") },
        text = {
            LazyColumn(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Exercício: ${preview.exerciseName}", style = MaterialTheme.typography.titleSmall)
                        Text(
                            plural(result.questions.size, "questão válida", "questões válidas") +
                                if (result.invalidQuestions > 0) {
                                    " · ${plural(result.invalidQuestions, "com erro (não será importada)", "com erro (não serão importadas)")}"
                                } else {
                                    ""
                                }
                        )
                        if (result.questions.isEmpty()) {
                            Text(
                                "Nenhuma questão válida. Corrija o arquivo (veja “Ajuda e formato do TXT”) e tente de novo.",
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
                if (result.issues.isNotEmpty()) {
                    item { Text("Problemas encontrados:", style = MaterialTheme.typography.titleSmall) }
                    items(result.issues) { issue ->
                        val kind = if (issue.severity == Severity.ERROR) "Erro" else "Aviso"
                        val where = if (issue.line > 0) "Linha ${issue.line}: " else ""
                        Text(
                            text = "$kind — $where${issue.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (issue.severity == Severity.ERROR) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
                if (result.questions.isNotEmpty()) {
                    item { Text("Questões que serão importadas:", style = MaterialTheme.typography.titleSmall) }
                    itemsIndexed(result.questions) { index, q ->
                        Column {
                            Text("${index + 1}. ${q.text}", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Correta: ${q.correct}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${plural(q.wrongAnswers.size, "incorreta", "incorretas")} · ${plural(q.hints.size, "dica", "dicas")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = result.questions.isNotEmpty()) {
                Text(if (result.invalidQuestions > 0) "Importar as válidas" else "Importar")
            }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancelar") } }
    )
}
