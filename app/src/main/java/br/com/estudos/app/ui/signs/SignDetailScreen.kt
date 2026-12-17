@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.estudos.app.ui.signs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import br.com.estudos.app.data.SignMediaEntity
import br.com.estudos.app.data.SignRef
import br.com.estudos.app.domain.signs.ClassCodes
import br.com.estudos.app.domain.signs.SignClass
import br.com.estudos.app.domain.signs.SignMediaNaming
import br.com.estudos.app.domain.signs.SignType

@Composable
fun SignDetailScreen(
    vm: SignDetailViewModel,
    onBack: () -> Unit,
    onEdit: (folderId: String, signId: String) -> Unit,
    onOpenSign: (String) -> Unit
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    val sign = state.sign

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(sign?.name ?: "Sinal", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar") }
                },
                actions = {
                    if (sign != null) {
                        TextButton(onClick = { vm.toggleFavorite() }) { Text(if (sign.favorite) "★ Favorito" else "☆ Favoritar") }
                        TextButton(onClick = { onEdit(sign.folderId, sign.id) }) { Text("Editar") }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (sign == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { Text("Sinal não encontrado.") }
        } else {
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (state.media.isNotEmpty()) {
                    SignMediaPager(state.media, Modifier.align(Alignment.CenterHorizontally))
                    val names = SignMediaNaming.names(sign.name, state.media.map { SignMediaNaming.Item(it.type, SignMediaNaming.extensionOf(it.fileName)) })
                    Text(
                        "Arquivos (nomes de exportação): " + names.joinToString(", "),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text("Este sinal ainda não tem fotos nem vídeos.", style = MaterialTheme.typography.bodyMedium)
                }
                Text(sign.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    listOfNotNull(
                        SignType.from(sign.type).label,
                        if (sign.learned) "Aprendido" else "Ainda não aprendido",
                        sign.contextText.trim().ifEmpty { null }
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedButton(onClick = { vm.toggleLearned() }) {
                    Text(if (sign.learned) "Marcar como não aprendido" else "Marcar como aprendido")
                }

                if (SignType.from(sign.type) == SignType.COMPOUND) {
                    Text("Composição (na ordem de uso)", style = MaterialTheme.typography.titleMedium)
                    Text("Toque em um componente para ver a mídia dele; só um toca por vez.", style = MaterialTheme.typography.bodySmall)
                    state.components.forEachIndexed { index, ref -> ComponentRow(index, ref, vm.selectedComponent == ref.id, { vm.selectComponent(ref.id) }, { onOpenSign(ref.id) }) }
                    if (state.missingComponents > 0) {
                        Text(
                            "${state.missingComponents} componente(s) não existe(m) mais. Edite o sinal para ajustar a composição.",
                            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (vm.selectedComponent != null && vm.selectedMedia.isNotEmpty()) {
                        SignMediaPager(vm.selectedMedia, Modifier.align(Alignment.CenterHorizontally))
                    }
                }

                if (state.meanings.isNotEmpty()) Text("Significados", style = MaterialTheme.typography.titleMedium)
                state.meanings.forEachIndexed { index, m ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(m.title.ifBlank { "Significado ${index + 1}" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            val classes = ClassCodes.of(m)
                            if (classes.isNotEmpty()) {
                                Text(classes.joinToString(" · ") { SignClass.label(it) }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            if (m.definition.isNotBlank()) Text(m.definition, style = MaterialTheme.typography.bodyMedium)
                            m.examples.filter { it.isNotBlank() }.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                            if (m.notes.isNotBlank()) {
                                Text("Obs.: ${m.notes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                if (sign.notes.isNotBlank()) {
                    Text("Observações", style = MaterialTheme.typography.titleMedium)
                    Text(sign.notes, style = MaterialTheme.typography.bodyMedium)
                }
                if (state.usedIn.isNotEmpty()) {
                    Text("Usado em sinais compostos", style = MaterialTheme.typography.titleMedium)
                    state.usedIn.forEach { ref ->
                        Text(
                            "• ${ref.name} (${ref.folderName})",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.clickable { onOpenSign(ref.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ComponentRow(index: Int, ref: SignRef, selected: Boolean, onSelect: () -> Unit, onOpen: () -> Unit) {
    val thumb = if (ref.thumbFile == null || ref.thumbType == null) null
    else SignMediaEntity("thumb-" + ref.id, ref.id, ref.thumbType, ref.thumbFile, ref.thumbFile, 0, 0L)
    Card(Modifier.fillMaxWidth().clickable(onClick = onSelect)) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${index + 1}.", modifier = Modifier.padding(end = 8.dp))
            SignThumb(thumb, 48.dp)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(ref.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    ref.folderName + (ref.firstMeaning?.let { " · $it" } ?: "") + if (selected) " · mostrando" else "",
                    style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(onClick = onOpen) { Text("Abrir") }
        }
    }
}
