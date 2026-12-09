package com.kaisou.app.features.notifications.ui

// Android resources
import androidx.annotation.StringRes
// UI styling and utilities
import androidx.compose.ui.graphics.vector.ImageVector
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.features.notifications.data.NotificationKind

// The sections of the notifications, which the bar of the app shows, each with the kinds that belong to it and none meaning all of them
enum class NotificationTab(@StringRes val label: Int, val icon: ImageVector, val kinds: List<NotificationKind>) {
    All(R.string.notif_all, KaisouIcons.Bell, emptyList()),

    // What people did with what the user posted, in the activity and in the forum, and who started to follow them
    Activity(
        R.string.notif_activity,
        KaisouIcons.Heart,
        listOf(
            NotificationKind.ActivityMessage, NotificationKind.ActivityMention, NotificationKind.ActivityReply,
            NotificationKind.ActivityReplySubscribed, NotificationKind.ActivityLike, NotificationKind.ActivityReplyLike,
            NotificationKind.ThreadCommentMention, NotificationKind.ThreadCommentReply, NotificationKind.ThreadSubscribed,
            NotificationKind.ThreadCommentLike, NotificationKind.ThreadLike, NotificationKind.Following
        )
    ),
    Airing(R.string.notif_airing_tab, KaisouIcons.Calendar, listOf(NotificationKind.Airing)),

    // What changed in the titles on the site and the answers to what the user submitted
    Titles(
        R.string.notif_titles,
        KaisouIcons.Library,
        listOf(
            NotificationKind.RelatedMedia, NotificationKind.MediaDataChange, NotificationKind.MediaMerge, NotificationKind.MediaDeletion,
            NotificationKind.MediaSubmission, NotificationKind.StaffSubmission, NotificationKind.CharacterSubmission
        )
    )
}
