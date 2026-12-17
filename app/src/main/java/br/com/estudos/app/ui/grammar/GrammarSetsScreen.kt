@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.estudos.app.ui.grammar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.estudos.app.data.plural
import br.com.estudos.app.domain.grammar.Difficulty
import br.com.estudos.app.domain.grammar.GrammarModeKey
import br.com.estudos.app.ui.components.ConfirmDialog
import br.com.estudos.app.ui.components.SectionHeader

@Composable
fun GrammarSetsScreen(
    vm: GrammarSetsViewModel,
    modeKey: String,
    onBack: () -> Unit,
    onOpenSet: (String) -> Unit
) {
    val rows by vm.rows.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<GrammarSetRow?>(null) }
    var deleting by remember { mutableStateOf<GrammarSetRow?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Exercícios — ${GrammarModeKey.label(modeKey)}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar") }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { creating = true }) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("  Novo exercício-base")
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val list = rows
        if (list == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Nenhum exercício-base ainda.\nCrie um, escolha a dificuldade e cadastre as questões.",
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Difficulty.values().forEach { d ->
                    val inGroup = list.filter { it.set.difficulty == d.key }
                    if (inGroup.isNotEmpty()) {
                        item(key = "h-${d.key}") { SectionHeader("${d.label} (${inGroup.size})") }
                        items(inGroup, key = { it.set.id }) { row ->
                            SetCard(
                                row = row,
                                isFirst = list.first().set.id == row.set.id,
                                isLast = list.last().set.id == row.set.id,
                                onOpen = { onOpenSet(row.set.id) },
                                onEdit = { editing = row },
                                onUp = { vm.move(row.set.id, -1) },
                                onDown = { vm.move(row.set.id, 1) },
                                onDelete = { deleting = row }
                            )
                        }
                    }
                }
            }
        }
    }

    if (creating) {
        SetDialog(null, onDismiss = { creating = false }) { name, diff, shuffle, target ->
            vm.create(name, diff, shuffle, target)
        }
    }
    val toEdit = editing
    if (toEdit != null) {
        SetDialog(toEdit.set, onDismiss = { editing = null }) { name, diff, shuffle, target ->
            vm.update(toEdit.set.id, name, diff, shuffle, target)
        }
    }
    val toDelete = deleting
    if (toDelete != null) {
        ConfirmDialog(
            title = "Excluir exercício-base?",
            text = "“${toDelete.set.name}” e ${plural(toDelete.total, "questão", "questões")} serão removidos permanentemente.",
            confirmLabel = "Excluir",
            onConfirm = { vm.delete(toDelete.set.id); deleting = null },
            onDismiss = { deleting = null }
        )
    }
}

@Composable
private fun SetCard(
    row: GrammarSetRow,
    isFirst: Boolean,
    isLast: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(row.set.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "${plural(row.total, "questão", "questões")} · ${row.complete} completas · ${row.drafts} rascunhos" +
                        (row.set.targetCount?.let { " · meta $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Mais opções") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Abrir questões") }, onClick = { menu = false; onOpen() })
                    DropdownMenuItem(text = { Text("Editar nome e dificuldade") }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text("Mover para cima") }, enabled = !isFirst, onClick = { menu = false; onUp() })
                    DropdownMenuItem(text = { Text("Mover para baixo") }, enabled = !isLast, onClick = { menu = false; onDown() })
                    DropdownMenuItem(text = { Text("Excluir") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun SetDialog(
    existing: br.com.estudos.app.data.GrammarSetEntity?,
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean, Int?) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var difficulty by remember { mutableStateOf(existing?.difficulty ?: Difficulty.EASY.key) }
    var shuffle by remember { mutableStateOf(existing?.shuffleQuestions ?: true) }
    var target by remember { mutableStateOf(existing?.targetCount?.toString().orEmpty()) }
    val targetValue = target.trim().toIntOrNull()
    val targetOk = target.isBlank() || (targetValue != null && targetValue in 0..200)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Novo exercício-base" else "Editar exercício-base") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Nome") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Dificuldade", style = MaterialTheme.typography.labelLarge)
                Row {
                    Difficulty.values().forEach { d ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            RadioButton(selected = difficulty == d.key, onClick = { difficulty = d.key })
                            Text(d.label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().clickable { shuffle = !shuffle }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = shuffle, onCheckedChange = { shuffle = it })
                    Text("Embaralhar a ordem das questões na prática", style = MaterialTheme.typography.bodyMedium)
                }
                OutlinedTextField(
                    value = target, onValueChange = { target = it.filter { c -> c.isDigit() }.take(3) },
                    label = { Text(if (existing == null) "Quantas questões criar agora? (opcional)" else "Meta de questões (opcional)") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = !targetOk, modifier = Modifier.fillMaxWidth()
                )
                if (existing == null) {
                    Text(
                        "Se informar uma quantidade, o app cria essa quantidade de rascunhos vazios para você preencher.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && targetOk,
                onClick = { onSave(name.trim(), difficulty, shuffle, if (target.isBlank()) null else targetValue); onDismiss() }
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
