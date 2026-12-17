@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.estudos.app.ui.exercise

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.estudos.app.data.MediaEntity
import br.com.estudos.app.data.QuestionEntity
import br.com.estudos.app.data.plural
import br.com.estudos.app.ui.rich.RichTextView
import br.com.estudos.app.domain.txt.MediaType
import br.com.estudos.app.ui.components.ConfirmDialog
import br.com.estudos.app.ui.components.CoverBanner
import br.com.estudos.app.ui.components.MediaThumb
import br.com.estudos.app.ui.components.NameCoverDialog

@Composable
fun ExerciseScreen(
    vm: ExerciseViewModel,
    onBack: () -> Unit,
    onStart: (String) -> Unit,
    onEditSupport: () -> Unit = {}
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val adding by vm.addingMedia.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var removingMedia by remember { mutableStateOf<MediaEntity?>(null) }
    var questionDialogOpen by remember { mutableStateOf(false) }
    var editingQuestion by remember { mutableStateOf<QuestionEntity?>(null) }
    var deletingQuestion by remember { mutableStateOf<QuestionEntity?>(null) }
    val exercise = state.exercise

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        vm.onMediaPicked(uris)
    }

    val mediaByQuestion = remember(state.media) { state.media.groupBy { it.questionId } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(exercise?.name ?: "Exercício", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    if (exercise != null) {
                        Box {
                            IconButton(onClick = { menu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Mais opções")
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Material de apoio") },
                                    onClick = {
                                        menu = false
                                        onEditSupport()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Editar nome e capa") },
                                    onClick = {
                                        menu = false
                                        editing = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Excluir exercício") },
                                    onClick = {
                                        menu = false
                                        confirmDelete = true
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (exercise == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Exercício não encontrado.", style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            Box(Modifier.fillMaxSize().padding(padding)) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "header") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CoverBanner(cover = exercise.cover)
                            Text(
                                text = plural(state.questions.size, "questão", "questões") +
                                    " · " + plural(state.media.size, "mídia", "mídias") +
                                    " · importado de “${exercise.sourceFileName}”",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { onStart(exercise.id) },
                                enabled = state.questions.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Iniciar exercício") }
                            SwitchRow(
                                label = "Embaralhar a ordem das questões",
                                checked = exercise.shuffleQuestions,
                                onChange = { vm.setShuffle(it, exercise.shuffleOptions) }
                            )
                            SwitchRow(
                                label = "Embaralhar as alternativas",
                                checked = exercise.shuffleOptions,
                                onChange = { vm.setShuffle(exercise.shuffleQuestions, it) }
                            )
                            if (exercise.supportText.isNotBlank()) {
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            "Material de apoio",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        RichTextView(exercise.supportText)
                                    }
                                }
                            }
                            Text(
                                "Questões e mídias",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            OutlinedButton(
                                onClick = { editingQuestion = null; questionDialogOpen = true },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Adicionar questão") }
                            if (state.questions.isEmpty()) {
                                Text(
                                    "Nenhuma questão ainda. Adicione uma questão aqui ou importe um TXT.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    itemsIndexed(state.questions, key = { _, q -> q.id }) { index, q ->
                        val items = mediaByQuestion[q.id].orEmpty()
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${index + 1}. ${q.text}", style = MaterialTheme.typography.titleSmall)
                                Text("Correta: ${q.correct}", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${plural(q.wrongAnswers.size, "alternativa incorreta", "alternativas incorretas")} · " +
                                        plural(q.hints.size, "dica", "dicas") +
                                        (if (q.mediaCode != null) " · código de mídia E${q.mediaCode}" else ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                items.forEachIndexed { mi, m ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        MediaThumb(m)
                                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                            Text(
                                                if (m.type == MediaType.VIDEO) "Vídeo" else "Foto",
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            Text(
                                                m.originalName,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        TextButton(onClick = { vm.moveMedia(m.id, -1) }, enabled = mi > 0) { Text("↑") }
                                        TextButton(onClick = { vm.moveMedia(m.id, 1) }, enabled = mi < items.size - 1) { Text("↓") }
                                        TextButton(onClick = { removingMedia = m }) { Text("Remover") }
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        vm.chooseTarget(q.id)
                                        mediaPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                        )
                                    },
                                    enabled = !adding
                                ) { Text("Adicionar foto/vídeo") }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = { vm.moveQuestion(q.id, -1) }, enabled = index > 0) { Text("↑") }
                                    TextButton(
                                        onClick = { vm.moveQuestion(q.id, 1) },
                                        enabled = index < state.questions.size - 1
                                    ) { Text("↓") }
                                    TextButton(onClick = { editingQuestion = q; questionDialogOpen = true }) { Text("Editar") }
                                    TextButton(onClick = { deletingQuestion = q }) { Text("Excluir") }
                                }
                            }
                        }
                    }
                }
                if (adding) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
                }
            }
        }
    }

    if (editing && exercise != null) {
        NameCoverDialog(
            title = "Editar exercício",
            nameLabel = "Nome do exercício",
            initialName = exercise.name,
            initialCover = exercise.cover,
            onDismiss = { editing = false },
            onConfirm = { name, change ->
                editing = false
                vm.update(name, change)
            }
        )
    }

    if (confirmDelete && exercise != null) {
        ConfirmDialog(
            title = "Excluir exercício?",
            text = "“${exercise.name}”, ${plural(state.questions.size, "questão", "questões")} e " +
                "${plural(state.media.size, "mídia", "mídias")} serão removidos permanentemente. " +
                "Essa ação não pode ser desfeita.",
            confirmLabel = "Excluir",
            onConfirm = {
                confirmDelete = false
                vm.delete(onBack)
            },
            onDismiss = { confirmDelete = false }
        )
    }

    if (questionDialogOpen) {
        QuestionEditDialog(
            initial = editingQuestion,
            onDismiss = { questionDialogOpen = false; editingQuestion = null },
            onSave = { text, correct, wrong, hints ->
                vm.saveQuestion(editingQuestion?.id, text, correct, wrong, hints)
                questionDialogOpen = false
                editingQuestion = null
            }
        )
    }

    val toDelete = deletingQuestion
    if (toDelete != null) {
        val mediaCount = mediaByQuestion[toDelete.id].orEmpty().size
        ConfirmDialog(
            title = "Excluir questão?",
            text = "A questão “${toDelete.text}” será removida" +
                (if (mediaCount > 0) " junto com ${plural(mediaCount, "mídia", "mídias")}" else "") +
                ". Essa ação não pode ser desfeita.",
            confirmLabel = "Excluir",
            onConfirm = {
                deletingQuestion = null
                vm.deleteQuestion(toDelete.id)
            },
            onDismiss = { deletingQuestion = null }
        )
    }

    val toRemove = removingMedia
    if (toRemove != null) {
        ConfirmDialog(
            title = "Remover mídia?",
            text = "O arquivo “${toRemove.originalName}” será removido desta questão.",
            confirmLabel = "Remover",
            onConfirm = {
                removingMedia = null
                vm.removeMedia(toRemove.id)
            },
            onDismiss = { removingMedia = null }
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}


/** Cria ou edita uma questão. Alternativas incorretas e dicas: uma por linha. */
@Composable
private fun QuestionEditDialog(
    initial: QuestionEntity?,
    onDismiss: () -> Unit,
    onSave: (text: String, correct: String, wrong: List<String>, hints: List<String>) -> Unit
) {
    var text by remember { mutableStateOf(initial?.text.orEmpty()) }
    var correct by remember { mutableStateOf(initial?.correct.orEmpty()) }
    var wrong by remember { mutableStateOf(initial?.wrongAnswers.orEmpty().joinToString("\n")) }
    var hints by remember { mutableStateOf(initial?.hints.orEmpty().joinToString("\n")) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nova questão" else "Editar questão") },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, label = { Text("Pergunta") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = correct, onValueChange = { correct = it }, label = { Text("Alternativa correta") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = wrong, onValueChange = { wrong = it },
                    label = { Text("Alternativas incorretas (uma por linha)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = hints, onValueChange = { hints = it },
                    label = { Text("Dicas, da primeira à última (uma por linha)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Fotos e vídeos são adicionados depois de salvar, no cartão da questão.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val wrongList = wrong.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
                val hintList = hints.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
                when {
                    text.isBlank() -> error = "Digite a pergunta."
                    correct.isBlank() -> error = "Digite a alternativa correta."
                    wrongList.isEmpty() -> error = "Digite pelo menos uma alternativa incorreta."
                    correct.trim() in wrongList -> error = "A alternativa correta não pode repetir uma incorreta."
                    else -> onSave(text, correct, wrongList, hintList)
                }
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
