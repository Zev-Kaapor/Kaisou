package com.kaisou.app.features.explore.ui

// Android annotations
import androidx.annotation.StringRes
// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
// Material 3 components
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
// Image loading
import coil3.compose.AsyncImage
// Java text
import java.text.NumberFormat
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.components.SkeletonHost
import com.kaisou.app.core.designsystem.components.skeleton
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.explore.data.RankedUi
import com.kaisou.app.features.home.ui.HomeDimens
import com.kaisou.app.features.home.ui.components.ShelfHeader

// A few rows of a ranking under its name, the first ones, with the arrow that opens all of it
@Composable
fun RankedPreview(@StringRes titleRes: Int, rows: List<RankedUi>, onOpenTitle: (Int) -> Unit, onSeeAll: () -> Unit, modifier: Modifier = Modifier) {
    val dimens = KaisouTheme.dimens

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
        ShelfHeader(titleRes = titleRes, onSeeAll = onSeeAll)
        rows.forEach { row -> RankedRow(row, onClick = { onOpenTitle(row.anilistId) }) }
    }
}

// A title of a ranking as the page of the top of AniList lays it: its place, then a card with the cover, the name, the genres and what it is
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RankedRow(item: RankedUi, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dimens = KaisouTheme.dimens
    val numbers = remember { NumberFormat.getInstance() }
    val separator = stringResource(R.string.home_card_separator)
    val users = stringResource(R.string.explore_rank_users, numbers.format(item.users))
    val facts = listOfNotNull(item.score?.let { stringResource(R.string.explore_rank_score, it) }, users).joinToString(separator)
    val details = listOf(item.size, item.season, item.status).filter { it.isNotBlank() }.joinToString(separator)

    Row(modifier = modifier.fillMaxWidth().padding(horizontal = dimens.screenPadding), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.explore_rank_number, item.rank),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.width(ExploreDimens.RankWidth)
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(MaterialTheme.shapes.medium)
                .background(KaisouTheme.colors.elevated)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(dimens.spaceSmall),
            horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium)
        ) {
            AsyncImage(
                model = item.cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(ExploreDimens.RankCoverWidth).aspectRatio(ExploreDimens.RankCoverRatio).clip(MaterialTheme.shapes.small)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dimens.spaceExtraSmall)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(dimens.spaceExtraSmall), maxLines = 1) {
                    item.genres.take(ExploreDimens.RankGenresMax).forEach { genre -> GenreTag(genre, item.color) }
                }
                Text(text = facts, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (details.isNotEmpty()) {
                    Text(text = details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// A genre as a small pill in the color of the cover, with words that are dark on a light color and light on a dark one
@Composable
private fun GenreTag(name: String, color: Int?) {
    val dimens = KaisouTheme.dimens
    val fill = color?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    val words = if (fill.luminance() > ExploreDimens.RankLightColor) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground

    Text(
        text = name,
        style = MaterialTheme.typography.labelSmall,
        color = words,
        maxLines = 1,
        modifier = Modifier.clip(CircleShape).background(fill).padding(horizontal = dimens.spaceSmall, vertical = ExploreDimens.RankTagPaddingVertical)
    )
}

// The place of a row that is still coming: the bar of the place, the card with its cover and the bars of the name, the genres and the lines
@Composable
fun RankedRowSkeleton(modifier: Modifier = Modifier) {
    val dimens = KaisouTheme.dimens
    val bar = MaterialTheme.shapes.extraSmall

    SkeletonHost(modifier = modifier.fillMaxWidth().padding(horizontal = dimens.screenPadding)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.width(ExploreDimens.RankWidth)) {
                Box(modifier = Modifier.fillMaxWidth(ExploreDimens.RankSkeletonPlace).height(HomeDimens.SkeletonLineHeight).skeleton(bar))
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(KaisouTheme.colors.elevated)
                    .padding(dimens.spaceSmall),
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium)
            ) {
                Box(modifier = Modifier.width(ExploreDimens.RankCoverWidth).aspectRatio(ExploreDimens.RankCoverRatio).skeleton(MaterialTheme.shapes.small))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dimens.spaceExtraSmall)) {
                    Box(modifier = Modifier.fillMaxWidth(HomeDimens.SkeletonTitleFraction).height(HomeDimens.SkeletonLineHeight).skeleton(bar))
                    Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceExtraSmall)) {
                        repeat(ExploreDimens.RankSkeletonTags) { Box(modifier = Modifier.size(ExploreDimens.RankSkeletonTagWidth, ExploreDimens.RankSkeletonTagHeight).skeleton(CircleShape)) }
                    }
                    Box(modifier = Modifier.fillMaxWidth(HomeDimens.SkeletonDetailsFraction).height(HomeDimens.SkeletonLineHeight).skeleton(bar))
                    Box(modifier = Modifier.fillMaxWidth(ExploreDimens.RankSkeletonDetails).height(HomeDimens.SkeletonLineHeight).skeleton(bar))
                }
            }
        }
    }
}

// The place of a ranking that is still coming: the bar of its name and a few rows
@Composable
fun RankedPreviewSkeleton(modifier: Modifier = Modifier) {
    val dimens = KaisouTheme.dimens

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
        SkeletonHost(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .padding(horizontal = dimens.screenPadding)
                    .size(HomeDimens.SkeletonShelfTitleWidth, HomeDimens.SkeletonShelfTitleHeight)
                    .skeleton(MaterialTheme.shapes.extraSmall)
            )
        }
        repeat(ExploreDimens.RankPreviewCount) { RankedRowSkeleton() }
    }
}
