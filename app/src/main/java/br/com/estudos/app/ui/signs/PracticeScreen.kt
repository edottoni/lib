@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.estudos.app.ui.signs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.estudos.app.data.SignEntity
import br.com.estudos.app.domain.signs.PracticeMode
import br.com.estudos.app.domain.signs.PracticePlanner
import br.com.estudos.app.domain.signs.PracticeQuestion
import br.com.estudos.app.domain.signs.SignType
import kotlin.math.roundToInt

@Composable
fun PracticeScreen(vm: PracticeViewModel, onBack: () -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Praticar sinais", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (vm.loading) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                when (vm.phase) {
                    PracticePhase.SETUP -> SetupView(vm)
                    PracticePhase.SESSION -> SessionView(vm)
                    PracticePhase.DONE -> DoneView(vm, onBack)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ configuração

@Composable
private fun SetupView(vm: PracticeViewModel) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(vm.folderName, style = MaterialTheme.typography.titleMedium)
        Text(
            "Escolha quantos sinais de cada grupo entram nesta prática (máximo de 50 por grupo).",
            style = MaterialTheme.typography.bodyMedium
        )
        CountSlider("Já aprendi (só praticar)", vm.practiceAvailable, vm.wantPractice) { vm.wantPractice = it }
        CountSlider("Ainda não aprendi (aprender)", vm.newAvailable, vm.wantNew) { vm.wantNew = it }
        CountSlider("Não vejo há um tempo (6 meses sem praticar)", vm.staleAvailable, vm.wantStale) { vm.wantStale = it }

        Text("Modo de prática", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
        ModeOption("Sinal → nome (vejo o sinal e escolho o nome)", vm.mode == PracticeMode.SIGN_TO_NAME) {
            vm.mode = PracticeMode.SIGN_TO_NAME
        }
        ModeOption("Nome → sinal (vejo o nome e escolho o sinal)", vm.mode == PracticeMode.NAME_TO_SIGN) {
            vm.mode = PracticeMode.NAME_TO_SIGN
        }
        ModeOption("Mesclado", vm.mode == PracticeMode.MIXED) { vm.mode = PracticeMode.MIXED }

        if (vm.totalSigns < 2) {
            Text(
                "Cadastre pelo menos 2 sinais nesta pasta para poder praticar.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Button(
            onClick = { vm.start() },
            enabled = vm.canStart,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        ) {
            Text("Começar (${vm.wantPractice + vm.wantNew + vm.wantStale} sinais)")
        }
    }
}

@Composable
private fun CountSlider(title: String, available: Int, value: Int, onChange: (Int) -> Unit) {
    val max = PracticePlanner.maxFor(available)
    Column(Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(
            if (max == 0) "Nenhum sinal neste grupo" else "${value.coerceIn(0, max)} de $max (disponíveis: $available)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // Sem sinais no grupo: barra cinza e sem arrastar (enabled = false).
        Slider(
            value = value.coerceIn(0, max).toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = 0f..max.coerceAtLeast(1).toFloat(),
            steps = (max - 1).coerceAtLeast(0),
            enabled = max > 0
        )
    }
}

@Composable
private fun ModeOption(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onSelect), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

// ------------------------------------------------------------------ sessão

@Composable
private fun SessionView(vm: PracticeViewModel) {
    val question = vm.current ?: return
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Sinal ${vm.index + 1} de ${vm.questions.size}", style = MaterialTheme.typography.labelLarge)
        LevelBar(vm.index.toFloat() / vm.questions.size, Modifier.fillMaxWidth())

        if (vm.showIntro) {
            IntroView(vm, question)
        } else if (question.composite != null) {
            CompositePractice(vm, question)
        } else if (question.direction == PracticeMode.SIGN_TO_NAME) {
            SignToName(vm, question)
        } else {
            NameToSign(vm, question)
        }
    }
}

@Composable
private fun ColumnScope.IntroView(vm: PracticeViewModel, question: PracticeQuestion) {
    val sign = question.sign
    Text("Sinal novo", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    SignMediaPager(vm.mediaBySign[sign.id].orEmpty(), Modifier.align(Alignment.CenterHorizontally))
    Text(sign.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Text(
        listOfNotNull(
            SignType.from(sign.type).label,
            sign.contextText.trim().ifEmpty { null }
        ).joinToString(" · "),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text("Observe o sinal e depois responda à pergunta.", style = MaterialTheme.typography.bodyMedium)
    Button(onClick = { vm.continueFromIntro() }, modifier = Modifier.fillMaxWidth()) { Text("Continuar") }
}

/** Sinal composto: mídia em cima e 4 combinações de componentes; só uma está certa. */
@Composable
private fun ColumnScope.CompositePractice(vm: PracticeViewModel, question: PracticeQuestion) {
    val composite = question.composite ?: return
    SignMediaPager(vm.mediaBySign[question.sign.id].orEmpty(), Modifier.align(Alignment.CenterHorizontally))
    Text("Este é um sinal composto. Quais sinais o formam, nesta ordem?", style = MaterialTheme.typography.titleMedium)
    composite.options.forEachIndexed { i, ids ->
        OutlinedButton(
            onClick = { vm.chooseComposite(i) },
            enabled = "c$i" !in vm.wrongIds,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(ids.joinToString(" + ") { vm.labelOf(it) }, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Sinal > nome: mídia em cima e 4 nomes embaixo; o errado fica cinza e o certo avança. */
@Composable
private fun ColumnScope.SignToName(vm: PracticeViewModel, question: PracticeQuestion) {
    SignMediaPager(vm.mediaBySign[question.sign.id].orEmpty(), Modifier.align(Alignment.CenterHorizontally))
    Text("Qual é o nome deste sinal?", style = MaterialTheme.typography.titleMedium)
    question.options.forEach { option ->
        OutlinedButton(
            onClick = { vm.choose(option) },
            enabled = option.id !in vm.wrongIds,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(option.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Nome > sinal: nome em cima e a mídia de 4 sinais embaixo (2 por linha). */
@Composable
private fun NameToSign(vm: PracticeViewModel, question: PracticeQuestion) {
    Text("Qual é o sinal de:", style = MaterialTheme.typography.titleMedium)
    Text(question.sign.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    question.options.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { option ->
                SignTile(vm, option, Modifier.weight(1f))
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun SignTile(vm: PracticeViewModel, option: SignEntity, modifier: Modifier) {
    val wrong = option.id in vm.wrongIds
    val first = vm.mediaBySign[option.id].orEmpty().firstOrNull()
    Card(modifier.aspectRatio(1f).alpha(if (wrong) 0.3f else 1f)) {
        Box(Modifier.fillMaxSize()) {
            if (first != null) {
                SignMediaContent(first, Modifier.fillMaxSize().clip(MaterialTheme.shapes.medium))
            }
            // Camada de toque por cima da mídia (o vídeo não captura o toque).
            Box(Modifier.fillMaxSize().clickable(enabled = !wrong) { vm.choose(option) })
            if (wrong) {
                Text("✕", modifier = Modifier.align(Alignment.Center), style = MaterialTheme.typography.headlineMedium)
            }
        }
    }
}

// ------------------------------------------------------------------ fim

@Composable
private fun DoneView(vm: PracticeViewModel, onBack: () -> Unit) {
    val total = vm.questions.size
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Prática concluída!", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Você acertou $total de $total sinais; ${vm.firstTryCorrect} de primeira.",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        if (vm.learnedNow > 0) {
            Text(
                "${if (vm.learnedNow == 1) "1 sinal passou" else "${vm.learnedNow} sinais passaram"} a contar como aprendido(s).",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        }
        Button(onClick = { vm.backToSetup() }, modifier = Modifier.fillMaxWidth()) { Text("Praticar novamente") }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Voltar") }
    }
}
