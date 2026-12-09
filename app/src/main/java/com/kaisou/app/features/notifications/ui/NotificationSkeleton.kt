package com.kaisou.app.features.notifications.ui

// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
// Material 3 components
import androidx.compose.material3.MaterialTheme
// Compose runtime
import androidx.compose.runtime.Composable
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
// Project resources
import com.kaisou.app.core.designsystem.components.ComponentDimens
import com.kaisou.app.core.designsystem.components.SkeletonHost
import com.kaisou.app.core.designsystem.components.skeleton
import com.kaisou.app.core.designsystem.theme.KaisouTheme

// The placeholder of the cards of the notifications: the round picture and the lines of the sentence and of the time, in the card
@Composable
internal fun NotificationSkeleton(rows: Int, modifier: Modifier = Modifier) {
    val dimens = KaisouTheme.dimens

    SkeletonHost(modifier = modifier.fillMaxWidth().padding(horizontal = dimens.screenPadding)) {
        Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
            repeat(rows) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .background(KaisouTheme.colors.elevated)
                        .padding(dimens.spaceMedium),
                    horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(NotificationDimens.Avatar).skeleton(CircleShape))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dimens.spaceExtraSmall)) {
                        Box(modifier = Modifier.fillMaxWidth(NotificationDimens.SkeletonSentenceFraction).height(ComponentDimens.SkeletonLineHeight).skeleton())
                        Box(modifier = Modifier.fillMaxWidth(NotificationDimens.SkeletonSentenceEndFraction).height(ComponentDimens.SkeletonLineHeight).skeleton())
                        Box(modifier = Modifier.fillMaxWidth(NotificationDimens.SkeletonTimeFraction).height(ComponentDimens.SkeletonLineHeight).skeleton())
                    }
                }
            }
        }
    }
}
