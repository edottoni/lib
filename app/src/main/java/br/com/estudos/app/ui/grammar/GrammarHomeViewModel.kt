package br.com.estudos.app.ui.grammar

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import br.com.estudos.app.data.GrammarImportPolicy
import br.com.estudos.app.data.GrammarImportPreview
import br.com.estudos.app.data.GrammarRepository
import br.com.estudos.app.data.ModeStats
import br.com.estudos.app.data.StudyRepository
import br.com.estudos.app.domain.grammar.GrammarTxt
import br.com.estudos.app.domain.txt.TxtKind
import br.com.estudos.app.domain.txt.TxtKinds
import br.com.estudos.app.files.FileTooLargeException
import br.com.estudos.app.files.TxtFileReader
import br.com.estudos.app.ui.BaseViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

data class GrammarHomeState(
    val loading: Boolean = true,
    val folderName: String = "",
    val stats: Map<String, ModeStats> = emptyMap()
)

class GrammarHomeViewModel(
    private val app: Application,
    private val repo: StudyRepository,
    private val grammar: GrammarRepository,
    private val folderId: String
) : BaseViewModel() {

    val state: StateFlow<GrammarHomeState> = combine(
        repo.observeFolder(folderId),
        grammar.observeModeStats(folderId)
    ) { folder, stats ->
        GrammarHomeState(false, folder?.name.orEmpty(), stats.associateBy { it.modeKey })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GrammarHomeState())

    private val _preview = MutableStateFlow<GrammarImportPreview?>(null)
    val preview: StateFlow<GrammarImportPreview?> = _preview
    private val _working = MutableStateFlow<String?>(null)
    val working: StateFlow<String?> = _working
    private val _report = MutableStateFlow<String?>(null)
    val report: StateFlow<String?> = _report

    var policy by mutableStateOf(GrammarImportPolicy.ADD_NEW)
    var replaceConfirmed by mutableStateOf(false)

    init {
        // Garante os dois modos (pastas criadas antes da migração ou por importação).
        launchSafely("Não foi possível preparar a pasta de gramática.") { grammar.modeId(folderId, "BASIC") }
    }

    fun dismissReport() {
        _report.value = null
    }

    /** `onlyMode` = null exporta a pasta inteira (os dois modos); senão só o modo dado. */
    fun exportTxt(uri: Uri, onlyMode: String?) {
        viewModelScope.launch {
            _working.value = "Exportando…"
            try {
                val text = grammar.exportTxt(folderId, onlyMode)
                withContext(Dispatchers.IO) {
                    val out = app.contentResolver.openOutputStream(uri, "w")
                        ?: throw IOException("Não foi possível gravar no local escolhido.")
                    out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
                toast("Gramática exportada em TXT.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("A exportação falhou: ${e.message ?: "erro desconhecido"}")
            } finally {
                _working.value = null
            }
        }
    }

    fun onTxtPicked(uri: Uri) {
        viewModelScope.launch {
            _working.value = "Lendo o arquivo…"
            try {
                val file = TxtFileReader.read(app, uri)
                val kind = TxtKinds.detect(file.text)
                if (kind != TxtKind.GRAMMAR) {
                    toast("Este arquivo é de ${TxtKinds.label(kind)}, não de gramática. Importe-o no lugar certo.")
                } else {
                    val parsed = withContext(Dispatchers.Default) { GrammarTxt.parse(file.text) }
                    policy = GrammarImportPolicy.ADD_NEW
                    replaceConfirmed = false
                    _preview.value = grammar.previewImport(folderId, parsed)
                }
            } catch (e: FileTooLargeException) {
                toast("O arquivo é grande demais (limite de 2 MB).")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("Não foi possível ler o arquivo selecionado.")
            } finally {
                _working.value = null
            }
        }
    }

    fun cancelImport() {
        _preview.value = null
    }

    fun confirmImport() {
        val current = _preview.value ?: return
        if (current.file.fatal) return
        if (policy == GrammarImportPolicy.REPLACE && !replaceConfirmed) return
        _preview.value = null
        viewModelScope.launch {
            _working.value = "Importando…"
            try {
                val result = grammar.applyImport(folderId, current.file, policy)
                _report.value = result.message()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("A importação falhou e nada foi alterado.")
            } finally {
                _working.value = null
            }
        }
    }
}
