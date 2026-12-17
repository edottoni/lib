@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.estudos.app.ui.grammar

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.estudos.app.data.GrammarImportPolicy
import br.com.estudos.app.data.plural
import br.com.estudos.app.domain.grammar.GrammarModeKey
import br.com.estudos.app.domain.txt.Severity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

@Composable
fun GrammarHomeScreen(
    vm: GrammarHomeViewModel,
    showBack: Boolean = true,
    onBack: () -> Unit,
    onOpenMode: (String) -> Unit
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val working by vm.working.collectAsStateWithLifecycle()
    val preview by vm.preview.collectAsStateWithLifecycle()
    val report by vm.report.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    var menu by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) vm.exportTxt(uri, null)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.onTxtPicked(uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.folderName.ifBlank { "Gramática da Libras" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (showBack) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar") }
                    }
                },
                actions = {
                    Box {
                        TextButton(onClick = { menu = true }) { Text("Arquivos") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Exportar pasta inteira (TXT)") },
                                onClick = { menu = false; exportLauncher.launch("gramatica_libras.txt") }
                            )
                            DropdownMenuItem(
                                text = { Text("Importar TXT de gramática") },
                                onClick = { menu = false; importLauncher.launch(arrayOf("*/*")) }
                            )
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (working != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(working.orEmpty(), style = MaterialTheme.typography.labelSmall)
            }
            Text(
                "Escolha um modo. Cada modo tem material de estudo, exercícios-base criados por você e prática.",
                style = MaterialTheme.typography.bodyMedium
            )
            listOf(GrammarModeKey.BASIC, GrammarModeKey.SPACE).forEach { key ->
                val stats = state.stats[key]
                Card(Modifier.fillMaxWidth().clickable { onOpenMode(key) }) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(GrammarModeKey.label(key), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(GrammarModeKey.description(key), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${plural(stats?.materials ?: 0, "bloco de material", "blocos de material")} · " +
                                "${plural(stats?.sets ?: 0, "exercício-base", "exercícios-base")} · " +
                                plural(stats?.questions ?: 0, "questão", "questões"),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }

    val current = preview
    if (current != null) {
        val file = current.file
        AlertDialog(
            onDismissRequest = { vm.cancelImport() },
            title = { Text("Importar gramática") },
            text = {
                LazyColumn(Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (!file.fatal) {
                                Text(
                                    "Escopo: ${if (file.scope == "MODO") "um modo" else "pasta inteira"} · " +
                                        "${plural(file.materialCount, "bloco de material", "blocos de material")}, " +
                                        "${plural(file.setCount, "exercício-base", "exercícios-base")}, " +
                                        "${plural(file.questionCount, "questão", "questões")}.",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                val dupSets = current.existingSetIds.size
                                val dupMats = current.existingMaterialIds.size
                                if (dupSets + dupMats > 0) {
                                    Text(
                                        "Já existem ${plural(dupSets, "exercício-base", "exercícios-base")} e " +
                                            "${plural(dupMats, "bloco de material", "blocos de material")} com os mesmos identificadores.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                if (current.possibleNameDuplicates.isNotEmpty()) {
                                    Text(
                                        "Possíveis duplicatas por nome/dificuldade: " + current.possibleNameDuplicates.take(6).joinToString(", ") + ".",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            } else {
                                Text("Este arquivo não pode ser importado.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                    if (!file.fatal) {
                        items(GrammarImportPolicy.values().toList()) { p ->
                            Row(
                                Modifier.fillMaxWidth().clickable { vm.policy = p },
                                verticalAlignment = Alignment.Top
                            ) {
                                RadioButton(selected = vm.policy == p, onClick = { vm.policy = p })
                                Column(Modifier.padding(top = 12.dp)) {
                                    Text(p.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(p.help, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        if (vm.policy == GrammarImportPolicy.REPLACE) {
                            item {
                                Row(
                                    Modifier.fillMaxWidth().clickable { vm.replaceConfirmed = !vm.replaceConfirmed },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(checked = vm.replaceConfirmed, onCheckedChange = { vm.replaceConfirmed = it })
                                    Text(
                                        "Entendo que o material e os exercícios atuais dos modos presentes no arquivo serão APAGADOS e substituídos.",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                    if (file.issues.isNotEmpty()) {
                        item { Text("Problemas (${file.issues.size}):", style = MaterialTheme.typography.titleSmall) }
                        items(file.issues.take(40)) { issue ->
                            val kind = if (issue.severity == Severity.ERROR) "Erro" else "Aviso"
                            Text(
                                "$kind${if (issue.line > 0) " (linha ${issue.line})" else ""}: ${issue.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (issue.severity == Severity.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { vm.confirmImport() },
                    enabled = !file.fatal && (vm.policy != GrammarImportPolicy.REPLACE || vm.replaceConfirmed)
                ) { Text("Importar") }
            },
            dismissButton = { TextButton(onClick = { vm.cancelImport() }) { Text("Cancelar") } }
        )
    }

    val text = report
    if (text != null) {
        AlertDialog(
            onDismissRequest = { vm.dismissReport() },
            title = { Text("Importação concluída") },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { vm.dismissReport() }) { Text("OK") } }
        )
    }
}

@Composable
fun GrammarModeScreen(
    vm: GrammarHomeViewModel,
    modeKey: String,
    onBack: () -> Unit,
    onMaterial: () -> Unit,
    onSets: () -> Unit,
    onPractice: () -> Unit
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val working by vm.working.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    val stats = state.stats[modeKey]
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) vm.exportTxt(uri, modeKey)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(GrammarModeKey.label(modeKey), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar") }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (working != null) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(GrammarModeKey.description(modeKey), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onMaterial, modifier = Modifier.fillMaxWidth()) {
                Text("Material de estudo (${stats?.materials ?: 0})")
            }
            Button(onClick = onSets, modifier = Modifier.fillMaxWidth()) {
                Text("Exercícios-base (${stats?.sets ?: 0} · ${plural(stats?.questions ?: 0, "questão", "questões")})")
            }
            Button(onClick = onPractice, modifier = Modifier.fillMaxWidth(), enabled = (stats?.questions ?: 0) > 0) {
                Text("Praticar")
            }
            OutlinedButton(
                onClick = { exportLauncher.launch("gramatica_${GrammarModeKey.toTxt(modeKey).lowercase()}.txt") },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Exportar este modo (TXT)") }
            Text(
                "Questões incompletas (rascunhos) ficam salvas, mas só aparecem na prática depois de completas.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
