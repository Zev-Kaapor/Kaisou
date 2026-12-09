package com.kaisou.app.features.search.data

// Android context and preferences
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
// Reactive flows
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// The words the user searched for lately, newest first, kept on the phone only
object SearchHistory {
    // Name of the file of the settings, the key of the words and how many are kept
    private const val FileName = "kaisou_settings"
    private const val WordsKey = "search_history"
    private const val Kept = 10

    // A search is one line, so a line break is what tells one from the next
    private const val Separator = "\n"

    private lateinit var preferences: SharedPreferences
    private val mutableWords = MutableStateFlow<List<String>>(emptyList())

    val words: StateFlow<List<String>> = mutableWords.asStateFlow()

    // Opens the settings and reads the words
    fun init(context: Context) {
        preferences = context.applicationContext.getSharedPreferences(FileName, Context.MODE_PRIVATE)
        mutableWords.value = preferences.getString(WordsKey, null)?.split(Separator)?.filter { it.isNotBlank() }.orEmpty()
    }

    // Puts the words of a search at the top, once, whatever the letter case
    fun add(searched: String) {
        val clean = searched.trim()
        if (clean.isEmpty()) return
        save((listOf(clean) + mutableWords.value.filterNot { it.equals(clean, ignoreCase = true) }).take(Kept))
    }

    // Takes one search out of the history
    fun remove(searched: String) = save(mutableWords.value.filterNot { it == searched })

    // Forgets all of them
    fun clear() = save(emptyList())

    // Keeps the words and tells whoever shows them
    private fun save(list: List<String>) {
        preferences.edit { putString(WordsKey, list.joinToString(Separator)) }
        mutableWords.value = list
    }
}
