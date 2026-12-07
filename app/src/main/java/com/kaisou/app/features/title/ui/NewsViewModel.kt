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
import kotlinx.coroutines.launch
// Project resources
import com.kaisou.app.core.designsystem.components.Reloadable
import com.kaisou.app.core.navigation.NewsMalArg
import com.kaisou.app.core.navigation.NewsMangaArg
import com.kaisou.app.core.navigation.TitleIdArg
import com.kaisou.app.features.title.data.Load
import com.kaisou.app.features.title.data.NewsClient
import com.kaisou.app.features.title.data.TitleNews

// Loads all the news of a title for the page that lists them, from what the title page kept on the phone
class NewsViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application), Reloadable {
    private val anilistId: Int = checkNotNull(savedStateHandle[TitleIdArg])
    private val malId: Int? = savedStateHandle.get<Int>(NewsMalArg)?.takeIf { it > 0 }
    private val manga: Boolean = savedStateHandle.get<Boolean>(NewsMangaArg) ?: false
    private val mutableState = MutableStateFlow<Load<List<TitleNews>>>(Load.Loading)
    val state: StateFlow<Load<List<TitleNews>>> = mutableState.asStateFlow()

    init {
        load()
    }

    // Asks for the news again, keeping the ones on the screen until the new ones come
    override suspend fun reload() {
        if (mutableState.value !is Load.Done) return load()
        NewsClient.news(anilistId, malId, manga)?.let { mutableState.value = Load.Done(it) }
    }

    // Asks for the news
    fun load() {
        mutableState.value = Load.Loading
        viewModelScope.launch {
            // The copy of the phone shows while the news are asked
            val copy = NewsClient.kept(anilistId, malId, manga)
            if (copy != null) mutableState.value = Load.Done(copy)
            val news = NewsClient.news(anilistId, malId, manga)
            if (news != null) mutableState.value = Load.Done(news) else if (copy == null) mutableState.value = Load.Failed
        }
    }
}
