package com.kaisou.app.features.user.data

// Android resources
import androidx.annotation.StringRes
// Java time
import java.time.LocalDate
// Project resources
import com.kaisou.app.R
import com.kaisou.app.features.home.data.CardUi
import com.kaisou.app.features.profile.data.ProfileRef
import com.kaisou.app.features.title.data.TitlePerson

// What a user has done with anime or manga: how many titles, how much of them, and the mean score from 0 to 100
data class UserTotals(val count: Int, val amount: Double, val meanScore: Double)

// How much a user did on a day, and the level AniList gives it from 1 up, which says how strong the day is painted
data class ActivityDay(val date: LocalDate, val amount: Int, val level: Int)

// A genre and how many titles of it the user has
data class UserGenre(val name: String, val count: Int)

// A studio the user has as a favourite, which opens its page
data class UserStudio(val name: String, val ref: ProfileRef)

// Something the person did lately: a title moved on their list with its card and time, or a text with its likes and comments
data class UserActivity(
    val id: Int,
    val text: String,
    val card: CardUi?,
    val createdAt: Long,
    val likeCount: Int = 0,
    val replyCount: Int = 0,
    val isLiked: Boolean = false,
    val isSubscribed: Boolean = false,
    // Who sent it when it is a message left on the page of the person
    val from: String? = null,
    val fromAvatar: String? = null,
    // The words as AniList has them, with all their marks, for when the activity is opened whole
    val full: String = "",
    // Whether the message was sent by the person, so the name is of who got it
    val outgoing: Boolean = false,
    // The number of who did it on AniList, to know if it is the user's own
    val authorId: Int = 0
)

// A message a person sent to another on their page, with who got it, what it says, and its likes and answers
data class UserMessage(
    val id: Int,
    val recipient: String,
    val avatar: String?,
    val text: String,
    val createdAt: Long,
    val likeCount: Int,
    val replyCount: Int,
    val isLiked: Boolean = false,
    val isSubscribed: Boolean = false
)

// A page of the messages a person sent, and whether there are more
class UserMessagesPage(val messages: List<UserMessage>, val hasMore: Boolean)

// What comes after the page of a person: the last things they did and how many follow them and how many they follow
class UserTail(val recent: List<UserActivity>, val followers: Int, val following: Int)

// A page of what the person did, and whether there are more
class UserActivityPage(val items: List<UserActivity>, val hasMore: Boolean)

// The kinds of favourites a person has, with the name of the kind in the address and in the question, and the title of its page
enum class FavouriteKind(val path: String, @StringRes val title: Int) {
    Anime("anime", R.string.user_fav_anime),
    Manga("manga", R.string.user_fav_manga),
    Characters("characters", R.string.user_fav_characters),
    Staff("staff", R.string.user_fav_staff),
    Studios("studios", R.string.user_fav_studios);

    // Finds a kind by its path
    companion object {
        // Gives the kind of a path, anime when it is not known
        fun of(path: String?): FavouriteKind = entries.firstOrNull { it.path == path } ?: Anime
    }
}

// Which people of a person are listed, the ones they follow or the ones that follow them, with the name AniList and the address use
enum class PeopleKind(val path: String, @StringRes val title: Int) {
    Following("following", R.string.user_stat_following),
    Followers("followers", R.string.user_stat_followers);

    // Finds a kind by its name
    companion object {
        // Gives the kind of a name, the ones they follow when it is not known
        fun of(path: String?): PeopleKind = entries.firstOrNull { it.path == path } ?: Following
    }
}

// A person in a list of people, with whether they follow the user and whether the user follows them
data class UserPerson(val id: Int, val name: String, val avatar: String?, val followsYou: Boolean, val followed: Boolean)

// A page of a list of people and whether there are more
class PeoplePage(val people: List<UserPerson>, val hasMore: Boolean)

// A page of the favourites of one kind: the titles, the people or the studios, whichever the kind is, and whether there are more
class FavouritesPage(val cards: List<CardUi>, val people: List<TitlePerson>, val studios: List<UserStudio>, val hasMore: Boolean)

// What the user has as favourites, each kind apart, and the kinds that have more than came, which have the arrow to the whole list
data class UserFavourites(
    val anime: List<CardUi>,
    val manga: List<CardUi>,
    val characters: List<TitlePerson>,
    val staff: List<TitlePerson>,
    val studios: List<UserStudio>,
    val more: Set<FavouriteKind> = emptySet()
)

// The page of a person of AniList: who they are, what they say, whether the user follows them, totals, days, genres and favourites
data class UserUi(
    val id: Int,
    val name: String,
    val joinedYear: Int?,
    // The names they had before, the newest first
    val previousNames: List<String>,
    val avatar: String?,
    val banner: String?,
    // The color chosen for the profile, a name AniList has or a code, null when not known
    val color: String?,
    val about: String,
    val badge: String?,
    val isSelf: Boolean,
    val isFollowing: Boolean,
    val isFollower: Boolean,
    val siteUrl: String?,
    val anime: UserTotals,
    val manga: UserTotals,
    val activity: List<ActivityDay>,
    val animeGenres: List<UserGenre>,
    val mangaGenres: List<UserGenre>,
    val favourites: UserFavourites
)
