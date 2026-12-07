package com.kaisou.app.features.user.ui.components

// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
// Material 3 components
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
// Images
import coil3.compose.AsyncImage
// Numbers
import java.text.NumberFormat
import java.util.Locale
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.components.SkeletonHost
import com.kaisou.app.core.designsystem.components.skeleton
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.profile.data.ProfileKind
import com.kaisou.app.features.profile.data.ProfileRef
import com.kaisou.app.features.title.data.Load
import com.kaisou.app.features.title.ui.TitleDimens
import com.kaisou.app.features.title.ui.components.DetailsError
import com.kaisou.app.features.user.data.StatEntry
import com.kaisou.app.features.user.data.StatSection
import com.kaisou.app.features.user.data.StatSort
import com.kaisou.app.features.user.ui.UserDimens
import com.kaisou.app.features.user.ui.UserStatsViewModel

// Minutes in an hour and in a day
private const val HourMinutes = 60
private const val DayMinutes = 1440

// One picture behind an entry: the cover of a title or the face of a character, and what touching it opens
private class StatPicture(val image: String?, val name: String, val open: () -> Unit)

// The entries of the section that is open: the choice of the order, a card for each and more of them as the end comes
internal fun LazyListScope.statEntryItems(
    page: StatsPage,
    viewModel: UserStatsViewModel,
    color: String?,
    allows: (Boolean) -> Boolean,
    onOpenTitle: (Int) -> Unit,
    onOpenProfile: (ProfileRef) -> Unit
) {
    val manga = viewModel.manga
    val section = viewModel.section
    val load = page.entries

    // The choice of the order stays on the page while a new order comes
    item(key = "stats-order") { StatOrder(viewModel, color) }
    if (load is Load.Failed) {
        item(key = "stats-entries-error") { DetailsError(onRetry = viewModel::ensureLoaded) }
        return
    }
    val found = (load as? Load.Done)?.value
    if (found == null) {
        item(key = "stats-entries-loading") { EntriesSkeleton() }
        return
    }
    if (found.isEmpty()) {
        item(key = "stats-entries-empty") { EmptyList(onClear = null, modifier = Modifier.fillParentMaxHeight(UserDimens.EmptyShare)) }
        return
    }
    val faces = section == StatSection.VoiceActors && viewModel.showCharacters
    val shown = found.take(viewModel.shown)
    itemsIndexed(shown, key = { _, entry -> "stats-entry-${section.name}-$manga-${viewModel.sort}-${entry.id}" }) { index, entry ->
        // The pictures of a group of entries are asked together when one of the group comes to the screen
        val start = index - index % UserDimens.StatEntriesStep
        val group = found.drop(start).take(UserDimens.StatEntriesStep)
        LaunchedEffect(group.first().id, viewModel.sort, faces) { viewModel.askPictures(group, faces) }
        val pictures = if (faces) {
            entry.characters.take(UserDimens.StatCovers).mapNotNull { id -> page.characters[id]?.let { person -> StatPicture(person.image, person.name) { person.ref?.let(onOpenProfile) } } }
        } else {
            entry.titles.take(UserDimens.StatCovers).mapNotNull { id -> page.titles[id]?.takeIf { allows(it.rating.adult) }?.let { card -> StatPicture(card.imageUrl, card.title) { onOpenTitle(id) } } }
        }
        val profile = when (section) {
            StatSection.VoiceActors, StatSection.Staff -> ProfileRef(ProfileKind.Staff, entry.id)
            StatSection.Studios -> ProfileRef(ProfileKind.Studio, entry.id)
            else -> null
        }
        val person = section == StatSection.VoiceActors || section == StatSection.Staff
        EntryCard(index + 1, entry, person, manga, pictures, color, onOpen = profile?.let { ref -> { onOpenProfile(ref) } })
    }
    if (shown.size < found.size) item(key = "stats-more") {
        LaunchedEffect(shown.size) { viewModel.more() }
        Spacer(modifier = Modifier.height(KaisouTheme.dimens.spaceLarge))
    }
}

// The order of the entries and, for the voice actors, whether their titles or their characters stand behind them
@Composable
private fun StatOrder(viewModel: UserStatsViewModel, color: String?) {
    val dimens = KaisouTheme.dimens
    val track = KaisouTheme.colors.elevated
    val orders = listOf(R.string.user_titles, R.string.user_mean_score, if (viewModel.manga) R.string.user_stats_chapters else R.string.user_stats_hours).map { stringResource(it) }

    Column(modifier = Modifier.padding(horizontal = dimens.screenPadding).padding(top = dimens.spaceMedium), verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
        StatSegments(orders, viewModel.sort.ordinal, color, track) { viewModel.pickSort(StatSort.entries[it]) }
        if (viewModel.section == StatSection.VoiceActors) {
            val pictures = listOf(R.string.user_stats_show_titles, R.string.user_stats_show_characters).map { stringResource(it) }
            StatSegments(pictures, if (viewModel.showCharacters) 1 else 0, color, track) { viewModel.showCharacters = it == 1 }
        }
    }
}

// The card of an entry: its place and name, its three numbers and the pictures behind it
@Composable
private fun EntryCard(rank: Int, entry: StatEntry, person: Boolean, manga: Boolean, pictures: List<StatPicture>, color: String?, onOpen: (() -> Unit)?) {
    val dimens = KaisouTheme.dimens
    val whole = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val decimal = remember { NumberFormat.getNumberInstance(Locale.getDefault()).apply { minimumFractionDigits = 1; maximumFractionDigits = 1 } }
    val accent = profileColor(color) ?: MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenPadding)
            .padding(top = dimens.spaceMedium)
            .clip(MaterialTheme.shapes.medium)
            .background(KaisouTheme.colors.elevated)
            .then(if (onOpen != null) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier)
            .padding(dimens.spaceMedium),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceMedium)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium)) {
            if (person) {
                Box(modifier = Modifier.size(UserDimens.StatFace).clip(CircleShape).background(KaisouTheme.colors.skeleton), contentAlignment = Alignment.Center) {
                    if (entry.image != null) {
                        AsyncImage(model = entry.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Text(text = entry.name.take(1), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Text(
                text = entry.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(text = stringResource(R.string.user_stats_rank, rank), style = MaterialTheme.typography.titleSmall, color = accent)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
            EntryNumber(whole.format(entry.count), R.string.user_stats_count, Modifier.weight(1f))
            EntryNumber(decimal.format(entry.meanScore), R.string.user_stats_mean, Modifier.weight(1f))
            if (manga) {
                EntryNumber(whole.format(entry.amount), R.string.user_stats_chapters_read, Modifier.weight(1f))
            } else {
                EntryNumber(watched(entry.amount), R.string.user_stats_time, Modifier.weight(1f))
            }
        }
        if (pictures.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
                pictures.forEach { picture ->
                    AsyncImage(
                        model = picture.image,
                        contentDescription = picture.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(UserDimens.StatCoverRatio)
                            .clip(MaterialTheme.shapes.small)
                            .background(KaisouTheme.colors.skeleton)
                            .clickable(role = Role.Button, onClick = picture.open)
                    )
                }

                // Empty places keep the pictures the same size when there are few
                repeat(UserDimens.StatCovers - pictures.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

// A number of an entry over what it counts
@Composable
private fun EntryNumber(value: String, label: Int, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(text = value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground, maxLines = 1)
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// A time watched in its two largest parts, like 55 days and 1 hour
@Composable
private fun watched(minutes: Int): String = when {
    minutes >= DayMinutes -> stringResource(R.string.user_stats_days_hours, minutes / DayMinutes, minutes % DayMinutes / HourMinutes)
    minutes >= HourMinutes -> stringResource(R.string.user_stats_hours_minutes, minutes / HourMinutes, minutes % HourMinutes)
    else -> stringResource(R.string.user_stats_minutes, minutes)
}

// Placeholders of the cards while a section is asked
@Composable
private fun EntriesSkeleton() {
    val dimens = KaisouTheme.dimens

    SkeletonHost(modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.screenPadding).padding(top = TitleDimens.BlockTop)) {
        repeat(UserDimens.StatSkeletonRows) {
            Box(modifier = Modifier.fillMaxWidth().height(UserDimens.StatEntrySkeleton).skeleton(MaterialTheme.shapes.medium))
            Spacer(modifier = Modifier.height(dimens.spaceMedium))
        }
    }
}
