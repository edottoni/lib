package br.com.estudos.app.ui.signs

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import br.com.estudos.app.data.SignEntity
import br.com.estudos.app.data.SignMediaEntity
import br.com.estudos.app.data.SignMeaningEntity
import br.com.estudos.app.data.SignRef
import br.com.estudos.app.data.SignRepository
import br.com.estudos.app.ui.BaseViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class SignDetailState(
    val loading: Boolean = true,
    val sign: SignEntity? = null,
    val media: List<SignMediaEntity> = emptyList(),
    val meanings: List<SignMeaningEntity> = emptyList(),
    /** Componentes na ordem de uso (os que não existem mais são contados em [missingComponents]). */
    val components: List<SignRef> = emptyList(),
    val missingComponents: Int = 0,
    val usedIn: List<SignRef> = emptyList()
)

class SignDetailViewModel(private val signs: SignRepository, private val signId: String) : BaseViewModel() {

    val state: StateFlow<SignDetailState> = combine(
        signs.observeSign(signId),
        signs.observeMediaOfSign(signId),
        signs.observeMeaningsOfSign(signId)
    ) { sign, media, meanings ->
        val refs = if (sign == null) emptyList() else signs.getRefs(sign.componentIds)
        SignDetailState(
            loading = false,
            sign = sign,
            media = media,
            meanings = meanings,
            components = refs,
            missingComponents = (sign?.componentIds?.size ?: 0) - refs.size,
            usedIn = if (sign == null) emptyList() else signs.dependentsOf(sign.id)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SignDetailState())

    /** Componente cuja mídia está sendo exibida (só um toca por vez). */
    var selectedComponent by mutableStateOf<String?>(null)
        private set
    var selectedMedia by mutableStateOf<List<SignMediaEntity>>(emptyList())
        private set

    fun selectComponent(id: String) {
        if (selectedComponent == id) {
            selectedComponent = null
            selectedMedia = emptyList()
            return
        }
        selectedComponent = id
        launchSafely("Não foi possível abrir a mídia do componente.") { selectedMedia = signs.getMediaOfSign(id) }
    }

    fun toggleFavorite() {
        val sign = state.value.sign ?: return
        launchSafely("Não foi possível atualizar o favorito.") { signs.setFavorite(sign.id, !sign.favorite) }
    }

    fun toggleLearned() {
        val sign = state.value.sign ?: return
        launchSafely("Não foi possível atualizar o sinal.") { signs.setLearned(sign.id, !sign.learned) }
    }
}
