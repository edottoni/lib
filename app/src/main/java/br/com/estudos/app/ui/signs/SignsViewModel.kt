package br.com.estudos.app.ui.signs

import android.app.Application
import android.net.Uri
import androidx.lifecycle.viewModelScope
import br.com.estudos.app.data.ImportAction
import br.com.estudos.app.data.ImportDecision
import br.com.estudos.app.data.SignEntity
import br.com.estudos.app.data.SignImportPreview
import br.com.estudos.app.data.SignMediaEntity
import br.com.estudos.app.data.SignMeaningEntity
import br.com.estudos.app.data.SignRef
import br.com.estudos.app.data.SignRepository
import br.com.estudos.app.data.StudyRepository
import br.com.estudos.app.data.plural
import br.com.estudos.app.domain.signs.SignCategories
import br.com.estudos.app.domain.signs.SignFilter
import br.com.estudos.app.domain.signs.SignOrganization
import br.com.estudos.app.domain.signs.SignRules
import br.com.estudos.app.domain.signs.SignsTxt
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

data class SignRow(
    val sign: SignEntity,
    val media: List<SignMediaEntity>,
    val meanings: List<SignMeaningEntity>,
    /** 0..1: acertos de primeira nos últimos 30 dias / 10. */
    val level: Float,
    val stale: Boolean
)

data class SignsUiState(
    val loading: Boolean = true,
    val folderName: String = "",
    val organization: SignOrganization = SignOrganization.ALPHA,
    val rows: List<SignRow> = emptyList()
)

/** Pedido de exclusão: mostra quem usa o sinal em composições antes de confirmar. */
data class SignDeleteRequest(val sign: SignEntity, val dependents: List<SignRef>)

data class SignImportState(
    val fileName: String,
    val preview: SignImportPreview,
    /** Ação escolhida por posição na lista de itens. */
    val actions: Map<Int, ImportAction>
) {
    val replaceCount: Int get() = actions.entries.count { (i, a) -> a == ImportAction.REPLACE && !preview.items[i].record.rejected }
}

class SignsViewModel(
    private val app: Application,
    private val repo: StudyRepository,
    private val signs: SignRepository,
    private val folderId: String
) : BaseViewModel() {

    val state: StateFlow<SignsUiState> = combine(
        repo.observeFolder(folderId),
        signs.observeSigns(folderId),
        signs.observeMedia(folderId),
        signs.observeMeanings(folderId),
        signs.observePracticeCounts(folderId)
    ) { folder, list, media, meanings, counts ->
        val mediaBySign = media.groupBy { it.signId }
        val meaningsBySign = meanings.groupBy { it.signId }
        val correctBySign = counts.associate { it.signId to it.count }
        val now = System.currentTimeMillis()
        SignsUiState(
            loading = false,
            folderName = folder?.name.orEmpty(),
            organization = SignOrganization.from(folder?.signOrganization ?: "ALPHA"),
            rows = list.map { sign ->
                SignRow(
                    sign = sign,
                    media = mediaBySign[sign.id].orEmpty(),
                    meanings = meaningsBySign[sign.id].orEmpty().sortedBy { it.position },
                    level = SignRules.level(correctBySign[sign.id] ?: 0),
                    stale = SignCategories.isStale(sign, now)
                )
            }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SignsUiState())

    private val _filter = MutableStateFlow(SignFilter())
    val filter: StateFlow<SignFilter> = _filter

    fun setFilter(filter: SignFilter) {
        _filter.value = filter
    }

    private val _pendingDelete = MutableStateFlow<SignDeleteRequest?>(null)
    val pendingDelete: StateFlow<SignDeleteRequest?> = _pendingDelete

    private val _importState = MutableStateFlow<SignImportState?>(null)
    val importState: StateFlow<SignImportState?> = _importState

    private val _working = MutableStateFlow<String?>(null)
    val working: StateFlow<String?> = _working

    private val _report = MutableStateFlow<String?>(null)
    val report: StateFlow<String?> = _report

    fun dismissReport() {
        _report.value = null
    }

    fun setOrganization(organization: SignOrganization) =
        launchSafely("Não foi possível mudar a organização.") { signs.setOrganization(folderId, organization.name) }

    fun toggleLearned(sign: SignEntity) =
        launchSafely("Não foi possível atualizar o sinal.") { signs.setLearned(sign.id, !sign.learned) }

    // ---- exclusão (avisa os compostos que usam o sinal)
    fun requestDelete(sign: SignEntity) = launchSafely("Não foi possível preparar a exclusão.") {
        _pendingDelete.value = SignDeleteRequest(sign, signs.dependentsOf(sign.id))
    }

    fun cancelDelete() {
        _pendingDelete.value = null
    }

    fun confirmDelete() {
        val request = _pendingDelete.value ?: return
        _pendingDelete.value = null
        launchSafely("Não foi possível excluir o sinal.") {
            signs.deleteSign(request.sign.id)
            toast("Sinal excluído.")
        }
    }

    // ---- exportar TXT desta pasta
    fun exportTxt(uri: Uri) {
        viewModelScope.launch {
            _working.value = "Exportando sinais…"
            try {
                val exported = signs.exportFolders(listOf(folderId), state.value.folderName)
                withContext(Dispatchers.IO) {
                    val out = app.contentResolver.openOutputStream(uri, "w")
                        ?: throw IOException("Não foi possível gravar no local escolhido.")
                    out.use { it.write(exported.text.toByteArray(Charsets.UTF_8)) }
                }
                toast(
                    "Exportado: ${plural(exported.count, "sinal", "sinais")} em TXT. " +
                        "As fotos e vídeos vão no ZIP (exportar o curso)."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("A exportação falhou: ${e.message ?: "erro desconhecido"}")
            } finally {
                _working.value = null
            }
        }
    }

    // ---- importar TXT para esta pasta
    fun onTxtPicked(uri: Uri) {
        viewModelScope.launch {
            _working.value = "Lendo o arquivo…"
            try {
                val file = TxtFileReader.read(app, uri)
                val kind = TxtKinds.detect(file.text)
                if (kind != TxtKind.SIGNS) {
                    toast("Este arquivo é de ${TxtKinds.label(kind)}, não de sinais. Importe-o no lugar certo.")
                } else {
                    val parsed = withContext(Dispatchers.Default) { SignsTxt.parse(file.text) }
                    val preview = signs.previewImport(folderId, parsed)
                    val actions = preview.items.mapIndexed { i, item -> i to item.defaultAction }.toMap()
                    _importState.value = SignImportState(file.displayName.orEmpty(), preview, actions)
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

    fun setImportAction(index: Int, action: ImportAction) {
        val current = _importState.value ?: return
        _importState.value = current.copy(actions = current.actions + (index to action))
    }

    /** Aplica a mesma ação a todos os duplicados (por identificador ou por nome). */
    fun setActionForDuplicates(action: ImportAction) {
        val current = _importState.value ?: return
        val updated = current.actions.toMutableMap()
        current.preview.items.forEachIndexed { i, item ->
            if (item.duplicateById != null || item.duplicateByName != null) updated[i] = action
        }
        _importState.value = current.copy(actions = updated)
    }

    fun cancelImport() {
        _importState.value = null
    }

    fun confirmImport() {
        val current = _importState.value ?: return
        _importState.value = null
        viewModelScope.launch {
            _working.value = "Importando sinais…"
            try {
                val decisions = current.preview.items.mapIndexedNotNull { i, item ->
                    if (item.record.rejected) return@mapIndexedNotNull null
                    var action = current.actions[i] ?: item.defaultAction
                    val existing = item.duplicateById?.id ?: item.duplicateByName?.id
                    if (existing == null && action != ImportAction.NEW) action = ImportAction.NEW
                    ImportDecision(item.record, action, if (action == ImportAction.NEW) null else existing, emptyList())
                }
                val result = signs.importDecisions(folderId, decisions)
                var message = result.message()
                if (result.warnings.isNotEmpty()) {
                    message += "\n\nAvisos:\n" + result.warnings.take(15).joinToString("\n") { "• $it" }
                }
                _report.value = message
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
