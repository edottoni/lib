package br.com.estudos.app.ui.home

import android.app.Application
import androidx.lifecycle.viewModelScope
import br.com.estudos.app.data.ExtrasRepository
import br.com.estudos.app.data.SignEntity
import br.com.estudos.app.data.SignRepository
import br.com.estudos.app.data.StudyRepository
import br.com.estudos.app.data.TheoryBlockEntity
import br.com.estudos.app.data.TheoryRepository
import br.com.estudos.app.domain.extras.SignOfDay
import br.com.estudos.app.ui.BaseViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.util.TimeZone

data class LibHomeState(
    val loading: Boolean = true,
    val signCount: Int = 0,
    val learnedCount: Int = 0,
    val favoriteSigns: List<SignEntity> = emptyList(),
    val favoriteTheory: List<TheoryBlockEntity> = emptyList(),
    /** Quantidade de sinais na fila "Revisar agora". */
    val reviewCount: Int = 0,
    /** Sinal do dia (sem rede): prefere um sinal que precisa de revisão. */
    val signOfDay: SignEntity? = null,
    val signOfDayReason: String? = null
)

/** Tela inicial do Lib: resumo dos sinais e atalhos para as áreas fixas. */
class LibHomeViewModel(
    @Suppress("UNUSED_PARAMETER") app: Application,
    @Suppress("UNUSED_PARAMETER") repo: StudyRepository,
    signs: SignRepository,
    theory: TheoryRepository,
    extras: ExtrasRepository
) : BaseViewModel() {

    val state: StateFlow<LibHomeState> = combine(
        signs.observeAllSigns(),
        theory.observeFavorites()
    ) { allSigns, favoriteTheory ->
        val now = System.currentTimeMillis()
        val review = extras.reviewItems(now)
        val epochDay = Math.floorDiv(now + TimeZone.getDefault().getOffset(now), 86_400_000L)
        val day = SignOfDay.pick(review, allSigns, epochDay)
        LibHomeState(
            loading = false,
            reviewCount = review.size,
            signOfDay = day,
            signOfDayReason = review.firstOrNull { it.sign.id == day?.id }?.reasons?.firstOrNull(),
            signCount = allSigns.size,
            learnedCount = allSigns.count { it.learned },
            favoriteSigns = allSigns.filter { it.favorite },
            favoriteTheory = favoriteTheory
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibHomeState())
}
