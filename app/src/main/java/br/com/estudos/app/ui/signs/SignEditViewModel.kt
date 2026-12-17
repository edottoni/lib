package br.com.estudos.app.ui.signs

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import br.com.estudos.app.data.DraftMeaning
import br.com.estudos.app.data.DraftSignMedia
import br.com.estudos.app.data.SignRef
import br.com.estudos.app.data.SignRepository
import br.com.estudos.app.data.SignValidationException
import br.com.estudos.app.domain.signs.ChatAnswerParser
import br.com.estudos.app.domain.signs.ChatPrompt
import br.com.estudos.app.domain.signs.ChatResult
import br.com.estudos.app.domain.signs.ClassCodes
import br.com.estudos.app.domain.signs.SignGraph
import br.com.estudos.app.domain.signs.SignType
import br.com.estudos.app.domain.signs.TextNorm
import br.com.estudos.app.files.MediaFiles
import br.com.estudos.app.ui.BaseViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Estado do cadastro/edição de um sinal. Fotos e vídeos escolhidos são copiados na hora para o
 * armazenamento do app; se o usuário sair sem salvar, os arquivos novos são apagados.
 * Tudo o que foi digitado fica preservado quando uma validação falha.
 */
class SignEditViewModel(
    private val app: Application,
    private val signs: SignRepository,
    private val folderId: String,
    existingId: String?
) : BaseViewModel() {

    val signId: String = existingId ?: UUID.randomUUID().toString()
    private val isNew: Boolean = existingId == null

    var loaded by mutableStateOf(isNew)
        private set
    var name by mutableStateOf("")
    var contextText by mutableStateOf("")
    var notes by mutableStateOf("")
    var type by mutableStateOf(SignType.SIMPLE)
    var busy by mutableStateOf(false)
        private set
    var saved by mutableStateOf(false)
        private set
    var contexts by mutableStateOf<List<String>>(emptyList())
        private set

    /** Todos os sinais do banco (menos este) que podem ser componentes, de qualquer pasta. */
    var candidates by mutableStateOf<List<SignRef>>(emptyList())
        private set
    private var graph: Map<String, List<String>> = emptyMap()

    /** IDs dos componentes na ordem em que o sinal composto os usa. */
    val components = mutableStateListOf<String>()
    var componentRefs by mutableStateOf<Map<String, SignRef>>(emptyMap())
        private set
    val media = mutableStateListOf<DraftSignMedia>()
    val meanings = mutableStateListOf<DraftMeaning>()
    private val removedExisting = mutableListOf<DraftSignMedia>()

    init {
        launchSafely("Não foi possível carregar o sinal.") { load() }
    }

    private suspend fun load() {
        val all = signs.getAllRefs()
        candidates = all.filter { it.id != signId }
        graph = signs.componentGraph()
        contexts = signs.getSigns(folderId).map { it.contextText.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { TextNorm.normalize(it) }
            .sortedBy { TextNorm.normalize(it) }
        if (!isNew) {
            val sign = signs.getSign(signId)
            if (sign == null) {
                toast("Sinal não encontrado.")
            } else {
                name = sign.name
                contextText = sign.contextText
                notes = sign.notes
                type = SignType.from(sign.type)
                components.clear()
                components.addAll(sign.componentIds)
                media.clear()
                signs.getMediaOfSign(signId).forEach {
                    media.add(DraftSignMedia(it.id, it.fileName, it.originalName, it.type, false))
                }
                meanings.clear()
                signs.getMeaningsOfSign(signId).forEach {
                    meanings.add(
                        DraftMeaning(it.id, it.title, it.definition, it.examples, ClassCodes.parse(it.classCodes).valid, it.notes)
                    )
                }
            }
        }
        refreshComponentRefs()
        loaded = true
    }

    private suspend fun refreshComponentRefs() {
        componentRefs = signs.getRefs(components.toList()).associateBy { it.id }
    }

    // ---------------------------------------------------------------- mídias
    fun addMedia(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            busy = true
            var failed = 0
            try {
                for (uri in uris) {
                    val stored = MediaFiles.importFromUri(app, uri, signId)
                    if (stored == null) {
                        failed++
                    } else {
                        media.add(
                            DraftSignMedia(UUID.randomUUID().toString(), stored.fileName, stored.originalName, stored.type, true)
                        )
                    }
                }
            } finally {
                busy = false
            }
            if (failed > 0) toast("${if (failed == 1) "1 arquivo não pôde" else "$failed arquivos não puderam"} ser adicionado(s).")
        }
    }

    fun removeMedia(item: DraftSignMedia) {
        media.remove(item)
        if (item.isNew) MediaFiles.deleteFile(app, signId, item.fileName) else removedExisting.add(item)
    }

    fun moveMedia(index: Int, delta: Int) {
        val other = index + delta
        if (index !in media.indices || other !in media.indices) return
        val item = media[index]
        media[index] = media[other]
        media[other] = item
    }

    // ---------------------------------------------------------------- componentes
    /** `true` se usar [candidateId] como componente criaria um ciclo (ele usa este sinal, direta ou indiretamente). */
    fun wouldCreateCycle(candidateId: String): Boolean =
        SignGraph.hasCycle(signId, listOf(candidateId)) { graph[it].orEmpty() }

    fun addComponents(ids: List<String>) {
        val added = ids.filter { it !in components && !wouldCreateCycle(it) }
        components.addAll(added)
        viewModelScope.launch { refreshComponentRefs() }
    }

    fun removeComponent(index: Int) {
        if (index in components.indices) components.removeAt(index)
    }

    fun moveComponent(index: Int, delta: Int) {
        val other = index + delta
        if (index !in components.indices || other !in components.indices) return
        val item = components[index]
        components[index] = components[other]
        components[other] = item
    }

    // ---------------------------------------------------------------- significados
    fun addMeaning() {
        meanings.add(DraftMeaning(UUID.randomUUID().toString(), "", "", emptyList(), emptyList(), ""))
    }

    fun updateMeaning(index: Int, meaning: DraftMeaning) {
        if (index in meanings.indices) meanings[index] = meaning
    }

    fun removeMeaning(index: Int) {
        if (index in meanings.indices) meanings.removeAt(index)
    }

    fun moveMeaning(index: Int, delta: Int) {
        val other = index + delta
        if (index !in meanings.indices || other !in meanings.indices) return
        val item = meanings[index]
        meanings[index] = meanings[other]
        meanings[other] = item
    }

    // ---------------------------------------------------------------- chat
    /** Prévia dos campos reconhecidos na resposta do chat; nada é alterado até o usuário confirmar. */
    var chatPreview by mutableStateOf<ChatResult?>(null)
        private set

    /** Texto que o botão "Perguntar ao chat" copia para a área de transferência. */
    fun chatPromptText(): String = ChatPrompt.build(name)

    /** Lê o texto colado e abre a prévia. Informa o motivo quando não há nada para mostrar. */
    fun previewChatText(raw: String?) {
        if (raw.isNullOrBlank()) {
            toast("A área de transferência está vazia. Copie a resposta do chat e tente de novo.")
            return
        }
        val result = ChatAnswerParser.parse(raw)
        if (result.isEmpty) {
            toast("Nenhum campo reconhecido. A resposta precisa ter rótulos como SIGNIFICADO, DEFINICAO, EXEMPLO e CLASSIFICACAO.")
            return
        }
        chatPreview = result
    }

    fun dismissChatPreview() {
        chatPreview = null
    }

    /** Acrescenta os significados reconhecidos (sem apagar os que já existem) e as observações gerais. */
    fun applyChatPreview() {
        val result = chatPreview ?: return
        chatPreview = null
        meanings.removeAll { it.title.isBlank() && it.definition.isBlank() && it.examples.all { e -> e.isBlank() } && it.classCodes.isEmpty() && it.notes.isBlank() }
        result.meanings.forEach { m ->
            meanings.add(DraftMeaning(UUID.randomUUID().toString(), m.title, m.definition, m.examples, m.classCodes, m.notes))
        }
        if (result.generalNotes.isNotBlank()) {
            notes = if (notes.isBlank()) result.generalNotes else notes.trimEnd() + "\n" + result.generalNotes
        }
        toast("Campos aplicados. Revise e toque em Salvar.")
    }

    // ---------------------------------------------------------------- salvar
    fun save() {
        if (busy) return
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            toast("Digite o nome do sinal.")
            return
        }
        if (type == SignType.COMPOUND && components.isEmpty()) {
            toast("Um sinal composto precisa de pelo menos um componente.")
            return
        }
        val mediaSnapshot = media.toList()
        val removedSnapshot = removedExisting.toList()
        val componentSnapshot = if (type == SignType.COMPOUND) components.toList() else emptyList()
        val meaningSnapshot = meanings.toList()
        viewModelScope.launch {
            busy = true
            try {
                signs.saveSign(
                    signId, folderId, isNew, cleanName, contextText.trim(), notes.trim(), type.name,
                    componentSnapshot, meaningSnapshot, mediaSnapshot, removedSnapshot
                )
                saved = true
            } catch (e: SignValidationException) {
                toast(e.message ?: "Não foi possível salvar o sinal.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("Não foi possível salvar o sinal.")
            } finally {
                busy = false
            }
        }
    }

    override fun onCleared() {
        if (!saved) {
            media.filter { it.isNew }.forEach { MediaFiles.deleteFile(app, signId, it.fileName) }
        }
        super.onCleared()
    }
}
