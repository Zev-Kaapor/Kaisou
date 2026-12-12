package com.kaisou.app.features.notifications.data

// Android framework
import androidx.annotation.StringRes
// Project resources
import com.kaisou.app.R
import com.kaisou.app.features.profile.data.ProfileRef
import com.kaisou.app.features.settings.data.AdultContent

// The kinds of notification AniList sends, each with the name AniList gives it and the sentence that tells it
enum class NotificationKind(val api: String, @StringRes val text: Int) {
    Airing("AIRING", R.string.notif_airing),
    Following("FOLLOWING", R.string.notif_following),
    ActivityMessage("ACTIVITY_MESSAGE", R.string.notif_activity_message),
    ActivityMention("ACTIVITY_MENTION", R.string.notif_activity_mention),
    ActivityReply("ACTIVITY_REPLY", R.string.notif_activity_reply),
    ActivityReplySubscribed("ACTIVITY_REPLY_SUBSCRIBED", R.string.notif_activity_reply_subscribed),
    ActivityLike("ACTIVITY_LIKE", R.string.notif_activity_like),
    ActivityReplyLike("ACTIVITY_REPLY_LIKE", R.string.notif_activity_reply_like),
    ThreadCommentMention("THREAD_COMMENT_MENTION", R.string.notif_thread_comment_mention),
    ThreadCommentReply("THREAD_COMMENT_REPLY", R.string.notif_thread_comment_reply),
    ThreadSubscribed("THREAD_SUBSCRIBED", R.string.notif_thread_subscribed),
    ThreadCommentLike("THREAD_COMMENT_LIKE", R.string.notif_thread_comment_like),
    ThreadLike("THREAD_LIKE", R.string.notif_thread_like),
    RelatedMedia("RELATED_MEDIA_ADDITION", R.string.notif_related_media),
    MediaDataChange("MEDIA_DATA_CHANGE", R.string.notif_media_data_change),
    MediaMerge("MEDIA_MERGE", R.string.notif_media_merge),
    MediaDeletion("MEDIA_DELETION", R.string.notif_media_deletion),
    MediaSubmission("MEDIA_SUBMISSION_UPDATE", R.string.notif_submission),
    StaffSubmission("STAFF_SUBMISSION_UPDATE", R.string.notif_submission),
    CharacterSubmission("CHARACTER_SUBMISSION_UPDATE", R.string.notif_submission);

    // Finds a kind by the name AniList gives it, null for one this version does not know
    companion object {
        fun of(api: String?): NotificationKind? = entries.firstOrNull { it.api == api }
    }
}

// The kinds of news the user can turn on and off apart: what people did, the episodes that aired and what changed in the titles
enum class NotificationCategory { Activity, Airing, Titles }

// The category a kind belongs to
val NotificationKind.category: NotificationCategory
    get() = when (this) {
        NotificationKind.Airing -> NotificationCategory.Airing
        NotificationKind.RelatedMedia, NotificationKind.MediaDataChange, NotificationKind.MediaMerge, NotificationKind.MediaDeletion,
        NotificationKind.MediaSubmission, NotificationKind.StaffSubmission, NotificationKind.CharacterSubmission -> NotificationCategory.Titles
        else -> NotificationCategory.Activity
    }

// A notification as the screen shows it, with who or what it is about and where it leads
data class NotificationUi(
    val id: Int,
    val kind: NotificationKind,
    // When it happened, in seconds
    val createdAt: Long,
    val userId: Int? = null,
    val userName: String? = null,
    val avatar: String? = null,
    val mediaId: Int? = null,
    // The title, the thread or the person it speaks of, the one that fills the sentence
    val title: String? = null,
    val cover: String? = null,
    val adult: Boolean = false,
    val episode: Int? = null,
    val activityId: Int? = null,
    val threadId: Int? = null,
    val commentId: Int? = null,
    val person: ProfileRef? = null,
    // How a submission stands, as AniList names it, and the words of the moderators about it or a change, which can be translated
    val status: String? = null,
    val detail: String? = null
)

// What fills the sentence of a notification: the episode and the title for one that aired, the person and the title for the others
fun NotificationUi.sentenceArgs(): Array<Any> =
    if (kind == NotificationKind.Airing) arrayOf(episode ?: 0, title.orEmpty()) else arrayOf(userName.orEmpty(), title.orEmpty())

// A page of notifications and whether there are more
class NotificationPage(val items: List<NotificationUi>, val hasMore: Boolean)

// The latest notifications and how many of them the user has not seen, which is what the look in the background needs
class LatestNotifications(val items: List<NotificationUi>, val unread: Int) {
    // The unread ones the user can see: AniList counts the ones of titles the adult filter hides, which the list never shows
    val visibleUnread: Int get() = items.take(unread).count { AdultContent.allows(it.adult) } + (unread - items.size).coerceAtLeast(0)
}
