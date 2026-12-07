package com.kaisou.app.features.title.ui

// Android framework and lifecycle
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
// Reactive flows
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
// Project resources
import com.kaisou.app.core.designsystem.components.Reloadable
import com.kaisou.app.core.designsystem.components.ScrollPosition
import com.kaisou.app.core.navigation.CardsKindArg
import com.kaisou.app.core.navigation.CardsMangaArg
import com.kaisou.app.core.navigation.CardsOrder
import com.kaisou.app.core.navigation.TitleIdArg
import com.kaisou.app.features.home.data.CardUi
import com.kaisou.app.features.title.data.Load
import com.kaisou.app.features.title.data.TitleRepository

// A title of the list with the kind of tie it has to the one of the page, which the filter picks by, none in the order of the series
data class CardsItem(val card: CardUi, val group: String?)

// The titles that came, and the place in them of the one of the page, which the order of the series opens on
class CardsList(val items: List<CardsItem>, val current: Int) {
    // The same with only what the choice about adult content lets in, the title of the page staying in the order of its series
    fun keeping(allows: (Boolean) -> Boolean, order: Boolean): CardsList {
        val here = items.getOrNull(current).takeIf { order }
        val kept = items.filter { it === here || allows(it.card.rating.adult) }
        return CardsList(kept, kept.indexOf(here).coerceAtLeast(0))
    }
}

// What the page of all the titles tied to a title shows: whether they came and the kind of tie that is chosen
data class CardsUi(val list: Load<CardsList> = Load.Loading, val group: String? = null)

// Asks for all the titles tied to a title, or its whole series in order, from what the title page kept, asking AniList for nothing
class TitleCardsViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application), Reloadable {
    private val id: Int = checkNotNull(savedStateHandle[TitleIdArg])
    val order: Boolean = savedStateHandle.get<String>(CardsKindArg) == CardsOrder
    val manga: Boolean = savedStateHandle.get<Boolean>(CardsMangaArg) ?: false
    private val repository = TitleRepository(application)
    private val mutableState = MutableStateFlow(CardsUi())
    val state: StateFlow<CardsUi> = mutableState.asStateFlow()

    // Where the page was left, which stays when the phone is turned
    val scroll = ScrollPosition()

    init {
        load()
    }

    // Asks for the list
    fun load() {
        mutableState.update { it.copy(list = Load.Loading) }
        viewModelScope.launch {
            // The related titles show as the phone has them while they are asked, the order of the series coming whole
            val copy = if (order) null else repository.keptExtras(id)?.details?.relations?.let { relations -> CardsList(relations.map { CardsItem(it.card, it.label) }, 0) }
            if (copy != null) mutableState.update { it.copy(list = Load.Done(copy)) }
            val list = ask()
            if (list != null) mutableState.update { it.copy(list = Load.Done(list)) } else if (copy == null) mutableState.update { it.copy(list = Load.Failed) }
        }
    }

    // Asks for the list again, keeping the one on the screen until the new one comes
    override suspend fun reload() {
        if (mutableState.value.list !is Load.Done) return load()
        ask()?.let { list -> mutableState.update { it.copy(list = Load.Done(list)) } }
    }

    // The related titles of the title, or its whole series in order, null when AniList does not answer
    private suspend fun ask(): CardsList? {
        val details = repository.extras(id)?.details
        val relations = details?.relations ?: return null
        return if (order) {
            repository.watchOrder(id, manga, relations, details.malId)?.let { found -> CardsList(found.cards.map { CardsItem(it, null) }, found.current) }
        } else {
            CardsList(relations.map { CardsItem(it.card, it.label) }, 0)
        }
    }

    // Shows only the titles with one kind of tie, or all of them with none
    fun chooseGroup(group: String?) {
        scroll.index = 0
        scroll.offset = 0
        mutableState.update { it.copy(group = group) }
    }
}
