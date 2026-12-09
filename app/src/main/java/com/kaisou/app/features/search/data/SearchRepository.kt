package com.kaisou.app.features.search.data

// Android context
import android.content.Context
// JSON
import org.json.JSONArray
import org.json.JSONObject
// Project resources
import com.kaisou.app.core.anilist.AniListClient
import com.kaisou.app.core.anilist.AniShelvesParser
import com.kaisou.app.core.auth.AniListSession
import com.kaisou.app.features.home.data.CardUi
import com.kaisou.app.features.home.data.HomeMapper
import com.kaisou.app.features.profile.data.ProfileKind
import com.kaisou.app.features.profile.data.ProfileRef
import com.kaisou.app.features.settings.data.AdultContent
import com.kaisou.app.features.title.data.TitlePerson
import com.kaisou.app.features.user.data.UserPerson
import com.kaisou.app.features.user.data.UserStudio

// Asks AniList for what matches the words searched, a few of each kind at once and then a kind a page at a time
class SearchRepository(context: Context) {
    private val client = AniListClient()
    private val mapper = HomeMapper(context.resources)

    // The first few results of one kind, one point of the limit, asked only when the block of that kind comes on the screen
    suspend fun section(kind: SearchKind, words: String): SearchPage? = page(kind, words, 1, PreviewSize)

    // A page of the results of one kind, 25 at a time in the whole list, null when AniList could not be reached
    suspend fun page(kind: SearchKind, words: String, page: Int, size: Int = PageSize): SearchPage? {
        val query = "query (\$search: String, \$page: Int) { Page(page: \$page, perPage: $size) ${block(kind)} }"
        val variables = JSONObject().put("search", words).put("page", page)

        // An answer kept on the phone for a few minutes serves again with no ask, so the same search from the history costs nothing
        val root = client.copy(query, variables, AniListSession.token, KeptMillis) ?: client.query(query, variables, AniListSession.token, phone = true) ?: return null
        return read(kind, root.optJSONObject("Page"))
    }

    // The part of the question that asks for one kind: whether there is more, and the fields the kind needs
    private fun block(kind: SearchKind): String {
        val adult = AdultContent.queryArgument()
        val field = when (kind) {
            SearchKind.Anime -> "media(search: \$search, type: ANIME, sort: SEARCH_MATCH$adult) { $CardFields }"
            SearchKind.Manga -> "media(search: \$search, type: MANGA, sort: SEARCH_MATCH$adult) { $CardFields }"
            SearchKind.Users -> "users(search: \$search, sort: SEARCH_MATCH) { id name avatar { large } }"
            SearchKind.Characters -> "characters(search: \$search, sort: SEARCH_MATCH) { $PersonFields }"
            SearchKind.Staff -> "staff(search: \$search, sort: SEARCH_MATCH) { $PersonFields }"
            SearchKind.Studios -> "studios(search: \$search, sort: SEARCH_MATCH) { id name }"
        }
        return "{ pageInfo { hasNextPage } $field }"
    }

    // Reads what one kind came with
    private fun read(kind: SearchKind, block: JSONObject?): SearchPage {
        val hasMore = block?.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true
        return when (kind) {
            SearchKind.Anime, SearchKind.Manga -> SearchPage(cards(objects(block?.optJSONArray("media"))), emptyList(), emptyList(), emptyList(), hasMore)
            SearchKind.Users -> SearchPage(emptyList(), users(objects(block?.optJSONArray("users"))), emptyList(), emptyList(), hasMore)
            SearchKind.Characters -> SearchPage(emptyList(), emptyList(), people(objects(block?.optJSONArray("characters")), ProfileKind.Character), emptyList(), hasMore)
            SearchKind.Staff -> SearchPage(emptyList(), emptyList(), people(objects(block?.optJSONArray("staff")), ProfileKind.Staff), emptyList(), hasMore)
            SearchKind.Studios -> SearchPage(emptyList(), emptyList(), emptyList(), studios(objects(block?.optJSONArray("studios"))), hasMore)
        }
    }

    // The titles found, each once, with the kind of title and its year in the line under it
    private fun cards(nodes: List<JSONObject>): List<CardUi> =
        nodes.mapNotNull { AniShelvesParser.card(it) }.distinctBy { it.id }.map { card -> mapper.card(card, details = mapper.size(card)) }

    // The people found, the characters or the staff
    private fun people(nodes: List<JSONObject>, kind: ProfileKind): List<TitlePerson> =
        nodes.mapNotNull { person ->
            val id = person.optInt("id").takeIf { it > 0 } ?: return@mapNotNull null
            val name = person.optJSONObject("name")?.let { text(it, "userPreferred") } ?: return@mapNotNull null
            TitlePerson(name, person.optJSONObject("image")?.let { text(it, "large") }, null, null, "https://anilist.co/${kind.path}/$id", ProfileRef(kind, id))
        }

    // The users found, who follows whom does not matter in a search
    private fun users(nodes: List<JSONObject>): List<UserPerson> =
        nodes.mapNotNull { user ->
            val id = user.optInt("id").takeIf { it > 0 } ?: return@mapNotNull null
            UserPerson(id, text(user, "name") ?: return@mapNotNull null, user.optJSONObject("avatar")?.let { text(it, "large") }, followsYou = false, followed = false)
        }

    // The studios found
    private fun studios(nodes: List<JSONObject>): List<UserStudio> =
        nodes.mapNotNull { studio ->
            val id = studio.optInt("id").takeIf { it > 0 } ?: return@mapNotNull null
            UserStudio(text(studio, "name") ?: return@mapNotNull null, ProfileRef(ProfileKind.Studio, id))
        }

    // Reads a JSON array as objects
    private fun objects(list: JSONArray?): List<JSONObject> = if (list == null) emptyList() else (0 until list.length()).mapNotNull { list.optJSONObject(it) }

    // Reads a text, null when it is missing or empty
    private fun text(json: JSONObject, key: String): String? = if (json.isNull(key)) null else json.optString(key).takeIf { it.isNotBlank() && it != "null" }

    private companion object {
        // How many of a kind come in its block, and how many a page of its whole list has
        const val PreviewSize = 10
        const val PageSize = 25

        // How long what a search found is kept on the phone and used again, ten minutes
        const val KeptMillis = 10L * 60L * 1000L

        // A title needs less here than on the shelves: the cover that is not the biggest and no wide picture, as in the lists of a person
        val CardFields = AniShelvesParser.CardFields.replace("bannerImage ", "").replace("coverImage { extraLarge large }", "coverImage { large }")
        const val PersonFields = "id name { userPreferred } image { large }"
    }
}
