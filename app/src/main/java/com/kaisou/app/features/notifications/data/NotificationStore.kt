package com.kaisou.app.features.notifications.data

// Android context and preferences
import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.core.content.edit
// Reactive flows
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
// Project resources
import com.kaisou.app.R

// How often the app looks for news of AniList in the background, the least the system lets a repeating work be
enum class NotificationInterval(val minutes: Long, @StringRes val titleRes: Int) {
    FifteenMinutes(15, R.string.notif_interval_15),
    ThirtyMinutes(30, R.string.notif_interval_30),
    OneHour(60, R.string.notif_interval_60),
    ThreeHours(180, R.string.notif_interval_180),
    SixHours(360, R.string.notif_interval_360)
}

// What the user chose about the news on the phone: whether to tell them, how often to look and which kinds to tell
data class NotificationSettings(
    val enabled: Boolean = true,
    val interval: NotificationInterval = NotificationInterval.ThirtyMinutes,
    val activity: Boolean = true,
    val airing: Boolean = true,
    val titles: Boolean = false
) {
    // Whether a kind of news is told on the phone
    fun allows(category: NotificationCategory): Boolean = when (category) {
        NotificationCategory.Activity -> activity
        NotificationCategory.Airing -> airing
        NotificationCategory.Titles -> titles
    }
}

// The choices about the news on the phone and the time of the last one told, kept on the phone
object NotificationStore {
    // Name of the file of the settings and the keys of what is kept in it
    private const val FileName = "kaisou_settings"
    private const val EnabledKey = "notifications_enabled"
    private const val IntervalKey = "notifications_interval"
    private const val ActivityKey = "notifications_activity"
    private const val AiringKey = "notifications_airing"
    private const val TitlesKey = "notifications_titles"
    private const val SeenKey = "notifications_seen"

    private lateinit var preferences: SharedPreferences
    private val mutableSettings = MutableStateFlow(NotificationSettings())

    val settings: StateFlow<NotificationSettings> = mutableSettings.asStateFlow()

    // Opens the settings and reads them
    fun init(context: Context) {
        preferences = context.applicationContext.getSharedPreferences(FileName, Context.MODE_PRIVATE)
        mutableSettings.value = read()
    }

    // Sets whether the app tells the news on the phone
    fun setEnabled(value: Boolean) = change { putBoolean(EnabledKey, value) }

    // Sets how often the app looks for news
    fun setInterval(value: NotificationInterval) = change { putString(IntervalKey, value.name) }

    // Sets whether a kind of news is told
    fun setCategory(category: NotificationCategory, value: Boolean) = change {
        putBoolean(
            when (category) {
                NotificationCategory.Activity -> ActivityKey
                NotificationCategory.Airing -> AiringKey
                NotificationCategory.Titles -> TitlesKey
            },
            value
        )
    }

    // The time, in seconds, of the newest notification the background look has seen, so one is told only once and nothing comes at the start
    var seen: Long
        get() = preferences.getLong(SeenKey, 0L)
        set(value) = preferences.edit { putLong(SeenKey, value) }

    // Writes a change and reads the settings again
    private fun change(edit: SharedPreferences.Editor.() -> Unit) {
        preferences.edit(action = edit)
        mutableSettings.value = read()
    }

    // Reads the settings of the news
    private fun read(): NotificationSettings =
        NotificationSettings(
            enabled = preferences.getBoolean(EnabledKey, true),
            interval = NotificationInterval.entries.firstOrNull { it.name == preferences.getString(IntervalKey, null) } ?: NotificationInterval.ThirtyMinutes,
            activity = preferences.getBoolean(ActivityKey, true),
            airing = preferences.getBoolean(AiringKey, true),
            titles = preferences.getBoolean(TitlesKey, false)
        )
}
