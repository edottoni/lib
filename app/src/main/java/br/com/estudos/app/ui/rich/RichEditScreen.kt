@file:OptIn(ExperimentalMaterial3Api::class)

package br.com.estudos.app.ui.rich

import android.app.Application
import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Button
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import br.com.estudos.app.data.GrammarRepository
import br.com.estudos.app.data.StudyRepository
import br.com.estudos.app.data.TheoryRepository
import br.com.estudos.app.domain.rich.RichCodec
import br.com.estudos.app.domain.rich.RichDoc
import br.com.estudos.app.ui.BaseViewModel
import br.com.estudos.app.ui.components.ConfirmDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** O que está sendo editado: um texto da Teoria, um texto do material da Gramática ou o material de apoio de um exercício. */
enum class RichTarget { THEORY, GRAMMAR, SUPPORT }

class RichEditViewModel(
    private val app: Application,
    private val repo: StudyRepository,
    private val theory: TheoryRepository,
    private val grammar: GrammarRepository,
    private val target: RichTarget,
    private val id: String?,
    /** THEORY: pasta (null = raiz). GRAMMAR: pasta fixa da gramática. SUPPORT: não usado. */
    private val folderId: String?,
    /** GRAMMAR: chave do modo (BASIC/SPACE). */
    private val modeKey: String?
) : BaseViewModel() {

    var loaded by mutableStateOf(false)
        private set
    var title by mutableStateOf("")
    var editor by mutableStateOf<RichEditorState?>(null)
        private set
    var saved by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    private var initialTitle = ""
    private var initialCode = ""

    val hasTitle: Boolean get() = target != RichTarget.SUPPORT

    val dirty: Boolean
        get() {
            val e = editor ?: return false
            return title != initialTitle || RichCodec.encode(e.doc) != initialCode
        }

    init {
        launchSafely("Não foi possível abrir o texto.") {
            var code = ""
            when (target) {
                RichTarget.THEORY -> {
                    val block = id?.let { theory.getBlock(it) }
                    title = block?.title.orEmpty()
                    code = block?.content.orEmpty()
                }
                RichTarget.GRAMMAR -> {
                    val material = id?.let { grammar.getMaterial(it) }
                    title = material?.title.orEmpty()
                    code = material?.content.orEmpty()
                }
                RichTarget.SUPPORT -> {
                    code = id?.let { repo.getExercise(it)?.supportText }.orEmpty()
                }
            }
            val doc = RichCodec.parseStored(code)
            editor = RichEditorState(doc)
            initialTitle = title
            initialCode = RichCodec.encode(doc)
            loaded = true
        }
    }

    fun save() {
        val e = editor ?: return
        if (busy) return
        val doc: RichDoc = e.doc
        if (target != RichTarget.SUPPORT && title.isBlank() && doc.text.isBlank()) {
            toast("Digite um título ou um texto.")
            return
        }
        val code = if (doc.text.isBlank()) "" else RichCodec.encode(doc)
        viewModelScope.launch {
            busy = true
            try {
                when (target) {
                    RichTarget.THEORY -> theory.saveText(folderId, id, title, code)
                    RichTarget.GRAMMAR -> {
                        val modeId = grammar.modeId(folderId.orEmpty(), modeKey ?: "BASIC")
                            ?: throw IllegalStateException("Modo da gramática não encontrado.")
                        grammar.saveMaterial(modeId, id, "TEXT", title, code, "")
                    }
                    RichTarget.SUPPORT -> repo.setSupportText(id.orEmpty(), code)
                }
                saved = true
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                toast("Não foi possível salvar o texto.")
            } finally {
                busy = false
            }
        }
    }
}

@Composable
fun RichEditScreen(vm: RichEditViewModel, heading: String, onBack: () -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(vm.saved) { if (vm.saved) onBack() }
    var preview by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    val leave = { if (vm.dirty && !vm.saved) confirmDiscard = true else onBack() }
    BackHandler(enabled = vm.dirty && !vm.saved) { confirmDiscard = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(heading) },
                navigationIcon = {
                    IconButton(onClick = { leave() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar") }
                },
                actions = { TextButton(onClick = { vm.save() }, enabled = vm.loaded && !vm.busy) { Text("Salvar") } }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        val editor = vm.editor
        if (!vm.loaded || editor == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            Column(
                Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (vm.hasTitle) {
                    OutlinedTextField(
                        value = vm.title, onValueChange = { vm.title = it }, label = { Text("Título") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!preview) {
                        Button(onClick = { preview = false }) { Text("Editar") }
                        OutlinedButton(onClick = { preview = true }) { Text("Prévia") }
                    } else {
                        OutlinedButton(onClick = { preview = false }) { Text("Editar") }
                        Button(onClick = { preview = true }) { Text("Prévia") }
                    }
                }
                if (preview) {
                    if (vm.hasTitle && vm.title.isNotBlank()) Text(vm.title, style = MaterialTheme.typography.headlineSmall)
                    RichTextView(RichCodec.encode(editor.doc), Modifier.fillMaxWidth())
                } else {
                    RichEditor(editor, Modifier.fillMaxWidth())
                }
            }
        }
    }

    if (confirmDiscard) {
        ConfirmDialog(
            title = "Descartar alterações?",
            text = "O que você escreveu ainda não foi salvo e será perdido.",
            confirmLabel = "Descartar",
            onConfirm = { confirmDiscard = false; onBack() },
            onDismiss = { confirmDiscard = false }
        )
    }
}
