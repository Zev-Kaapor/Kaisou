package com.kaisou.app.features.home.data

// Project resources
import com.kaisou.app.core.anilist.AniListClient
import com.kaisou.app.core.anilist.AniStatus
import com.kaisou.app.core.cache.TimedCache
import com.kaisou.app.core.net.Gates
// JSON
import org.json.JSONObject

// A person AniList found for the name being typed after an @
data class MentionUser(val name: String, val avatar: String?)

// Looks for the people whose name starts as what is typed after an @, keeping the answers so typing again does not ask again
object MentionSearch {
    private val client = AniListClient()
    private val kept = TimedCache<List<MentionUser>>(KeptMillis, MaxKept)

    // The people for the name typed so far, none when AniList is down or resting, since this is only a help while writing
    suspend fun find(typed: String): List<MentionUser> {
        val key = typed.lowercase().hashCode()
        kept.get(key)?.let { return it.value }
        if (AniStatus.down.value || Gates.AniList.resting) return emptyList()
        val root = client.query(Query, JSONObject().put("search", typed), token = null, patient = false) ?: return emptyList()
        val users = root.optJSONObject("Page")?.optJSONArray("users") ?: return emptyList()
        val found = (0 until users.length()).mapNotNull { index ->
            val user = users.optJSONObject(index) ?: return@mapNotNull null
            val name = user.optString("name").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            MentionUser(name, user.optJSONObject("avatar")?.optString("large")?.takeIf { it.isNotEmpty() })
        }
        kept.put(key, found)
        return found
    }

    // How long an answer is kept and how many, and the question, which asks for a few people only
    private const val KeptMillis = 5L * 60L * 1000L
    private const val MaxKept = 40
    private const val Query = "query (\$search: String) { Page(perPage: 5) { users(search: \$search, sort: SEARCH_MATCH) { name avatar { large } } } }"
}
