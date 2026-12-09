package com.kaisou.app.features.search.data

// Android resources
import androidx.annotation.StringRes
// Project resources
import com.kaisou.app.R
import com.kaisou.app.features.home.data.CardUi
import com.kaisou.app.features.title.data.TitlePerson
import com.kaisou.app.features.user.data.UserPerson
import com.kaisou.app.features.user.data.UserStudio

// The kinds of result a search gives, in the order they show, with the name of the kind in the address and its title
enum class SearchKind(val path: String, @StringRes val title: Int) {
    Anime("anime", R.string.search_anime),
    Manga("manga", R.string.search_manga),
    Users("users", R.string.search_users),
    Characters("characters", R.string.search_characters),
    Staff("staff", R.string.search_staff),
    Studios("studios", R.string.search_studios);

    // Finds a kind by its path
    companion object {
        // Gives the kind of a path, anime when it is not known
        fun of(path: String?): SearchKind = entries.firstOrNull { it.path == path } ?: Anime
    }
}

// A page of the results of one kind: the titles, the people or the studios, whichever the kind is, and whether there are more
class SearchPage(
    val cards: List<CardUi>,
    val users: List<UserPerson>,
    val people: List<TitlePerson>,
    val studios: List<UserStudio>,
    val hasMore: Boolean
) {
    val isEmpty: Boolean get() = cards.isEmpty() && users.isEmpty() && people.isEmpty() && studios.isEmpty()
}
