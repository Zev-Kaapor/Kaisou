package com.kaisou.app.core.anilist

// Why AniList gave no answer: it could not be reached, too many requests, a session that ended, or any other refusal
enum class AniFailure { Offline, Limit, SessionEnded, Unavailable }

// The reason of the last question that failed, so a page that has nothing to show can say why
object AniFailures {
    @Volatile
    var last: AniFailure? = null
}
