package com.kaisou.app.core.navigation

import java.net.URLEncoder

// The screens of the settings, which open over the tabs: the list of sections, and one route for each section by its name
const val SettingsRoute = "settings"
const val SettingsSectionArg = "section"
const val SettingsSectionRoute = "settings/{$SettingsSectionArg}"

// Builds the route of a section of the settings
fun settingsSectionRoute(section: String): String = "settings/$section"

// The page of a title, anime or manga, by its id on AniList
const val TitleIdArg = "id"
const val TitleRoute = "title/{$TitleIdArg}"

// Builds the route of the page of a title
fun titleRoute(id: Int): String = "title/$id"

// The page of a character, a person of the staff or a studio, by its kind and its id on AniList
const val ProfileKindArg = "kind"
const val ProfileRoute = "profile/{$ProfileKindArg}/{$TitleIdArg}"

// Builds the route of the page of a character, a person of the staff or a studio
fun profileRoute(kind: String, id: Int): String = "profile/$kind/$id"

// The page of a person of AniList, by their name
const val UserNameArg = "name"
const val UserRoute = "user/{$UserNameArg}"

// Builds the route of the page of a person of AniList, with their name made safe for the address
fun userRoute(name: String): String = "user/${URLEncoder.encode(name, Charsets.UTF_8.name()).replace("+", "%20")}"

// The whole list of one kind of favourites of a person, by their name and the name of the kind
const val UserFavouritesKindArg = "favouriteKind"
const val UserFavouritesEditArg = "edit"
const val UserFavouritesRoute = "user/{$UserNameArg}/favourites/{$UserFavouritesKindArg}?$UserFavouritesEditArg={$UserFavouritesEditArg}"

// Builds the route of the favourites of one kind of a person, opened ready to be edited when it is the list of the user
fun userFavouritesRoute(name: String, kind: String, edit: Boolean = false): String = "${userRoute(name)}/favourites/$kind?$UserFavouritesEditArg=$edit"

// The search, which opens from the Home, and the whole list of one kind of what it found, by the kind and the words
const val SearchRoute = "search"
const val SearchKindArg = "searchKind"
const val SearchWordsArg = "searchWords"
const val SearchListRoute = "search/{$SearchKindArg}/{$SearchWordsArg}"

// Builds the route of the whole list of one kind of result, with the words made safe for the address
fun searchListRoute(kind: String, words: String): String = "search/$kind/${URLEncoder.encode(words, Charsets.UTF_8.name()).replace("+", "%20")}"

// The whole ranking by score of anime or manga, which opens from the browser, by the kind
const val RankingKindArg = "rankingKind"
const val RankingRoute = "ranking/{$RankingKindArg}"

// Builds the route of the ranking of one kind
fun rankingRoute(kind: String): String = "ranking/$kind"

// All of a shelf, which opens from the arrow of the shelf, by the key that tells which one it is
const val ShelfKeyArg = "shelfKey"
const val ShelfRoute = "shelf/{$ShelfKeyArg}"

// Builds the route of the whole of a shelf
fun shelfRoute(key: String): String = "shelf/${URLEncoder.encode(key, Charsets.UTF_8.name())}"

// The notifications of the user, which open over the Home from the bell
const val NotificationsRoute = "notifications"

// The people a person follows or is followed by, by their id and which of the two
const val UserPeopleIdArg = "peopleId"
const val UserPeopleKindArg = "peopleKind"
const val UserPeopleRoute = "people/{$UserPeopleIdArg}/{$UserPeopleKindArg}"

// Builds the route of the people of a person
fun userPeopleRoute(id: Int, kind: String): String = "people/$id/$kind"

// The whole reviews or threads of a person, by their id and which of the two
const val UserFeedIdArg = "feedId"
const val UserFeedKindArg = "feedKind"
const val UserFeedRoute = "feed/{$UserFeedIdArg}/{$UserFeedKindArg}"

// Builds the route of the reviews or threads of a person
fun userFeedRoute(id: Int, kind: String): String = "feed/$id/$kind"

// The list of anime or of manga of a person, by their name, the kind of list and the tab of the state that opens first
const val UserListKindArg = "listKind"
const val UserListTabArg = "listTab"
const val UserListRoute = "user/{$UserNameArg}/lists/{$UserListKindArg}/{$UserListTabArg}"

// Builds the route of the list of a person, open on a tab of the anime or of the manga
fun userListRoute(name: String, manga: Boolean, tab: String): String =
    "${userRoute(name)}/lists/${if (manga) "manga" else "anime"}/${URLEncoder.encode(tab, Charsets.UTF_8.name()).replace("+", "%20")}"

// Everything a person did lately, by their name and their id on AniList
const val UserIdArg = "userId"
const val UserActivityRoute = "user/{$UserNameArg}/activity/{$UserIdArg}"

// Builds the route of everything a person did lately
fun userActivityRoute(name: String, id: Int): String = "${userRoute(name)}/activity/$id"

// One activity with its comments, by its number on AniList
const val ActivityIdArg = "activityId"
const val ActivityRoute = "activity/{$ActivityIdArg}"

// Builds the route of one activity
fun activityRoute(id: Int): String = "activity/$id"

// All the titles of a character, a person of the staff or a studio
const val ProfileTabArg = "tab"
const val ProfileMediaRoute = "profile/{$ProfileKindArg}/{$TitleIdArg}/media?$ProfileTabArg={$ProfileTabArg}"

// Builds the route of all the titles of a character, a person of the staff or a studio, on a tab
fun profileMediaRoute(kind: String, id: Int, tab: String): String = "profile/$kind/$id/media?$ProfileTabArg=$tab"

// All the voices of a character
const val ProfileVoicesRoute = "profile/{$ProfileKindArg}/{$TitleIdArg}/voices"

// Builds the route of all the voices of a character
fun profileVoicesRoute(kind: String, id: Int): String = "profile/$kind/$id/voices"

// All the characters or all the staff of a title
const val CastKindArg = "kind"
const val CastCharacters = "characters"
const val CastStaff = "staff"
const val CastRoute = "title/{$TitleIdArg}/cast/{$CastKindArg}"

// Builds the route of all the characters or all the staff of a title
fun castRoute(id: Int, staff: Boolean): String = "title/$id/cast/${if (staff) CastStaff else CastCharacters}"

// All the reviews of a title, and one review read whole, by its id on AniList
const val ReviewsRoute = "title/{$TitleIdArg}/reviews"
const val ReviewIdArg = "reviewId"
const val ReviewRoute = "review/{$ReviewIdArg}"

// Builds the route of all the reviews of a title
fun reviewsRoute(id: Int): String = "title/$id/reviews"

// Builds the route of one review
fun reviewRoute(id: Int): String = "review/$id"

// All the threads of the forum about a title, and one thread read whole, by its id on AniList
const val ThreadsRoute = "title/{$TitleIdArg}/threads"
const val ThreadIdArg = "threadId"
const val ThreadRoute = "thread/{$ThreadIdArg}"

// Builds the route of all the threads of a title
fun threadsRoute(id: Int): String = "title/$id/threads"

// Builds the route of one thread
fun threadRoute(id: Int): String = "thread/$id"

// All the covers of the volumes of a manga
const val CoversRoute = "title/{$TitleIdArg}/covers"

// Builds the route of all the covers of the volumes of a manga
fun coversRoute(id: Int): String = "title/$id/covers"

// The posters, backdrops and logos of an anime, with the kind that opens first
const val GalleryKindArg = "gallery"
const val GalleryRoute = "title/{$TitleIdArg}/gallery/{$GalleryKindArg}"

// Builds the route of the gallery of an anime, the kind being posters, backdrops or logos
fun galleryRoute(id: Int, kind: String): String = "title/$id/gallery/$kind"

// All the titles tied to a title, or its whole series in order, and whether it is a manga, which names the order
const val CardsKindArg = "kind"
const val CardsRelated = "related"
const val CardsOrder = "order"
const val CardsMangaArg = "manga"
const val CardsRoute = "title/{$TitleIdArg}/cards/{$CardsKindArg}?$CardsMangaArg={$CardsMangaArg}"

// Builds the route of the related titles or of the series of a title
fun cardsRoute(id: Int, order: Boolean, manga: Boolean): String = "title/$id/cards/${if (order) CardsOrder else CardsRelated}?$CardsMangaArg=$manga"

// All the news of a title: its id on AniList, the one on MyAnimeList (-1 for none) and whether it is a manga
const val NewsMalArg = "mal"
const val NewsMangaArg = "manga"
const val NewsRoute = "title/{$TitleIdArg}/news?$NewsMalArg={$NewsMalArg}&$NewsMangaArg={$NewsMangaArg}"

// Builds the route of the news of a title
fun newsRoute(id: Int, malId: Int?, manga: Boolean): String = "title/$id/news?$NewsMalArg=${malId ?: -1}&$NewsMangaArg=$manga"
