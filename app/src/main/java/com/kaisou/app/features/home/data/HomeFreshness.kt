package com.kaisou.app.features.home.data

// Android context and preferences
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
// Reactive flows
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// How old the shelves that are the same for everyone, and the whole lists, may get before they are asked again
enum class RefreshEvery(val millis: Long) {
    Five(5L * 60L * 1000L),
    Quarter(15L * 60L * 1000L),
    Hour(60L * 60L * 1000L),
    SixHours(6L * 60L * 60L * 1000L),
    TwelveHours(12L * 60L * 60L * 1000L),
    Day(24L * 60L * 60L * 1000L)
}

// How long the Home waits to ask again what the people did and the lists, on a return and while it stays on the screen
enum class ReturnEvery(val resumeMillis: Long, val shownMillis: Long) {
    Two(2L * 60L * 1000L, 2L * 60L * 1000L),
    Five(3L * 60L * 1000L, 5L * 60L * 1000L),
    Quarter(15L * 60L * 1000L, 15L * 60L * 1000L),
    HalfHour(30L * 60L * 1000L, 30L * 60L * 1000L),
    FortyFive(45L * 60L * 1000L, 45L * 60L * 1000L),
    Hour(60L * 60L * 1000L, 60L * 60L * 1000L)
}

// The choices of how often the parts of the Home are asked again, kept on the phone
object HomeFreshness {
    // What the app starts with
    val Default = RefreshEvery.SixHours
    val DefaultReturn = ReturnEvery.Five

    // Name of the file and the keys of the choices
    private const val FileName = "kaisou_home"
    private const val EveryKey = "general_every"
    private const val ReturnKey = "news_every"

    private lateinit var preferences: SharedPreferences
    private val mutableEvery = MutableStateFlow(Default)
    val every: StateFlow<RefreshEvery> = mutableEvery.asStateFlow()
    private val mutableReturning = MutableStateFlow(DefaultReturn)
    val returning: StateFlow<ReturnEvery> = mutableReturning.asStateFlow()

    // Opens the file and reads the choices
    fun init(context: Context) {
        preferences = context.applicationContext.getSharedPreferences(FileName, Context.MODE_PRIVATE)
        mutableEvery.value = RefreshEvery.entries.firstOrNull { it.name == preferences.getString(EveryKey, null) } ?: Default
        mutableReturning.value = ReturnEvery.entries.firstOrNull { it.name == preferences.getString(ReturnKey, null) } ?: DefaultReturn
    }

    // Changes how often the general shelves are asked again and keeps it
    fun set(value: RefreshEvery) {
        preferences.edit { putString(EveryKey, value.name) }
        mutableEvery.value = value
    }

    // Changes how often the activities and the lists are asked again and keeps it
    fun set(value: ReturnEvery) {
        preferences.edit { putString(ReturnKey, value.name) }
        mutableReturning.value = value
    }
}
