@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.estudos.app.ui.home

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.estudos.app.data.plural

/** Aba "Início": resumo, atalhos para as áreas (abas 1 a 3) e sinais favoritos. */
@Composable
fun LibHomeScreen(
    vm: LibHomeViewModel,
    onOpenTab: (Int) -> Unit,
    onOpenSign: (String) -> Unit,
    onPractice: () -> Unit,
    onTransfer: () -> Unit,
    onHelp: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenReview: () -> Unit,
    onPracticeSign: (String) -> Unit
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Lib") },
                actions = {
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Mais opções")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Importar e exportar") },
                                onClick = { menu = false; onTransfer() }
                            )
                            DropdownMenuItem(
                                text = { Text("Ajuda e formato do TXT") },
                                onClick = { menu = false; onHelp() }
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "summary") {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Seus sinais", style = MaterialTheme.typography.titleMedium)
                            Text(
                                plural(state.signCount, "sinal cadastrado", "sinais cadastrados") +
                                    " · " + plural(state.learnedCount, "aprendido", "aprendidos"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                item(key = "sign-of-day") {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Sinal do dia", style = MaterialTheme.typography.titleMedium)
                            val day = state.signOfDay
                            if (day == null) {
                                Text(
                                    "Cadastre o primeiro sinal para ver um sinal por dia aqui.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(onClick = { onOpenTab(1) }, modifier = Modifier.fillMaxWidth()) { Text("Ir para Sinais") }
                            } else {
                                Text(day.name, style = MaterialTheme.typography.headlineSmall)
                                state.signOfDayReason?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { onOpenSign(day.id) }, modifier = Modifier.weight(1f)) { Text("Ver sinal") }
                                    Button(onClick = { onPracticeSign(day.id) }, modifier = Modifier.weight(1f)) { Text("Praticar") }
                                }
                            }
                        }
                    }
                }
                item(key = "review") {
                    Card(Modifier.fillMaxWidth().clickable { onOpenReview() }) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Revisar agora", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (state.reviewCount == 0) "Nenhum sinal precisa de revisão agora."
                                else plural(state.reviewCount, "sinal para revisar", "sinais para revisar"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                item(key = "tools") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenFavorites, modifier = Modifier.weight(1f)) { Text("Favoritos") }
                        OutlinedButton(onClick = onOpenSearch, modifier = Modifier.weight(1f)) { Text("Buscar") }
                        OutlinedButton(onClick = onOpenHistory, modifier = Modifier.weight(1f)) { Text("Histórico") }
                    }
                }
                item(key = "practice") {
                    Button(
                        onClick = onPractice,
                        enabled = state.signCount > 0,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Praticar sinais") }
                }
                item(key = "areas") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onOpenTab(1) }, modifier = Modifier.weight(1f)) { Text("Sinais") }
                        OutlinedButton(onClick = { onOpenTab(2) }, modifier = Modifier.weight(1f)) { Text("Gramática") }
                        OutlinedButton(onClick = { onOpenTab(3) }, modifier = Modifier.weight(1f)) { Text("Teoria") }
                    }
                }
                if (state.favoriteSigns.isNotEmpty()) {
                    item(key = "fav-title") {
                        Text(
                            "Sinais favoritos",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    items(state.favoriteSigns, key = { "sign-" + it.id }) { sign ->
                        Card(Modifier.fillMaxWidth().clickable { onOpenSign(sign.id) }) {
                            Text(
                                "★ " + sign.name,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                if (state.favoriteTheory.isNotEmpty()) {
                    item(key = "fav-theory") {
                        Text(
                            plural(state.favoriteTheory.size, "bloco favorito na Teoria", "blocos favoritos na Teoria"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
