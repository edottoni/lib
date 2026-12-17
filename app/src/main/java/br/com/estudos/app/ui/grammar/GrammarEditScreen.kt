@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.estudos.app.ui.grammar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import br.com.estudos.app.domain.grammar.GQuestion
import br.com.estudos.app.domain.grammar.Piece
import br.com.estudos.app.domain.grammar.RelationKind
import br.com.estudos.app.domain.grammar.SpaceMode

@Composable
fun GrammarEditScreen(vm: GrammarEditViewModel, onBack: () -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(vm.saved) { if (vm.saved) onBack() }
    var answerDialog by remember { mutableStateOf<Int?>(null) }
    var answerDialogOpen by remember { mutableStateOf(false) }
    var selectedRef by remember { mutableStateOf<String?>(null) }
    var zoneDrawing by remember { mutableStateOf(false) }
    val q = vm.q

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (q.sentence.isBlank()) "Nova questão" else q.sentence, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar") }
                },
                actions = { TextButton(onClick = { vm.save() }, enabled = vm.loaded && !vm.busy) { Text("Salvar") } }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (!vm.loaded) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            Column(
                Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Situação
                val problems = vm.problems
                if (problems.isEmpty()) {
                    Text("✔ Questão completa: entra na prática.", color = GrammarGreen, style = MaterialTheme.typography.titleSmall)
                } else {
                    Text("Rascunho — falta:", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleSmall)
                    problems.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                    Text("Você pode salvar assim; rascunhos não aparecem na prática.", style = MaterialTheme.typography.bodySmall)
                }

                OutlinedTextField(
                    value = q.sentence, onValueChange = { v -> vm.edit { it.copy(sentence = v) } },
                    label = { Text("Frase em português") }, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
                )
                OutlinedTextField(
                    value = q.instruction, onValueChange = { v -> vm.edit { it.copy(instruction = v) } },
                    label = { Text("Instrução (opcional)") }, modifier = Modifier.fillMaxWidth()
                )

                // Peças
                Text("Peças", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Cada peça tem um identificador interno: peças com o mesmo texto não se confundem. " +
                        "Marque “distratora” para peças que NÃO fazem parte da resposta.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                q.pieces.forEachIndexed { index, piece ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = piece.label, onValueChange = { v -> vm.updatePiece(index, piece.copy(label = v)) },
                                    label = { Text("Peça ${index + 1}") }, singleLine = true, modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { vm.removePiece(index) }) { Text("×") }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = piece.category, onValueChange = { v -> vm.updatePiece(index, piece.copy(category = v)) },
                                    label = { Text("Categoria (opcional)") }, singleLine = true, modifier = Modifier.weight(1f)
                                )
                                Checkbox(checked = piece.distractor, onCheckedChange = { v -> vm.updatePiece(index, piece.copy(distractor = v)) })
                                Text("distratora", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.addPiece() }) { Text("Adicionar peça") }
                    if (q.pieces.isEmpty()) {
                        OutlinedButton(onClick = { vm.generatePiecesFromSentence() }) { Text("Gerar da frase") }
                    }
                }

                // Sequência
                Text("Sequência", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth().clickable { vm.edit { it.copy(evalSequence = !it.evalSequence) } }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = q.evalSequence, onCheckedChange = { v -> vm.edit { it.copy(evalSequence = v) } })
                    Text("Avaliar a sequência de peças", style = MaterialTheme.typography.bodyMedium)
                }
                if (q.evalSequence) {
                    val byId = q.pieces.associateBy { it.id }
                    q.answers.forEachIndexed { index, ids ->
                        Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    (if (index == 0) "Principal: " else "Alternativa ${index}: ") +
                                        ids.joinToString(" → ") { byId[it]?.label?.ifBlank { "(vazia)" } ?: "(peça removida)" },
                                    modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium
                                )
                                TextButton(onClick = { answerDialog = index; answerDialogOpen = true }) { Text("Editar") }
                                TextButton(onClick = { vm.removeAnswer(index) }) { Text("×") }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { answerDialog = null; answerDialogOpen = true },
                        enabled = q.pieces.any { !it.distractor }
                    ) { Text(if (q.answers.isEmpty()) "Definir resposta correta" else "Adicionar resposta aceita alternativa") }
                }

                // Espaço
                if (vm.spaceCapable) {
                    Text("Espaço de sinalização", style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.fillMaxWidth().clickable { vm.edit { it.copy(evalSpace = !it.evalSpace) } }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = q.evalSpace, onCheckedChange = { v -> vm.edit { it.copy(evalSpace = v) } })
                        Text("Avaliar a disposição espacial", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (q.evalSpace) {
                        listOf(SpaceMode.ZONES, SpaceMode.RELATIVE, SpaceMode.FREE).forEach { mode ->
                            Row(Modifier.fillMaxWidth().clickable { vm.setSpaceMode(mode) }, verticalAlignment = Alignment.Top) {
                                RadioButton(selected = SpaceMode.from(q.spaceMode) == mode, onClick = { vm.setSpaceMode(mode) })
                                Column(Modifier.padding(top = 12.dp)) {
                                    Text(mode.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(mode.help, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = q.spaceRule, onValueChange = { v -> vm.edit { it.copy(spaceRule = v) } },
                        label = { Text("Regra espacial em palavras (mostrada ao aluno)") }, modifier = Modifier.fillMaxWidth()
                    )
                    Text("Referentes", style = MaterialTheme.typography.titleSmall)
                    q.referents.forEachIndexed { index, r ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = r.label, onValueChange = { v -> vm.updateReferent(index, r.copy(label = v)) },
                                label = { Text("Referente ${index + 1}") }, singleLine = true, modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { selectedRef = r.id }) { Text(if (selectedRef == r.id) "●" else "○") }
                            TextButton(onClick = { vm.removeReferent(index); if (selectedRef == r.id) selectedRef = null }) { Text("×") }
                        }
                    }
                    OutlinedButton(onClick = { vm.addReferent() }) { Text("Adicionar referente") }
                    if (q.referents.isNotEmpty()) {
                        Text(
                            "Arraste os referentes para a posição INICIAL no quadro. Com “zonas-alvo”, selecione um referente (●) " +
                                "e use “Desenhar zona” para arrastar um retângulo no quadro.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        SpaceBoard(
                            referents = q.referents, positions = emptyMap(),
                            showZones = true, selectedId = selectedRef, interactive = true,
                            onMove = { id, x, y -> vm.moveReferentStart(id, x, y) },
                            onTap = { selectedRef = it },
                            zoneDrawing = zoneDrawing,
                            onZoneDrawn = { zone ->
                                val id = selectedRef
                                if (id != null) vm.setZone(id, zone)
                                zoneDrawing = false
                            }
                        )
                        if (SpaceMode.from(q.spaceMode) == SpaceMode.ZONES) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { zoneDrawing = !zoneDrawing }, enabled = selectedRef != null) {
                                    Text(if (zoneDrawing) "Cancelar desenho" else "Desenhar zona")
                                }
                                OutlinedButton(
                                    onClick = { selectedRef?.let { vm.setZone(it, null) } },
                                    enabled = selectedRef != null && q.referents.firstOrNull { it.id == selectedRef }?.zone != null
                                ) { Text("Remover zona") }
                            }
                        }
                    }
                    if (SpaceMode.from(q.spaceMode) == SpaceMode.RELATIVE) {
                        Text("Relações espaciais", style = MaterialTheme.typography.titleSmall)
                        val refOptions = q.referents.map { it.id to it.label.ifBlank { "(sem nome)" } }
                        q.relations.forEachIndexed { index, rel ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ChoiceButton(refOptions.firstOrNull { it.first == rel.a }?.second ?: "Referente", refOptions) { id ->
                                    vm.updateRelation(index, rel.copy(a = id))
                                }
                                ChoiceButton(
                                    RelationKind.from(rel.kind)?.label ?: "relação",
                                    RelationKind.values().map { it.key to it.label }
                                ) { key -> vm.updateRelation(index, rel.copy(kind = key)) }
                                ChoiceButton(refOptions.firstOrNull { it.first == rel.b }?.second ?: "Referente", refOptions) { id ->
                                    vm.updateRelation(index, rel.copy(b = id))
                                }
                                TextButton(onClick = { vm.removeRelation(index) }) { Text("×") }
                            }
                        }
                        OutlinedButton(onClick = { vm.addRelation() }, enabled = q.referents.size >= 2) { Text("Adicionar relação") }
                    }
                }

                // Dicas, explicação, observação
                Text("Dicas (em ordem)", style = MaterialTheme.typography.titleMedium)
                q.hints.forEachIndexed { index, hint ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = hint, onValueChange = { v -> vm.setHints(q.hints.toMutableList().also { it[index] = v }) },
                            label = { Text("Dica ${index + 1}") }, modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { vm.setHints(q.hints.filterIndexed { i, _ -> i != index }) }) { Text("×") }
                    }
                }
                OutlinedButton(onClick = { vm.setHints(q.hints + "") }) { Text("Adicionar dica") }
                OutlinedTextField(
                    value = q.explanation, onValueChange = { v -> vm.edit { it.copy(explanation = v) } },
                    label = { Text("Explicação (mostrada após responder)") }, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = q.ownerNote, onValueChange = { v -> vm.edit { it.copy(ownerNote = v) } },
                    label = { Text("Observação do responsável (não aparece na prática)") }, modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = { vm.save() }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) { Text("Salvar questão") }
            }
        }
    }

    if (answerDialogOpen) {
        AnswerDialog(
            question = q,
            initial = answerDialog?.let { q.answers.getOrNull(it) }.orEmpty(),
            onDismiss = { answerDialogOpen = false },
            onSave = { ids -> vm.setAnswer(answerDialog, ids); answerDialogOpen = false }
        )
    }
}

@Composable
private fun ChoiceButton(label: String, options: List<Pair<String, String>>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text("$label ▾", maxLines = 1, overflow = TextOverflow.Ellipsis) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (key, text) -> DropdownMenuItem(text = { Text(text) }, onClick = { open = false; onPick(key) }) }
        }
    }
}

/** Monta uma resposta aceita tocando nas peças corretas, na ordem. */
@Composable
private fun AnswerDialog(question: GQuestion, initial: List<String>, onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    val correct = question.pieces.filter { !it.distractor }
    var ids by remember { mutableStateOf(initial.filter { id -> correct.any { it.id == id } }) }
    val byId = question.pieces.associateBy { it.id }
    val remaining = correct.filter { it.id !in ids }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Resposta aceita") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Monte a ordem correta tocando nas peças:", style = MaterialTheme.typography.bodySmall)
                Text(
                    if (ids.isEmpty()) "(vazia)" else ids.joinToString(" → ") { byId[it]?.label?.ifBlank { "(vazia)" } ?: "?" },
                    style = MaterialTheme.typography.titleSmall
                )
                remaining.forEach { piece: Piece ->
                    OutlinedButton(onClick = { ids = ids + piece.id }, modifier = Modifier.fillMaxWidth()) {
                        Text(piece.label.ifBlank { "(sem texto)" })
                    }
                }
                if (ids.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { ids = ids.dropLast(1) }) { Text("Desfazer última") }
                        TextButton(onClick = { ids = emptyList() }) { Text("Limpar") }
                    }
                }
                if (remaining.isNotEmpty() && ids.isNotEmpty()) {
                    Text("A resposta precisa usar todas as peças corretas (${correct.size}).", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(ids) }, enabled = ids.isNotEmpty()) { Text("Salvar resposta") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
