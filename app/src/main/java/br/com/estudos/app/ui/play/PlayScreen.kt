@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.estudos.app.ui.play

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.estudos.app.ui.components.MediaGallery

private val Green = Color(0xFF2E7D32)
private val Red = Color(0xFFC62828)

@Composable
fun PlayScreen(vm: PlayViewModel, onBack: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(s.exerciseName.ifBlank { "Exercício" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (s.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else if (s.missing) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        "Este exercício não tem questões para praticar.",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    TextButton(onClick = onBack) { Text("Voltar") }
                }
            } else {
                SegmentedProgress(
                    results = s.results,
                    currentIndex = if (s.finished) -1 else s.index,
                    modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 4.dp)
                )
                if (s.finished) {
                    ResultView(s, vm, onBack)
                } else {
                    QuestionView(s, vm)
                }
            }
        }
    }
}

/** Uma divisão por questão: cinza = pendente, verde = acertou, vermelho = errou. */
@Composable
private fun SegmentedProgress(results: List<Boolean?>, currentIndex: Int, modifier: Modifier = Modifier) {
    val pending = MaterialTheme.colorScheme.surfaceVariant
    val current = MaterialTheme.colorScheme.outline
    val gap = if (results.size > 60) 1.dp else 3.dp
    Row(
        modifier = modifier.fillMaxWidth().height(12.dp),
        horizontalArrangement = Arrangement.spacedBy(gap)
    ) {
        results.forEachIndexed { i, r ->
            val color = when (r) {
                true -> Green
                false -> Red
                null -> if (i == currentIndex) current else pending
            }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(color)
            )
        }
    }
}

private enum class OptionState { NEUTRAL, CORRECT, WRONG, DIM }

@Composable
private fun OptionRow(text: String, state: OptionState, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val background = when (state) {
        OptionState.CORRECT -> Green
        OptionState.WRONG -> Red
        else -> MaterialTheme.colorScheme.surface
    }
    val textColor = when (state) {
        OptionState.CORRECT, OptionState.WRONG -> Color.White
        OptionState.DIM -> MaterialTheme.colorScheme.onSurfaceVariant
        OptionState.NEUTRAL -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when (state) {
        OptionState.CORRECT -> Green
        OptionState.WRONG -> Red
        else -> MaterialTheme.colorScheme.outline
    }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(16.dp)
    ) {
        Text(text, color = textColor, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun QuestionView(s: PlayState, vm: PlayViewModel) {
    val item = s.current ?: return
    val answered = s.selected != null
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Questão ${s.index + 1} de ${s.items.size}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        MediaGallery(item.media)
        Text(item.question.text, style = MaterialTheme.typography.titleLarge)

        item.options.forEachIndexed { i, option ->
            val state = when {
                !answered -> OptionState.NEUTRAL
                option.correct -> OptionState.CORRECT
                i == s.selected -> OptionState.WRONG
                else -> OptionState.DIM
            }
            OptionRow(option.text, state, enabled = !answered) { vm.answer(i) }
        }

        val hints = item.question.hints
        hints.take(s.hintsShown).forEachIndexed { i, hint ->
            Text("Dica ${i + 1}: $hint", style = MaterialTheme.typography.bodyMedium)
        }
        if (!answered && s.hintsShown < hints.size) {
            TextButton(onClick = { vm.showHint() }) {
                Text("Mostrar dica (${s.hintsShown + 1} de ${hints.size})")
            }
        }

        if (answered) {
            val correct = s.results.getOrNull(s.index) == true
            Text(
                if (correct) "Correto!" else "Errado. A alternativa correta está em verde.",
                style = MaterialTheme.typography.titleMedium,
                color = if (correct) Green else Red
            )
            Button(onClick = { vm.next() }, modifier = Modifier.fillMaxWidth()) {
                Text(if (s.index + 1 < s.items.size) "Próxima questão" else "Ver resultado")
            }
        }
    }
}

@Composable
private fun ResultView(s: PlayState, vm: PlayViewModel, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Resultado", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Você acertou ${s.correctCount} de ${s.items.size}",
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            if (s.wrongCount == 0) "Parabéns, nenhuma questão errada!" else "${s.wrongCount} questão(ões) errada(s).",
            style = MaterialTheme.typography.bodyLarge,
            color = if (s.wrongCount == 0) Green else Red
        )
        Button(onClick = { vm.redoAll() }, modifier = Modifier.fillMaxWidth()) {
            Text("Refazer todos os exercícios")
        }
        OutlinedButton(
            onClick = { vm.redoWrong() },
            enabled = s.wrongCount > 0,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Refazer só os que errei (${s.wrongCount})") }
        TextButton(onClick = onBack) { Text("Voltar ao exercício") }
    }
}
