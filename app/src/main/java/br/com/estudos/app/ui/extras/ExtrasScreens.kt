@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.estudos.app.ui.extras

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.estudos.app.data.FavoriteItem
import br.com.estudos.app.data.plural
import br.com.estudos.app.domain.extras.GlobalSearch
import br.com.estudos.app.domain.extras.HistoryStats
import br.com.estudos.app.domain.extras.SearchDoc
import br.com.estudos.app.domain.extras.SearchKind
import br.com.estudos.app.domain.lib.FixedAreas
import br.com.estudos.app.ui.BaseViewModel
import br.com.estudos.app.ui.Routes
import br.com.estudos.app.ui.components.ConfirmDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Rota para abrir um item encontrado ou favorito. */
fun routeFor(doc: SearchDoc): String = when (doc.kind) {
    SearchKind.SIGN -> Routes.signDetail(doc.id)
    SearchKind.THEORY -> Routes.browse(FixedAreas.THEORY_COURSE, doc.ref.ifBlank { null })
    SearchKind.VIDEO ->
        if ('|' in doc.ref) grammarRoute(doc.ref) else Routes.browse(FixedAreas.THEORY_COURSE, doc.ref.ifBlank { null })
    SearchKind.GRAMMAR -> grammarRoute(doc.ref)
    SearchKind.EXERCISE -> Routes.exercise(doc.id)
    SearchKind.QUESTION -> Routes.exercise(doc.ref)
}

private fun grammarRoute(ref: String): String {
    val parts = ref.split('|')
    return Routes.grammarMaterial(parts.getOrElse(0) { FixedAreas.GRAMMAR_FOLDER }, parts.getOrElse(1) { "BASIC" })
}

@Composable
private fun ExtrasScaffold(
    title: String,
    vm: BaseViewModel,
    onBack: () -> Unit,
    content: @Composable (PaddingValues) -> Unit
) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar") }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        content = content
    )
}

@Composable
private fun Loading(padding: PaddingValues) {
    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun EmptyText(padding: PaddingValues, text: String) {
    Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ================================================================= Revisar agora
@Composable
fun ReviewScreen(vm: ReviewViewModel, onBack: () -> Unit, onOpenSign: (String) -> Unit, onPracticeAll: () -> Unit) {
    ExtrasScaffold("Revisar agora", vm, onBack) { padding ->
        when {
            vm.loading -> Loading(padding)
            vm.items.isEmpty() -> EmptyText(padding, "Nenhum sinal precisa de revisão agora. Continue praticando.")
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "head") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            plural(vm.items.size, "sinal para revisar", "sinais para revisar"),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Button(onClick = onPracticeAll, modifier = Modifier.fillMaxWidth()) { Text("Praticar estes sinais") }
                    }
                }
                items(vm.items, key = { it.sign.id }) { item ->
                    Card(Modifier.fillMaxWidth().clickable { onOpenSign(item.sign.id) }) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(item.sign.name, style = MaterialTheme.typography.titleSmall)
                            item.reasons.forEach {
                                Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ================================================================= Favoritos
@Composable
fun FavoritesScreen(vm: FavoritesViewModel, onBack: () -> Unit, onOpen: (String) -> Unit) {
    ExtrasScaffold("Favoritos", vm, onBack) { padding ->
        when {
            vm.loading -> Loading(padding)
            vm.items.isEmpty() -> EmptyText(
                padding,
                "Você ainda não tem favoritos. Toque em ☆ Favoritar num sinal, ou na estrela de um texto ou vídeo."
            )
            else -> {
                val groups = vm.items.groupBy { it.doc.kind }
                LazyColumn(
                    Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    groups.forEach { (kind, list) ->
                        item(key = "h-" + kind.name) {
                            Text(kind.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        items(list, key = { kind.name + "-" + it.doc.id }) { fav -> FavoriteRow(fav, onOpen) { vm.remove(fav) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteRow(item: FavoriteItem, onOpen: (String) -> Unit, onRemove: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable { onOpen(routeFor(item.doc)) }) {
        Row(Modifier.padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("★ " + item.doc.title.ifBlank { "(sem título)" }, style = MaterialTheme.typography.titleSmall)
                val snippet = GlobalSearch.snippet(item.doc.body, 70)
                if (snippet.isNotBlank()) {
                    Text(snippet, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextButton(onClick = onRemove) { Text("Remover") }
        }
    }
}

// ================================================================= Busca geral
@Composable
fun SearchScreen(vm: SearchViewModel, onBack: () -> Unit, onOpen: (String) -> Unit) {
    ExtrasScaffold("Buscar", vm, onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = vm.query,
                onValueChange = { vm.setQuery(it) },
                label = { Text("Buscar em tudo (offline)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SearchKind.values().forEach { kind ->
                    FilterChip(
                        selected = kind in vm.kinds,
                        onClick = { vm.toggleKind(kind) },
                        label = { Text(kind.label) }
                    )
                }
            }
            when {
                vm.loading -> Loading(PaddingValues(0.dp))
                vm.query.isBlank() -> EmptyText(
                    PaddingValues(0.dp),
                    "Digite para buscar em sinais, significados, textos, vídeos, exercícios e questões. Nada sai do aparelho."
                )
                vm.results.isEmpty() -> EmptyText(PaddingValues(0.dp), "Nada encontrado. Tente outra palavra ou remova os filtros.")
                else -> {
                    val groups = vm.results.groupBy { it.doc.kind }
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        groups.forEach { (kind, hits) ->
                            item(key = "h-" + kind.name) {
                                Text(
                                    kind.label + " (" + hits.size + ")",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            items(hits, key = { kind.name + "-" + it.doc.id }) { hit ->
                                Card(Modifier.fillMaxWidth().clickable { onOpen(routeFor(hit.doc)) }) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(hit.doc.title.ifBlank { "(sem título)" }, style = MaterialTheme.typography.titleSmall)
                                        val snippet = GlobalSearch.snippet(hit.doc.body)
                                        if (snippet.isNotBlank()) {
                                            Text(
                                                snippet,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ================================================================= Histórico
@Composable
fun HistoryScreen(vm: HistoryViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    ExtrasScaffold("Histórico", vm, onBack) { padding ->
        val summary = state.summary
        if (state.loading || summary == null) {
            Loading(padding)
        } else if (state.sessions.isEmpty()) {
            EmptyText(padding, "Nenhuma prática concluída ainda. Termine uma prática para ver o resumo aqui.")
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "summary") {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Resumo geral", style = MaterialTheme.typography.titleMedium)
                            Text(
                                plural(summary.sessions, "prática concluída", "práticas concluídas") +
                                    " · " + summary.correct + " de " + summary.total + " (" + summary.percent + "%)",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            summary.byArea.forEach { a ->
                                Text(
                                    HistoryStats.areaLabel(a.area) + ": " + plural(a.sessions, "prática", "práticas") +
                                        ", " + a.percent + "% de acerto",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                item(key = "evolution") {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Últimos 7 dias", style = MaterialTheme.typography.titleMedium)
                            if (summary.evolution.isEmpty()) {
                                Text(
                                    "A evolução aparece quando houver pelo menos 3 práticas em 2 dias diferentes.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                summary.evolution.forEach { p ->
                                    Text(
                                        HistoryStats.dayLabel(p.daysAgo) + ": " + p.percent + "% (" + p.correct + " de " + p.total + ")",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }
                }
                item(key = "recent-title") {
                    Text("Práticas recentes", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                }
                items(state.sessions.take(30), key = { it.id }) { s ->
                    val whenText = SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR")).format(Date(s.finishedAt))
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(HistoryStats.areaLabel(s.area) + " · " + s.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                whenText + " · " + s.correct + " de " + s.total + " acertos",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                item(key = "clear") {
                    OutlinedButton(onClick = { confirmClear = true }, modifier = Modifier.fillMaxWidth()) { Text("Limpar histórico") }
                }
            }
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            title = "Limpar histórico?",
            text = "O resumo das práticas concluídas será apagado. Seus sinais, exercícios e o nível de cada sinal não mudam.",
            confirmLabel = "Limpar",
            onConfirm = { confirmClear = false; vm.clear() },
            onDismiss = { confirmClear = false }
        )
    }
}
