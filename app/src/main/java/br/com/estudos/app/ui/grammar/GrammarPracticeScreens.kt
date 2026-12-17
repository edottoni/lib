@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package br.com.estudos.app.ui.grammar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.estudos.app.data.plural
import br.com.estudos.app.domain.grammar.Difficulty
import br.com.estudos.app.domain.grammar.GrammarModeKey
import br.com.estudos.app.domain.grammar.SpaceMode
import kotlin.math.roundToInt

// ------------------------------------------------------------------ configuração

@Composable
fun GrammarPracticeSetupScreen(
    vm: GrammarPracticeSetupViewModel,
    modeKey: String,
    onBack: () -> Unit,
    onPlaySet: (setId: String, retry: Boolean) -> Unit,
    onPlayMixed: (easy: Int, medium: Int, hard: Int, retry: Boolean) -> Unit
) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Praticar — ${GrammarModeKey.label(modeKey)}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar") }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (vm.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth().clickable { vm.allowRetry = !vm.allowRetry }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = vm.allowRetry, onCheckedChange = { vm.allowRetry = it })
                    Text("Permitir tentar de novo depois de errar (o erro continua registrado)", style = MaterialTheme.typography.bodyMedium)
                }
                Text("Exercícios-base", style = MaterialTheme.typography.titleMedium)
                if (vm.sets.isEmpty()) Text("Nenhum exercício-base criado ainda.", style = MaterialTheme.typography.bodyMedium)
                vm.sets.forEach { s ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(s.name, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${Difficulty.from(s.difficulty).label} · ${s.complete} completas de ${s.total}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (s.complete == 0) {
                                    Text("Sem questões completas — rascunhos não entram na prática.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                            Button(onClick = { onPlaySet(s.id, vm.allowRetry) }, enabled = s.complete > 0) { Text("Praticar") }
                        }
                    }
                }

                Text("Treino misto", style = MaterialTheme.typography.titleMedium)
                Text("Sorteia questões completas de qualquer exercício-base, por dificuldade.", style = MaterialTheme.typography.bodySmall)
                DifficultySlider("Fácil", vm.availableEasy, vm.wantEasy) { vm.wantEasy = it }
                DifficultySlider("Médio", vm.availableMedium, vm.wantMedium) { vm.wantMedium = it }
                DifficultySlider("Difícil", vm.availableHard, vm.wantHard) { vm.wantHard = it }
                val total = vm.wantEasy + vm.wantMedium + vm.wantHard
                Button(
                    onClick = { onPlayMixed(vm.wantEasy, vm.wantMedium, vm.wantHard, vm.allowRetry) },
                    enabled = total > 0, modifier = Modifier.fillMaxWidth()
                ) { Text("Começar treino ($total questões)") }
            }
        }
    }
}

@Composable
private fun DifficultySlider(label: String, available: Int, value: Int, onChange: (Int) -> Unit) {
    val max = available
    Column(Modifier.fillMaxWidth()) {
        Text(
            if (max == 0) "$label: nenhuma questão completa" else "$label: ${value.coerceIn(0, max)} de $max",
            style = MaterialTheme.typography.titleSmall
        )
        Slider(
            value = value.coerceIn(0, max).toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = 0f..max.coerceAtLeast(1).toFloat(),
            steps = (max - 1).coerceAtLeast(0),
            enabled = max > 0
        )
    }
}

// ------------------------------------------------------------------ sessão

@Composable
fun GrammarPlayScreen(vm: GrammarPlayViewModel, onBack: () -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vm.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar") }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                vm.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                vm.empty -> Text(
                    "Não há questões completas para praticar.\nComplete as questões (ou crie mais) e tente de novo.",
                    modifier = Modifier.align(Alignment.Center).padding(32.dp), textAlign = TextAlign.Center
                )
                vm.finished -> ResultView(vm, onBack)
                else -> QuestionView(vm)
            }
        }
    }
}

@Composable
private fun QuestionView(vm: GrammarPlayViewModel) {
    val item = vm.current ?: return
    val q = item.pool.question
    val byId = q.pieces.associateBy { it.id }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GrammarProgressBar(vm.results, vm.index)
        Text("Questão ${vm.index + 1} de ${vm.session.size} · ${Difficulty.from(item.pool.difficulty).label}", style = MaterialTheme.typography.labelLarge)
        Text(q.sentence, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (q.instruction.isNotBlank()) Text(q.instruction, style = MaterialTheme.typography.bodyMedium)

        if (q.referents.isNotEmpty() && SpaceMode.from(q.spaceMode) != SpaceMode.NONE) {
            if (q.spaceRule.isNotBlank()) Text(q.spaceRule, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text("Arraste os referentes no espaço de sinalização:", style = MaterialTheme.typography.bodySmall)
            SpaceBoard(
                referents = q.referents, positions = vm.positions,
                showZones = vm.checked && q.evalSpace && SpaceMode.from(q.spaceMode) == SpaceMode.ZONES,
                selectedId = null, interactive = !vm.checked,
                onMove = { id, x, y -> vm.movePosition(id, x, y) }
            )
        }

        if (q.evalSequence) {
            Text("Peças disponíveis (toque para colocar na resposta):", style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item.pieces.filter { it.id !in vm.answer }.forEach { piece ->
                    OutlinedButton(onClick = { vm.addPiece(piece.id) }, enabled = !vm.checked) { Text(piece.label) }
                }
            }
            Text("Sua resposta (segure e arraste para reordenar):", style = MaterialTheme.typography.bodySmall)
            val chosen = vm.answer.mapNotNull { byId[it] }
            if (chosen.isEmpty()) {
                Text("(vazia)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                ReorderableAnswer(items = chosen, enabled = !vm.checked, onMove = { f, t -> vm.moveAnswer(f, t) }, onRemove = { vm.removeAt(it) })
            }
        }

        if (q.hints.isNotEmpty() && !vm.checked) {
            OutlinedButton(onClick = { vm.showHint() }, enabled = vm.hintsShown < q.hints.size) {
                Text("Dica (${vm.hintsShown}/${q.hints.size})")
            }
        }
        q.hints.take(vm.hintsShown).forEachIndexed { i, h -> Text("💡 ${i + 1}. $h", style = MaterialTheme.typography.bodyMedium) }

        val evaluation = vm.evaluation
        if (!vm.checked) {
            Button(onClick = { vm.check() }, modifier = Modifier.fillMaxWidth()) { Text("Verificar") }
        } else if (evaluation != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (evaluation.correct) "Correto!" else "Ainda não.",
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        color = if (evaluation.correct) GrammarGreen else GrammarRed
                    )
                    if (evaluation.sequenceOk == false) {
                        val expected = q.answers.firstOrNull().orEmpty().joinToString(" → ") { byId[it]?.label ?: "?" }
                        Text("Sequência: resposta aceita → $expected", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (evaluation.spaceOk == false) {
                        Text(
                            "Espaço: " + q.spaceRule.ifBlank { "a disposição dos referentes não segue a regra definida." },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (q.explanation.isNotBlank()) Text(q.explanation, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (vm.allowRetry && !evaluation.correct) {
                OutlinedButton(onClick = { vm.retry() }, modifier = Modifier.fillMaxWidth()) { Text("Tentar de novo (o erro continua contando)") }
            }
            Button(onClick = { vm.next() }, modifier = Modifier.fillMaxWidth()) {
                Text(if (vm.index < vm.session.size - 1) "Próxima questão" else "Ver resultado")
            }
        }
    }
}

@Composable
private fun ResultView(vm: GrammarPlayViewModel, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GrammarProgressBar(vm.results, -1)
        Text("Prática concluída!", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Você acertou ${vm.correctCount} de ${vm.session.size} (${plural(vm.wrongCount, "erro", "erros")}).",
            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center
        )
        Button(onClick = { vm.redoAll() }, modifier = Modifier.fillMaxWidth()) { Text("Refazer todos os exercícios") }
        OutlinedButton(onClick = { vm.redoWrong() }, enabled = vm.wrongCount > 0, modifier = Modifier.fillMaxWidth()) {
            Text("Refazer só os que errei (${vm.wrongCount})")
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Voltar") }
    }
}
