package com.kaisou.app.features.notifications.data

// Android intents
import android.content.Intent
// Reactive flows
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// Where the app has to go when a notification of the phone is touched, put by the activity and taken by the screen that navigates
object NotificationLaunch {
    // The name of what the notification carries in its intent
    const val ExtraRoute = "kaisou_open_route"

    private val mutableRoute = MutableStateFlow<String?>(null)
    val route: StateFlow<String?> = mutableRoute.asStateFlow()

    // Keeps the place an intent asks for, once, so a rebuilt activity does not go there again
    fun from(intent: Intent?) {
        val place = intent?.getStringExtra(ExtraRoute) ?: return
        intent.removeExtra(ExtraRoute)
        mutableRoute.value = place
    }

    // Tells that the place was gone to
    fun consume() {
        mutableRoute.value = null
    }
}
