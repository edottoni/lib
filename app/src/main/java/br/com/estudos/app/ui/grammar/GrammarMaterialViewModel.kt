package br.com.estudos.app.ui.grammar

import android.app.Application
import android.net.Uri
import androidx.lifecycle.viewModelScope
import br.com.estudos.app.data.GrammarMaterialEntity
import br.com.estudos.app.data.GrammarRepository
import br.com.estudos.app.data.YouTubeService
import br.com.estudos.app.domain.video.YouTubeUrl
import br.com.estudos.app.files.ThumbStore
import br.com.estudos.app.ui.BaseViewModel
import br.com.estudos.app.ui.video.VideoDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class GrammarMaterialViewModel(
    private val app: Application,
    private val grammar: GrammarRepository,
    private val folderId: String,
    private val modeKey: String
) : BaseViewModel() {
    private val _materials = MutableStateFlow<List<GrammarMaterialEntity>?>(null)
    val materials: StateFlow<List<GrammarMaterialEntity>?> = _materials
    private var modeId: String? = null

    init {
        viewModelScope.launch {
            try {
                val id = grammar.modeId(folderId, modeKey)
                modeId = id
                if (id != null) grammar.observeMaterials(id).collect { _materials.value = it }
                else _materials.value = emptyList()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _materials.value = emptyList()
                toast("Não foi possível carregar o material.")
            }
        }
    }

    fun addVideo(draft: VideoDraft) {
        val mode = modeId ?: return
        launchSafely("Não foi possível adicionar o vídeo.") {
            grammar.saveVideoMaterial(mode, null, draft.ref, draft.title, draft.manual, draft.thumbFile)
            toast("Vídeo adicionado" + if (draft.thumbFile != null) " e salvo no aparelho." else ".")
        }
    }

    fun renameVideo(m: GrammarMaterialEntity, title: String) {
        val mode = modeId ?: return
        val ref = YouTubeUrl.parse(m.url) ?: return toast("Link do vídeo inválido.")
        launchSafely("Não foi possível salvar o título.") {
            grammar.saveVideoMaterial(mode, m.id, ref, title, title.isNotBlank(), null)
        }
    }

    fun replaceThumb(m: GrammarMaterialEntity, uri: Uri) {
        val mode = modeId ?: return
        val ref = YouTubeUrl.parse(m.url) ?: return toast("Link do vídeo inválido.")
        viewModelScope.launch {
            val name = ThumbStore.saveFromUri(app, uri)
            if (name == null) {
                toast("Não foi possível usar essa imagem.")
            } else {
                try {
                    grammar.saveVideoMaterial(mode, m.id, ref, m.title, m.titleManual, name)
                    toast("Miniatura trocada.")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    toast("Não foi possível salvar a miniatura.")
                }
            }
        }
    }

    fun refetchThumb(m: GrammarMaterialEntity) {
        val mode = modeId ?: return
        val ref = YouTubeUrl.parse(m.url) ?: return toast("Link do vídeo inválido.")
        viewModelScope.launch {
            val fetch = YouTubeService(app).fetch(ref)
            if (fetch.thumbFile == null) {
                toast(fetch.problem ?: "Não foi possível buscar a miniatura.")
            } else {
                val title = if (m.titleManual) m.title else (fetch.fetchedTitle ?: m.title)
                grammar.saveVideoMaterial(mode, m.id, ref, title, m.titleManual, fetch.thumbFile)
                toast("Miniatura salva no aparelho.")
            }
        }
    }

    fun toggleFavorite(m: GrammarMaterialEntity) =
        launchSafely("Não foi possível favoritar.") { grammar.setMaterialFavorite(m.id, !m.favorite) }

    fun delete(id: String) = launchSafely("Não foi possível excluir o bloco.") {
        grammar.deleteMaterial(id)
        toast("Bloco excluído.")
    }

    fun move(id: String, delta: Int) = launchSafely("Não foi possível reordenar.") {
        val mode = modeId ?: return@launchSafely
        grammar.moveMaterial(mode, id, delta)
    }
}
