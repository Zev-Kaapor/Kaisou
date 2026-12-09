package com.kaisou.app.features.notifications.data

// JSON
import org.json.JSONArray
import org.json.JSONObject
// Project resources
import com.kaisou.app.core.anilist.AniListClient
import com.kaisou.app.core.auth.AniListSession
import com.kaisou.app.core.language.AppLanguage
import com.kaisou.app.core.translation.GoogleTranslator
import com.kaisou.app.features.profile.data.ProfileKind
import com.kaisou.app.features.profile.data.ProfileRef

// Asks AniList for the notifications of the user, a page of one filter at a time, and for the count of the ones not seen
class NotificationRepository {
    private val client = AniListClient()

    // A page of the notifications of some kinds, all of them when none is given, newest first, null when AniList could not be reached
    suspend fun page(kinds: List<NotificationKind>, page: Int, copy: Boolean = false): NotificationPage? {
        val variables = JSONObject().put("page", page)
        kinds.takeIf { it.isNotEmpty() }?.let { variables.put("types", JSONArray(it.map { kind -> kind.api })) }
        val root = client.copyOrAsk(PageQuery, variables, AniListSession.token, copy)?.optJSONObject("Page") ?: return null
        val list = root.optJSONArray("notifications") ?: return null
        val items = (0 until list.length()).mapNotNull { list.optJSONObject(it) }.mapNotNull(::notification)

        // The copy on the phone comes at once as AniList wrote it, and the words of the moderators are translated when it is asked
        return NotificationPage(items = if (copy) items else translated(items), hasMore = root.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true)
    }

    // Puts the words of the moderators in the language of the app all in one go, unchanged when it is the language of AniList or it fails
    private suspend fun translated(items: List<NotificationUi>): List<NotificationUi> {
        val texts = items.mapNotNull { it.detail }.distinct()
        if (!AppLanguage.needsTranslation || texts.isEmpty()) return items
        val done = texts.zip(GoogleTranslator.translateLines(texts, AppLanguage.translationCode)).toMap()
        return items.map { item -> item.detail?.let { item.copy(detail = done[it] ?: it) } ?: item }
    }

    // The latest notifications and how many were not seen, for the look in the background, which does not wait for the limit, null when it did not go
    suspend fun latest(): LatestNotifications? {
        val root = client.query(LatestQuery, JSONObject(), AniListSession.token, keep = false, patient = false) ?: return null
        val list = root.optJSONObject("Page")?.optJSONArray("notifications") ?: return null
        return LatestNotifications(
            items = (0 until list.length()).mapNotNull { list.optJSONObject(it) }.mapNotNull(::notification),
            unread = root.optJSONObject("Viewer")?.optInt("unreadNotificationCount") ?: 0
        )
    }

    // Tells AniList that the user saw everything, which zeroes the count, true when it did
    suspend fun markAllRead(): Boolean = client.query(ResetQuery, JSONObject(), AniListSession.token, keep = false) != null

    // How many notifications the user has not seen, null when AniList could not be reached
    suspend fun unreadCount(): Int? =
        client.query(CountQuery, JSONObject(), AniListSession.token, keep = false)?.optJSONObject("Viewer")?.optInt("unreadNotificationCount")

    // Reads one notification, null for a kind this version does not know
    private fun notification(json: JSONObject): NotificationUi? {
        val kind = NotificationKind.of(json.optString("type")) ?: return null
        val user = json.optJSONObject("user")
        val media = json.optJSONObject("media")
        val thread = json.optJSONObject("thread")
        val staff = json.optJSONObject("staff")
        val character = json.optJSONObject("character")
        val person = when {
            staff != null -> ProfileRef(ProfileKind.Staff, staff.optInt("id"))
            character != null -> ProfileRef(ProfileKind.Character, character.optInt("id"))
            else -> null
        }
        return NotificationUi(
            id = json.optInt("id"),
            kind = kind,
            createdAt = json.optLong("createdAt"),
            userId = user?.optInt("id")?.takeIf { it > 0 },
            userName = user?.let { text(it, "name") },
            avatar = user?.optJSONObject("avatar")?.let { text(it, "large") },
            mediaId = (media?.optInt("id") ?: json.optInt("mediaId")).takeIf { it > 0 },
            title = text(media?.optJSONObject("title"), "userPreferred")
                ?: text(thread, "title")
                ?: text(staff?.optJSONObject("name"), "userPreferred")
                ?: text(character?.optJSONObject("name"), "userPreferred")
                ?: text(json, "deletedMediaTitle")
                ?: text(json, "submittedTitle"),
            cover = media?.optJSONObject("coverImage")?.let { text(it, "large") },
            adult = media?.optBoolean("isAdult") == true,
            episode = json.optInt("episode").takeIf { it > 0 },
            activityId = json.optInt("activityId").takeIf { it > 0 },
            threadId = (thread?.optInt("id") ?: json.optInt("threadId")).takeIf { it > 0 },
            commentId = json.optInt("commentId").takeIf { it > 0 },
            person = person?.takeIf { it.id > 0 },
            status = text(json, "status"),
            detail = text(json, "notes") ?: text(json, "reason")
        )
    }

    // A text of an object, null when it is missing or empty
    private fun text(json: JSONObject?, key: String): String? = json?.optString(key)?.takeIf { it.isNotBlank() && it != "null" }

    private companion object {
        // How many come in a page
        const val PageSize = 25

        // What each kind brings besides its number, its kind and its time
        const val UserFields = "user { id name avatar { large } }"
        const val MediaFields = "media { id isAdult title { userPreferred } coverImage { large } }"
        const val ActivityFields = "activityId $UserFields"
        const val CommentFields = "commentId thread { id title } $UserFields"

        // One block of the question for each kind of notification, as AniList asks the fields kind by kind
        val Kinds = listOf(
            "AiringNotification" to "episode $MediaFields",
            "FollowingNotification" to UserFields,
            "ActivityMessageNotification" to ActivityFields,
            "ActivityMentionNotification" to ActivityFields,
            "ActivityReplyNotification" to ActivityFields,
            "ActivityReplySubscribedNotification" to ActivityFields,
            "ActivityLikeNotification" to ActivityFields,
            "ActivityReplyLikeNotification" to ActivityFields,
            "ThreadCommentMentionNotification" to CommentFields,
            "ThreadCommentReplyNotification" to CommentFields,
            "ThreadCommentSubscribedNotification" to CommentFields,
            "ThreadCommentLikeNotification" to CommentFields,
            "ThreadLikeNotification" to "threadId thread { id title } $UserFields",
            "RelatedMediaAdditionNotification" to MediaFields,
            "MediaDataChangeNotification" to "reason $MediaFields",
            "MediaMergeNotification" to "reason $MediaFields",
            "MediaDeletionNotification" to "deletedMediaTitle reason",
            "MediaSubmissionUpdateNotification" to "status notes submittedTitle $MediaFields",
            "StaffSubmissionUpdateNotification" to "status notes staff { id name { userPreferred } }",
            "CharacterSubmissionUpdateNotification" to "status notes character { id name { userPreferred } }"
        ).joinToString(" ") { (type, fields) -> "... on $type { id type createdAt $fields }" }

        // A page of the notifications, all of them or only the kinds asked
        val PageQuery = "query (\$page: Int, \$types: [NotificationType]) { Page(page: \$page, perPage: $PageSize) { pageInfo { hasNextPage } " +
            "notifications(type_in: \$types) { $Kinds } } }"

        // The latest page of all the kinds with the count of the ones not seen, which are two questions of the limit
        val LatestQuery = "query { Page(perPage: $PageSize) { notifications { $Kinds } } Viewer { unreadNotificationCount } }"

        // Asking for the notifications with the reset on is how AniList is told that the user saw them all
        const val ResetQuery = "query { Page(perPage: 1) { notifications(resetNotificationCount: true) { __typename } } }"

        // The count of the ones not seen
        const val CountQuery = "query { Viewer { unreadNotificationCount } }"
    }
}
