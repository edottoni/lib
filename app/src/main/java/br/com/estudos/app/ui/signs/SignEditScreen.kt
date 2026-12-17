@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.estudos.app.ui.signs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.estudos.app.data.DraftMeaning
import br.com.estudos.app.data.DraftSignMedia
import br.com.estudos.app.data.SignMediaEntity
import br.com.estudos.app.data.SignRef
import br.com.estudos.app.domain.signs.ChatResult
import br.com.estudos.app.domain.signs.SignClass
import br.com.estudos.app.domain.signs.SignMediaNaming
import br.com.estudos.app.domain.signs.SignType
import br.com.estudos.app.domain.signs.TextNorm

private fun thumbOf(ref: SignRef): SignMediaEntity? =
    if (ref.thumbFile == null || ref.thumbType == null) null
    else SignMediaEntity("thumb-" + ref.id, ref.id, ref.thumbType, ref.thumbFile, ref.thumbFile, 0, 0L)

@Composable
fun SignEditScreen(vm: SignEditViewModel, onBack: () -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(vm.saved) { if (vm.saved) onBack() }
    var showPicker by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        vm.addMedia(uris)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(vm.name.ifBlank { "Sinal" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                modifier = Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1) Nome e contexto
                OutlinedTextField(
                    value = vm.name, onValueChange = { vm.name = it }, label = { Text("Nome do sinal") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = vm.contextText, onValueChange = { vm.contextText = it },
                    label = { Text("Contexto (família, cidades, países…)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )
                if (vm.contexts.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(vm.contexts, key = { it }) { ctx -> AssistChip(onClick = { vm.contextText = ctx }, label = { Text(ctx) }) }
                    }
                }

                // 2) Fotos e vídeos
                Text("Fotos e vídeos", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Os nomes abaixo (padrão nome+ft/vd+med+número) são os usados na exportação e se ajustam sozinhos " +
                        "quando você reordena, remove ou renomeia.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (vm.media.isNotEmpty()) {
                    val names = SignMediaNaming.names(vm.name, vm.media.map { SignMediaNaming.Item(it.type, SignMediaNaming.extensionOf(it.fileName)) })
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(vm.media.indices.toList(), key = { vm.media.getOrNull(it)?.id ?: it.toString() }) { index ->
                            val item = vm.media.getOrNull(index)
                            if (item != null) {
                                MediaCell(
                                    item = item, signId = vm.signId, label = names.getOrElse(index) { "" },
                                    onLeft = { vm.moveMedia(index, -1) }, onRight = { vm.moveMedia(index, 1) },
                                    onRemove = { vm.removeMedia(item) }
                                )
                            }
                        }
                    }
                } else {
                    Text("Nenhuma mídia. Sinais sem foto/vídeo não entram na prática.", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                    enabled = !vm.busy, modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (vm.busy) "Carregando…" else if (vm.media.isEmpty()) "Adicionar fotos ou vídeos" else "Adicionar mais fotos ou vídeos")
                }

                // 3) Tipo e componentes
                Text("Tipo de sinal", style = MaterialTheme.typography.titleMedium)
                TypeOption("Sinal simples", vm.type == SignType.SIMPLE) { vm.type = SignType.SIMPLE }
                TypeOption("Sinal composto", vm.type == SignType.COMPOUND) { vm.type = SignType.COMPOUND }
                if (vm.type == SignType.COMPOUND) {
                    Text("Componentes (na ordem de uso)", style = MaterialTheme.typography.titleMedium)
                    if (vm.components.isEmpty()) {
                        Text("Nenhum componente ainda (é preciso pelo menos um).", style = MaterialTheme.typography.bodySmall)
                    }
                    vm.components.forEachIndexed { index, id ->
                        val ref = vm.componentRefs[id]
                        Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${index + 1}.", modifier = Modifier.width(24.dp))
                                SignThumb(ref?.let { thumbOf(it) }, 44.dp)
                                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                                    Text(ref?.name ?: "(sinal removido)", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        ref?.let { it.folderName + (it.firstMeaning?.let { m -> " · $m" } ?: "") } ?: "Remova da lista",
                                        style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(onClick = { vm.moveComponent(index, -1) }, enabled = index > 0) { Text("↑") }
                                TextButton(onClick = { vm.moveComponent(index, 1) }, enabled = index < vm.components.size - 1) { Text("↓") }
                                TextButton(onClick = { vm.removeComponent(index) }) { Text("×") }
                            }
                        }
                    }
                    OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Adicionar componentes (de qualquer pasta)")
                    }
                }

                // 4) Significados
                Text("Significados", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Um sinal pode ter vários significados; cada um com definição, exemplos e classificações gramaticais próprias.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                vm.meanings.forEachIndexed { index, m ->
                    MeaningCard(
                        index = index, count = vm.meanings.size, meaning = m,
                        onChange = { vm.updateMeaning(index, it) }, onRemove = { vm.removeMeaning(index) },
                        onMove = { vm.moveMeaning(index, it) }
                    )
                }
                OutlinedButton(onClick = { vm.addMeaning() }, modifier = Modifier.fillMaxWidth()) { Text("Adicionar significado") }

                // 4b) Ajuda do chat (opcional): o app só copia e lê texto da área de transferência.
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Ajuda do chat (opcional)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Copie o pedido, cole no chat que preferir, copie a resposta e volte para adicioná-la. " +
                                "Nada é enviado automaticamente e nada muda antes de você confirmar a prévia.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(vm.chatPromptText()))
                                scope.launch { snackbar.showSnackbar("Copiado. Cole no chat que preferir.") }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Perguntar ao chat") }
                        OutlinedButton(
                            onClick = { vm.previewChatText(clipboard.getText()?.text) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Adicionar resposta do chat") }
                    }
                }

                // 5) Observações
                OutlinedTextField(
                    value = vm.notes, onValueChange = { vm.notes = it }, label = { Text("Observações pessoais sobre o sinal") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp)
                )
            }
        }
    }

    if (showPicker) {
        ComponentPicker(vm = vm, onDismiss = { showPicker = false })
    }
    vm.chatPreview?.let { preview ->
        ChatPreviewDialog(preview, onConfirm = { vm.applyChatPreview() }, onDismiss = { vm.dismissChatPreview() })
    }
}

@Composable
private fun ChatPreviewDialog(preview: ChatResult, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Campos reconhecidos") },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Só aparecem os campos que o app entendeu. Os significados serão acrescentados aos que você já tem.",
                    style = MaterialTheme.typography.bodySmall
                )
                preview.meanings.forEachIndexed { i, m ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Significado ${i + 1}: " + m.title.ifBlank { "(sem nome curto)" }, fontWeight = FontWeight.SemiBold)
                            if (m.definition.isNotBlank()) Text("Definição: " + m.definition, style = MaterialTheme.typography.bodySmall)
                            if (m.examples.isNotEmpty()) Text("Exemplos: " + m.examples.joinToString(" | "), style = MaterialTheme.typography.bodySmall)
                            if (m.classCodes.isNotEmpty()) {
                                Text("Classes: " + m.classCodes.joinToString(", ") { SignClass.label(it) }, style = MaterialTheme.typography.bodySmall)
                            }
                            if (m.notes.isNotBlank()) Text("Observações: " + m.notes, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (preview.generalNotes.isNotBlank()) {
                    Text("Observações gerais: " + preview.generalNotes, style = MaterialTheme.typography.bodySmall)
                }
                preview.warnings.forEach { w ->
                    Text("Aviso: $w", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Aplicar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun TypeOption(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onSelect), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun MediaCell(
    item: DraftSignMedia,
    signId: String,
    label: String,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    onRemove: () -> Unit
) {
    val asEntity = remember(item.id) { SignMediaEntity(item.id, signId, item.type, item.fileName, item.originalName, 0, 0L) }
    Column(Modifier.width(100.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(100.dp)) {
            SignThumb(asEntity, 100.dp)
            Box(
                Modifier.align(Alignment.TopEnd).padding(4.dp).size(26.dp)
                    .background(Color(0xCC000000), RoundedCornerShape(13.dp)).clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) { Text("×", color = Color.White, fontSize = 18.sp) }
        }
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row {
            TextButton(onClick = onLeft) { Text("‹") }
            TextButton(onClick = onRight) { Text("›") }
        }
    }
}

@Composable
private fun MeaningCard(
    index: Int,
    count: Int,
    meaning: DraftMeaning,
    onChange: (DraftMeaning) -> Unit,
    onRemove: () -> Unit,
    onMove: (Int) -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Significado ${index + 1}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { onMove(-1) }, enabled = index > 0) { Text("↑") }
                TextButton(onClick = { onMove(1) }, enabled = index < count - 1) { Text("↓") }
                TextButton(onClick = onRemove) { Text("Remover") }
            }
            OutlinedTextField(
                value = meaning.title, onValueChange = { onChange(meaning.copy(title = it)) },
                label = { Text("Nome ou descrição curta") }, singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = meaning.definition, onValueChange = { onChange(meaning.copy(definition = it)) },
                label = { Text("Definição") }, modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = meaning.examples.joinToString("\n"),
                onValueChange = { onChange(meaning.copy(examples = it.split("\n"))) },
                label = { Text("Exemplos de frases (um por linha)") }, modifier = Modifier.fillMaxWidth()
            )
            Text("Classificação gramatical", style = MaterialTheme.typography.labelLarge)
            val all = SignClass.values().toList()
            val half = (all.size + 1) / 2
            Row(Modifier.fillMaxWidth()) {
                listOf(all.take(half), all.drop(half)).forEach { column ->
                    Column(Modifier.weight(1f)) {
                        column.forEach { c ->
                            val checked = c.code in meaning.classCodes
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    val updated = if (checked) meaning.classCodes - c.code else (meaning.classCodes + c.code).sorted()
                                    onChange(meaning.copy(classCodes = updated))
                                },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = checked, onCheckedChange = null)
                                Text(c.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp))
                            }
                        }
                    }
                }
            }
            OutlinedTextField(
                value = meaning.notes, onValueChange = { onChange(meaning.copy(notes = it)) },
                label = { Text("Observações deste significado") }, modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ComponentPicker(vm: SignEditViewModel, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(listOf<String>()) }
    val q = TextNorm.normalize(query)
    val list = remember(vm.candidates, q) {
        vm.candidates.filter { r ->
            q.isEmpty() || TextNorm.normalize(r.name).contains(q) || TextNorm.normalize(r.folderName).contains(q) ||
                TextNorm.normalize(r.firstMeaning.orEmpty()).contains(q)
        }.sortedBy { TextNorm.normalize(it.name) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Escolher componentes") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Busca fixa no topo; só a lista abaixo rola.
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, label = { Text("Pesquisar sinal") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Text("Selecionados: ${selected.size}", style = MaterialTheme.typography.labelSmall)
                Box(Modifier.fillMaxWidth().height(320.dp)) {
                    if (list.isEmpty()) {
                        Text(
                            if (vm.candidates.isEmpty()) "Ainda não há outros sinais cadastrados." else "Nenhum sinal encontrado.",
                            modifier = Modifier.align(Alignment.Center)
                        )
                    } else {
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(list, key = { it.id }) { ref ->
                                val already = ref.id in vm.components
                                val cycle = !already && vm.wouldCreateCycle(ref.id)
                                val enabled = !already && !cycle
                                Row(
                                    Modifier.fillMaxWidth().clickable(enabled = enabled) {
                                        selected = if (ref.id in selected) selected - ref.id else selected + ref.id
                                    }.padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = ref.id in selected || already, enabled = enabled,
                                        onCheckedChange = { selected = if (ref.id in selected) selected - ref.id else selected + ref.id }
                                    )
                                    SignThumb(thumbOf(ref), 40.dp)
                                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                        Text(ref.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            ref.folderName + (ref.firstMeaning?.let { " · $it" } ?: "") +
                                                (if (already) " · já é componente" else if (cycle) " · criaria um ciclo" else ""),
                                            style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.addComponents(selected); onDismiss() }, enabled = selected.isNotEmpty()) { Text("Adicionar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
