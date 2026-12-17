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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.estudos.app.ui.components.ConfirmDialog

@Composable
fun GrammarQuestionsScreen(
    vm: GrammarQuestionsViewModel,
    onBack: () -> Unit,
    onEdit: (String?) -> Unit
) {
    val set by vm.set.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    var deleting by remember { mutableStateOf<GrammarQuestionRow?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(set?.name ?: "Questões", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar") }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { onEdit(null) }) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("  Nova questão")
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val list = rows
        if (list == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("Este exercício-base ainda não tem questões.", style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(list, key = { _, r -> r.entity.id }) { index, row ->
                    Card(Modifier.fillMaxWidth().clickable { onEdit(row.entity.id) }) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "${index + 1}. " + row.entity.sentence.ifBlank { "(sem frase — rascunho)" },
                                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold
                            )
                            if (row.complete) {
                                Text("Completa — entra na prática.", color = GrammarGreen, style = MaterialTheme.typography.bodySmall)
                            } else {
                                Text(
                                    "Rascunho: " + row.problems.joinToString(" "),
                                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Row {
                                TextButton(onClick = { onEdit(row.entity.id) }) { Text("Editar") }
                                TextButton(onClick = { vm.move(row.entity.id, -1) }, enabled = index > 0) { Text("↑") }
                                TextButton(onClick = { vm.move(row.entity.id, 1) }, enabled = index < list.size - 1) { Text("↓") }
                                TextButton(onClick = { deleting = row }) { Text("Excluir") }
                            }
                        }
                    }
                }
            }
        }
    }

    val toDelete = deleting
    if (toDelete != null) {
        ConfirmDialog(
            title = "Excluir questão?",
            text = "Esta questão será removida permanentemente.",
            confirmLabel = "Excluir",
            onConfirm = { vm.delete(toDelete.entity.id); deleting = null },
            onDismiss = { deleting = null }
        )
    }
}
