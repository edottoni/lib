package br.com.estudos.app.ui.extras

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import br.com.estudos.app.data.ExtrasRepository
import br.com.estudos.app.data.FavoriteItem
import br.com.estudos.app.data.PracticeSessionEntity
import br.com.estudos.app.domain.extras.GlobalSearch
import br.com.estudos.app.domain.extras.HistoryStats
import br.com.estudos.app.domain.extras.HistorySummary
import br.com.estudos.app.domain.extras.ReviewItem
import br.com.estudos.app.domain.extras.SearchDoc
import br.com.estudos.app.domain.extras.SearchHit
import br.com.estudos.app.domain.extras.SearchKind
import br.com.estudos.app.ui.BaseViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.TimeZone

/** Lista de sinais que precisam de revisão, cada um com o motivo. */
class ReviewViewModel(private val extras: ExtrasRepository) : BaseViewModel() {
    var items by mutableStateOf<List<ReviewItem>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set

    init {
        launchSafely("Não foi possível carregar a revisão.") {
            items = extras.reviewItems()
            loading = false
        }
    }
}

/** Sinais, textos e vídeos favoritos. Remover tira só a marca; o conteúdo continua onde estava. */
class FavoritesViewModel(private val extras: ExtrasRepository) : BaseViewModel() {
    var items by mutableStateOf<List<FavoriteItem>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set

    init {
        launchSafely("Não foi possível carregar os favoritos.") {
            items = extras.favorites()
            loading = false
        }
    }

    fun remove(item: FavoriteItem) {
        launchSafely("Não foi possível remover o favorito.") {
            extras.removeFavorite(item)
            items = extras.favorites()
            toast("Favorito removido. O conteúdo continua salvo.")
        }
    }
}

/** Busca geral offline. O índice é montado uma vez ao abrir a tela; a busca roda só no aparelho. */
class SearchViewModel(private val extras: ExtrasRepository) : BaseViewModel() {
    var query by mutableStateOf("")
        private set
    var kinds by mutableStateOf<Set<SearchKind>>(emptySet())
        private set
    var loading by mutableStateOf(true)
        private set
    var results by mutableStateOf<List<SearchHit>>(emptyList())
        private set
    private var index: List<SearchDoc> = emptyList()

    init {
        launchSafely("Não foi possível preparar a busca.") {
            index = extras.searchIndex()
            loading = false
            applySearch()
        }
    }

    fun setQuery(value: String) {
        query = value
        applySearch()
    }

    fun toggleKind(kind: SearchKind) {
        kinds = if (kind in kinds) kinds - kind else kinds + kind
        applySearch()
    }

    private fun applySearch() {
        results = GlobalSearch.search(query, index, kinds)
    }
}

data class HistoryUiState(
    val loading: Boolean = true,
    val sessions: List<PracticeSessionEntity> = emptyList(),
    val summary: HistorySummary? = null
)

class HistoryViewModel(private val extras: ExtrasRepository) : BaseViewModel() {
    val state: StateFlow<HistoryUiState> = extras.observeSessions().map { list ->
        val now = System.currentTimeMillis()
        HistoryUiState(false, list, HistoryStats.summarize(list, now, TimeZone.getDefault().getOffset(now).toLong()))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    fun clear() {
        launchSafely("Não foi possível limpar o histórico.") {
            extras.clearHistory()
            toast("Histórico apagado.")
        }
    }
}
