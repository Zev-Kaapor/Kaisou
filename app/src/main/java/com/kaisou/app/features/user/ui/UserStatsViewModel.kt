package com.kaisou.app.features.user.ui

// Android framework and lifecycle
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
// Compose state and runtime
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
// Reactive flows
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
// Project resources
import com.kaisou.app.core.designsystem.components.Reloadable
import com.kaisou.app.core.navigation.UserNameArg
import com.kaisou.app.features.home.data.CardUi
import com.kaisou.app.features.title.data.Load
import com.kaisou.app.features.title.data.TitlePerson
import com.kaisou.app.features.user.data.StatEntry
import com.kaisou.app.features.user.data.StatSection
import com.kaisou.app.features.user.data.StatSort
import com.kaisou.app.features.user.data.UserRepository
import com.kaisou.app.features.user.data.UserStats

// Which list of entries is meant: the section, whether it is of the manga and its order
data class StatKey(val section: StatSection, val manga: Boolean, val sort: StatSort)

// Asks for the statistics of a person as their parts are opened, and for the pictures behind the entries that are seen
class UserStatsViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application), Reloadable {
    private val name: String = checkNotNull(savedStateHandle[UserNameArg])
    private val repository = UserRepository(application)
    private val mutableState = MutableStateFlow<Load<UserStats>>(Load.Idle)
    val state: StateFlow<Load<UserStats>> = mutableState.asStateFlow()

    // The entries of each section that was opened
    private val mutableEntries = MutableStateFlow<Map<StatKey, Load<List<StatEntry>>>>(emptyMap())
    val entries: StateFlow<Map<StatKey, Load<List<StatEntry>>>> = mutableEntries.asStateFlow()

    // The cards of the titles and the characters behind the entries, and the numbers that were already asked
    private val mutableTitles = MutableStateFlow<Map<Int, CardUi>>(emptyMap())
    val titles: StateFlow<Map<Int, CardUi>> = mutableTitles.asStateFlow()
    private val mutableCharacters = MutableStateFlow<Map<Int, TitlePerson>>(emptyMap())
    val characters: StateFlow<Map<Int, TitlePerson>> = mutableCharacters.asStateFlow()
    private val askedTitles = mutableSetOf<Int>()
    private val askedCharacters = mutableSetOf<Int>()

    // What is open, which stays when the phone is turned: the kind, the section, the order, the pictures and how many entries
    var manga by mutableStateOf(false)
        private set
    private var picked by mutableStateOf(StatSection.Overview)
    var section: StatSection
        get() = picked
        set(value) {
            // Each section starts as it first opens: the first order, the first entries and the titles, not as the last one was left
            if (value != picked) startOver()
            picked = value
        }
    var sort by mutableStateOf(StatSort.Count)
        private set
    var showCharacters by mutableStateOf(false)
    var shown by mutableIntStateOf(UserDimens.StatEntriesStep)
        private set

    // The list of entries that is open
    val key: StatKey get() = StatKey(section, manga, sort)

    // Changes between anime and manga, going back to the overview as when the page opens, whatever section was open
    fun pickKind(value: Boolean) {
        if (value == manga) return
        manga = value
        section = StatSection.Overview
        startOver()
    }

    // Puts what a section changes back as it is when it first opens: the first order, the first entries and the titles
    private fun startOver() {
        sort = StatSort.Count
        showCharacters = false
        shown = UserDimens.StatEntriesStep
    }

    // Changes the order of the entries, starting again from the first ones
    fun pickSort(value: StatSort) {
        sort = value
        shown = UserDimens.StatEntriesStep
    }

    // Shows the next entries
    fun more() {
        shown += UserDimens.StatEntriesStep
    }

    // Asks for what is open when it was not asked yet, or failed the last time
    fun ensureLoaded() {
        if (section == StatSection.Overview) loadOverview() else loadEntries(key)
    }

    // Asks for the overview, showing the copy of the phone while it comes
    private fun loadOverview() {
        val now = mutableState.value
        if (now !is Load.Idle && now !is Load.Failed) return
        mutableState.value = Load.Loading
        viewModelScope.launch {
            val copy = repository.stats(name, copy = true)
            if (copy != null) mutableState.value = Load.Done(copy)
            val found = repository.stats(name)
            if (found != null) mutableState.value = Load.Done(found) else if (copy == null) mutableState.value = Load.Failed
            if (found != null || copy != null) preloadEntries()
        }
    }

    // Puts in memory the entries of every section and order from the copies, so changing a filter shows its list at once
    private fun preloadEntries() {
        viewModelScope.launch {
            for (kind in listOf(false, true)) {
                for (part in StatSection.entries.filter { it != StatSection.Overview && (!kind || it.manga) }) {
                    for (order in StatSort.entries) {
                        val key = StatKey(part, kind, order)
                        if (mutableEntries.value[key] is Load.Done) continue
                        repository.statEntries(name, part, kind, order, copy = true)?.let { put(key, Load.Done(it)) }
                    }
                }
            }
        }
    }

    // Asks for the entries of a section, showing the copy of the phone while they come
    private fun loadEntries(key: StatKey) {
        val now = mutableEntries.value[key]
        if (now != null && now !is Load.Failed) return
        put(key, Load.Loading)
        viewModelScope.launch {
            val copy = repository.statEntries(name, key.section, key.manga, key.sort, copy = true)
            if (copy != null) put(key, Load.Done(copy))
            val found = repository.statEntries(name, key.section, key.manga, key.sort)
            if (found != null) put(key, Load.Done(found)) else if (copy == null) put(key, Load.Failed)
        }
    }

    // Puts the entries of a section on the page
    private fun put(key: StatKey, load: Load<List<StatEntry>>) = mutableEntries.update { it + (key to load) }

    // Asks together for the pictures behind a group of entries that were not asked yet, the titles or the characters
    fun askPictures(group: List<StatEntry>, faces: Boolean) {
        val asked = if (faces) askedCharacters else askedTitles
        val wanted = group.flatMap { (if (faces) it.characters else it.titles).take(UserDimens.StatCovers) }.distinct().filter(asked::add)
        if (wanted.isEmpty()) return
        viewModelScope.launch {
            val found: Map<Int, Any> = if (faces) {
                repository.statCharacters(wanted).also { got -> mutableCharacters.update { it + got } }
            } else {
                repository.statTitles(wanted).also { got -> mutableTitles.update { it + got } }
            }

            // What did not come can be asked again
            if (found.isEmpty()) asked.removeAll(wanted.toSet())
        }
    }

    // Asks again for what is on the screen, which stays until the new one comes
    override suspend fun reload() {
        val open = key
        if (open.section == StatSection.Overview) {
            if (mutableState.value is Load.Done) repository.stats(name)?.let { mutableState.value = Load.Done(it) }
        } else if (mutableEntries.value[open] is Load.Done) {
            repository.statEntries(name, open.section, open.manga, open.sort)?.let { put(open, Load.Done(it)) }
        }
    }
}
