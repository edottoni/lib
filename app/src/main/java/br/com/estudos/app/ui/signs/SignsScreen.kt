@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.estudos.app.ui.signs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.estudos.app.data.ImportAction
import br.com.estudos.app.data.plural
import br.com.estudos.app.domain.signs.ClassCodes
import br.com.estudos.app.domain.signs.SignClass
import br.com.estudos.app.domain.signs.SignDeepSearch
import br.com.estudos.app.domain.signs.SignFilter
import br.com.estudos.app.domain.signs.SignOrganization
import br.com.estudos.app.domain.signs.SignOrganizer
import br.com.estudos.app.domain.signs.SignType
import br.com.estudos.app.domain.txt.Severity
import br.com.estudos.app.ui.components.ConfirmDialog
import br.com.estudos.app.ui.components.SectionHeader
import kotlin.math.roundToInt

private fun statusOf(row: SignRow): String = when {
    !row.sign.learned -> "Novo (não aprendido)"
    row.stale -> "Aprendido · sem prática há tempo"
    else -> "Aprendido"
}

private fun detailsOf(row: SignRow): String {
    val type = SignType.from(row.sign.type).label
    val context = row.sign.contextText.trim()
    return if (context.isEmpty()) type else "$type · $context"
}

private fun classesOf(row: SignRow): String =
    row.meanings.flatMap { ClassCodes.of(it) }.distinct().sorted().joinToString(", ") { SignClass.label(it) }

@Composable
fun SignsScreen(
    vm: SignsViewModel,
    showBack: Boolean = true,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    onEdit: (String) -> Unit,
    onPractice: () -> Unit
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val pendingDelete by vm.pendingDelete.collectAsStateWithLifecycle()
    val importState by vm.importState.collectAsStateWithLifecycle()
    val working by vm.working.collectAsStateWithLifecycle()
    val report by vm.report.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    var query by rememberSaveable { mutableStateOf("") }
    var organizeMenu by remember { mutableStateOf(false) }
    var filesMenu by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) vm.exportTxt(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.onTxtPicked(uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.folderName.ifBlank { "Sinais" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (showBack) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                        }
                    }
                },
                actions = {
                    Box {
                        TextButton(onClick = { filesMenu = true }) { Text("Arquivos") }
                        DropdownMenu(expanded = filesMenu, onDismissRequest = { filesMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Exportar sinais desta pasta (TXT)") },
                                onClick = {
                                    filesMenu = false
                                    exportLauncher.launch("${state.folderName.ifBlank { "sinais" }}_sinais.txt")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Importar sinais (TXT) para esta pasta") },
                                onClick = {
                                    filesMenu = false
                                    importLauncher.launch(arrayOf("*/*"))
                                }
                            )
                        }
                    }
                    Box {
                        TextButton(onClick = { organizeMenu = true }) { Text("Organizar") }
                        DropdownMenu(expanded = organizeMenu, onDismissRequest = { organizeMenu = false }) {
                            SignOrganization.values().forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(if (option == state.organization) "✓ ${option.label}" else option.label) },
                                    onClick = {
                                        organizeMenu = false
                                        vm.setOrganization(option)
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
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (working != null) {
                Column(Modifier.fillMaxWidth()) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(working.orEmpty(), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = onAdd, modifier = Modifier.weight(1f)) { Text("Adicionar sinal") }
                OutlinedButton(onClick = onPractice, modifier = Modifier.weight(1f)) { Text("Praticar sinais") }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Pesquisar sinal, significado ou exemplo") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            )
            FilterBar(filter) { vm.setFilter(it) }

            val rows = state.rows
            val filtered = rows.filter { filter.matches(it.sign, it.media, it.meanings) }
            if (state.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else if (rows.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "Nenhum sinal cadastrado.\nToque em “Adicionar sinal” ou importe um TXT.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            } else if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("Nenhum sinal combina com os filtros.", style = MaterialTheme.typography.bodyLarge)
                }
            } else if (query.isNotBlank()) {
                val found = SignDeepSearch.rank(filtered, query, { it.sign }, { it.meanings })
                if (found.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("Nenhum sinal encontrado para “${query.trim()}”.")
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(found, key = { it.sign.id }) { row ->
                            ResultCard(
                                row = row,
                                onOpen = { onOpen(row.sign.id) },
                                onEdit = { onEdit(row.sign.id) },
                                onToggleLearned = { vm.toggleLearned(row.sign) },
                                onDelete = { vm.requestDelete(row.sign) }
                            )
                        }
                    }
                }
            } else {
                val byId = filtered.associateBy { it.sign.id }
                val groups = SignOrganizer.group(filtered.map { it.sign }, state.organization)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    groups.forEach { group ->
                        item(key = "group-${group.title}") { SectionHeader("${group.title} (${group.signs.size})") }
                        items(group.signs, key = { it.id }) { sign ->
                            val row = byId[sign.id]
                            if (row != null) {
                                CompactRow(
                                    row = row,
                                    onOpen = { onOpen(sign.id) },
                                    onEdit = { onEdit(sign.id) },
                                    onToggleLearned = { vm.toggleLearned(sign) },
                                    onDelete = { vm.requestDelete(sign) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val request = pendingDelete
    if (request != null) {
        val used = request.dependents
        ConfirmDialog(
            title = "Excluir sinal?",
            text = "“${request.sign.name}”, suas fotos/vídeos, significados e o histórico de prática serão removidos permanentemente." +
                if (used.isEmpty()) "" else
                    "\n\nEle é componente de ${plural(used.size, "sinal composto", "sinais compostos")}: " +
                        used.take(8).joinToString(", ") { "“${it.name}” (${it.folderName})" } +
                        (if (used.size > 8) " e outros" else "") +
                        ". Ao excluir, ele será retirado dessas composições.",
            confirmLabel = "Excluir",
            onConfirm = { vm.confirmDelete() },
            onDismiss = { vm.cancelDelete() }
        )
    }

    val imp = importState
    if (imp != null) {
        SignImportDialog(imp, vm)
    }

    val text = report
    if (text != null) {
        AlertDialog(
            onDismissRequest = { vm.dismissReport() },
            title = { Text("Importação concluída") },
            text = { Text(text, modifier = Modifier.heightIn(max = 360.dp)) },
            confirmButton = { TextButton(onClick = { vm.dismissReport() }) { Text("OK") } }
        )
    }
}

@Composable
private fun FilterBar(filter: SignFilter, onChange: (SignFilter) -> Unit) {
    var classMenu by remember { mutableStateOf(false) }
    var typeMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
        Box {
            TextButton(onClick = { classMenu = true }) {
                Text(if (filter.classCode == null) "Classe ▾" else "${SignClass.label(filter.classCode)} ▾", maxLines = 1)
            }
            DropdownMenu(expanded = classMenu, onDismissRequest = { classMenu = false }) {
                DropdownMenuItem(text = { Text("Todas as classes") }, onClick = { classMenu = false; onChange(filter.copy(classCode = null)) })
                SignClass.values().forEach { c ->
                    DropdownMenuItem(
                        text = { Text(if (filter.classCode == c.code) "✓ ${c.label}" else c.label) },
                        onClick = { classMenu = false; onChange(filter.copy(classCode = c.code)) }
                    )
                }
            }
        }
        Box {
            TextButton(onClick = { typeMenu = true }) { Text("${filter.type?.label ?: "Tipo"} ▾", maxLines = 1) }
            DropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                DropdownMenuItem(text = { Text("Todos os tipos") }, onClick = { typeMenu = false; onChange(filter.copy(type = null)) })
                SignType.values().forEach { t ->
                    DropdownMenuItem(text = { Text(t.label) }, onClick = { typeMenu = false; onChange(filter.copy(type = t)) })
                }
            }
        }
        Box {
            TextButton(onClick = { moreMenu = true }) { Text("Mais ▾") }
            DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                DropdownMenuItem(
                    text = { Text(if (filter.withPhotos) "✓ Com fotos" else "Com fotos") },
                    onClick = { onChange(filter.copy(withPhotos = !filter.withPhotos)) }
                )
                DropdownMenuItem(
                    text = { Text(if (filter.withVideos) "✓ Com vídeos" else "Com vídeos") },
                    onClick = { onChange(filter.copy(withVideos = !filter.withVideos)) }
                )
                DropdownMenuItem(
                    text = { Text(if (filter.withMeanings) "✓ Com significados" else "Com significados") },
                    onClick = { onChange(filter.copy(withMeanings = !filter.withMeanings)) }
                )
            }
        }
        if (filter.isActive) TextButton(onClick = { onChange(SignFilter()) }) { Text("Limpar") }
    }
}

@Composable
private fun CompactRow(
    row: SignRow,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onToggleLearned: () -> Unit,
    onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(
            Modifier.padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SignThumb(row.media.firstOrNull(), 52.dp)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(
                    row.sign.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    detailsOf(row), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                val classes = classesOf(row)
                if (classes.isNotEmpty()) {
                    Text(
                        classes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LevelBar(row.level, Modifier.width(72.dp))
                    Text(
                        "  ${(row.level * 100).roundToInt()}% · ${statusOf(row)}",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Mais opções de ${row.sign.name}")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Abrir") }, onClick = { menu = false; onOpen() })
                    DropdownMenuItem(text = { Text("Editar sinal") }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(
                        text = { Text(if (row.sign.learned) "Marcar como não aprendido" else "Marcar como aprendido") },
                        onClick = { menu = false; onToggleLearned() }
                    )
                    DropdownMenuItem(text = { Text("Excluir sinal") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun ResultCard(
    row: SignRow,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onToggleLearned: () -> Unit,
    onDelete: () -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SignMediaPager(row.media, Modifier.align(Alignment.CenterHorizontally))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    row.sign.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Tipo: ${SignType.from(row.sign.type).label}", style = MaterialTheme.typography.bodySmall)
                    if (row.sign.contextText.isNotBlank()) {
                        Text("Contexto: ${row.sign.contextText}", style = MaterialTheme.typography.bodySmall)
                    }
                    val classes = classesOf(row)
                    if (classes.isNotEmpty()) Text("Classes: $classes", style = MaterialTheme.typography.bodySmall)
                    Text("Situação: ${statusOf(row)}", style = MaterialTheme.typography.bodySmall)
                    Text("Nível: ${(row.level * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall)
                    LevelBar(row.level, Modifier.fillMaxWidth())
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onOpen) { Text("Abrir") }
                TextButton(onClick = onEdit) { Text("Editar") }
                TextButton(onClick = onToggleLearned) { Text(if (row.sign.learned) "Não aprendido" else "Aprendido") }
                TextButton(onClick = onDelete) { Text("Excluir") }
            }
        }
    }
}

// ------------------------------------------------------------------ importação de TXT

@Composable
private fun SignImportDialog(state: SignImportState, vm: SignsViewModel) {
    val preview = state.preview
    val items = preview.items
    val rejected = items.count { it.record.rejected }
    val importable = items.size - rejected
    val duplicates = items.withIndex().filter { v -> !v.value.record.rejected && (v.value.duplicateById != null || v.value.duplicateByName != null) }
    val attention = items.withIndex().filter { v -> v.value.record.rejected || v.value.unresolved.isNotEmpty() }
    var confirmReplace by remember { mutableStateOf(false) }
    val needsReplaceConfirm = state.replaceCount > 0

    AlertDialog(
        onDismissRequest = { vm.cancelImport() },
        title = { Text("Importar sinais") },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "${plural(items.size, "registro", "registros")} em “${state.fileName}” (formato versão ${preview.file.version}). " +
                                "${plural(importable, "importável", "importáveis")}, ${plural(rejected, "rejeitado", "rejeitados")}.",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "Tudo entra NESTA pasta. Fotos e vídeos não vêm no TXT: use o ZIP para trazer as mídias.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                if (duplicates.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${plural(duplicates.size, "possível duplicata", "possíveis duplicatas")} — escolha o que fazer:", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                ImportAction.values().forEach { a ->
                                    OutlinedButton(onClick = { vm.setActionForDuplicates(a) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                        Text(a.label.substringBefore(' '), style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                    itemsIndexed(duplicates) { _, (index, item) ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.record.name, fontWeight = FontWeight.SemiBold)
                                val existing = item.duplicateById ?: item.duplicateByName
                                val why = if (item.duplicateById != null) "mesmo identificador" else "mesmo nome"
                                Text(
                                    "Já existe ($why): “${existing?.name.orEmpty()}” na pasta “${existing?.folderName.orEmpty()}”" +
                                        (existing?.firstMeaning?.let { " — $it" } ?: "") + ".",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "No arquivo: ${plural(item.record.meanings.size, "significado", "significados")}" +
                                        (if (item.record.mediaNames.isNotEmpty()) ", ${plural(item.record.mediaNames.size, "mídia citada", "mídias citadas")}" else "") +
                                        (if (item.record.classCodes.isNotEmpty()) ", classes: " + item.record.classCodes.joinToString { SignClass.label(it) } else "") + ".",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    ImportAction.values().forEach { a ->
                                        val selected = state.actions[index] == a
                                        if (selected) {
                                            Button(onClick = { vm.setImportAction(index, a) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                                Text(a.label.substringBefore(' '), style = MaterialTheme.typography.labelSmall)
                                            }
                                        } else {
                                            OutlinedButton(onClick = { vm.setImportAction(index, a) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                                Text(a.label.substringBefore(' '), style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (attention.isNotEmpty()) {
                    item { Text("Atenção:", style = MaterialTheme.typography.titleSmall) }
                    itemsIndexed(attention) { _, (_, item) ->
                        val r = item.record
                        val lines = mutableListOf<String>()
                        r.problems.filter { it.severity == Severity.ERROR }.forEach { lines.add("Erro: ${it.message}") }
                        if (item.unresolved.isNotEmpty()) {
                            lines.add("Componentes não encontrados: ${item.unresolved.joinToString { "“$it”" }}.")
                        }
                        Text(
                            "• ${r.name.ifBlank { "Registro ${r.number}" }}: ${lines.joinToString(" ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (r.rejected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                val warnings = preview.file.issues.filter { it.severity == Severity.WARNING }
                if (warnings.isNotEmpty()) {
                    item { Text("Avisos (${warnings.size}):", style = MaterialTheme.typography.titleSmall) }
                    items(warnings.take(20)) { w ->
                        Text(
                            (if (w.line > 0) "Linha ${w.line}: " else "") + w.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (needsReplaceConfirm) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().clickable { confirmReplace = !confirmReplace },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = confirmReplace, onCheckedChange = { confirmReplace = it })
                            Text(
                                "Entendo que ${plural(state.replaceCount, "sinal existente será substituído", "sinais existentes serão substituídos")} " +
                                    "(significados e, se o arquivo trouxer, mídias).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { vm.confirmImport() },
                enabled = importable > 0 && !preview.file.fatal && (!needsReplaceConfirm || confirmReplace)
            ) { Text("Importar") }
        },
        dismissButton = { TextButton(onClick = { vm.cancelImport() }) { Text("Cancelar") } }
    )
}
