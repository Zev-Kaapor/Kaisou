package com.kaisou.app.features.user.ui.components

// Compose animation
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
// Material 3 components
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.max
// Numbers and countries
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.components.SkeletonHost
import com.kaisou.app.core.designsystem.components.skeleton
import com.kaisou.app.core.designsystem.theme.KaisouMotion
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.home.data.CardUi
import com.kaisou.app.features.profile.data.ProfileRef
import com.kaisou.app.features.title.data.Load
import com.kaisou.app.features.title.data.TitlePerson
import com.kaisou.app.features.title.ui.TitleDimens
import com.kaisou.app.features.title.ui.components.BlockTitle
import com.kaisou.app.features.title.ui.components.DetailsError
import com.kaisou.app.features.user.data.KindStats
import com.kaisou.app.features.user.data.ListTabs
import com.kaisou.app.features.user.data.StatBucket
import com.kaisou.app.features.user.data.StatEntry
import com.kaisou.app.features.user.data.StatSection
import com.kaisou.app.features.user.data.UserStats
import com.kaisou.app.features.user.ui.UserDimens
import com.kaisou.app.features.user.ui.UserStatsViewModel

// Minutes in an hour and in a day
private const val MinutesPerHour = 60.0
private const val MinutesPerDay = 1440.0

// What a chart of bars can measure in each part
private enum class StatMeasure { Titles, Amount, Score }

// What the section of the statistics shows: the overview, the entries of the section that is open and what stands behind them
class StatsPage(val overview: Load<UserStats>, val entries: Load<List<StatEntry>>?, val titles: Map<Int, CardUi>, val characters: Map<Int, TitlePerson>)

// The statistics of a person: the switch of the kind, the choice of the section and what that section has
fun LazyListScope.userStatsItems(
    page: StatsPage,
    viewModel: UserStatsViewModel,
    color: String?,
    allows: (Boolean) -> Boolean,
    onOpenTitle: (Int) -> Unit,
    onOpenProfile: (ProfileRef) -> Unit
) {
    val manga = viewModel.manga
    val section = viewModel.section
    item(key = "stats-kind") {
        val (fill, onFill) = statFill(color)
        Column(modifier = Modifier.fillMaxWidth().padding(top = TitleDimens.BlockTop)) {
            KindSwitch(manga, viewModel::pickKind, Modifier.fillMaxWidth().padding(horizontal = KaisouTheme.dimens.screenPadding), fill, onFill)
            StatSections(manga, section, color) { viewModel.section = it }
        }
    }
    if (section == StatSection.Overview) {
        overviewItems(page.overview, manga, color, viewModel::ensureLoaded)
    } else {
        statEntryItems(page, viewModel, color, allows, onOpenTitle, onOpenProfile)
    }
}

// The sections of the statistics as pills in a row that slides, the manga not having the ones about the voices and the studios
@Composable
private fun StatSections(manga: Boolean, open: StatSection, color: String?, onPick: (StatSection) -> Unit) {
    val dimens = KaisouTheme.dimens

    Row(
        modifier = Modifier.fillMaxWidth().padding(top = dimens.spaceMedium).horizontalScroll(rememberScrollState()).padding(horizontal = dimens.screenPadding),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall)
    ) {
        StatSection.entries.filter { !manga || it.manga }.forEach { StatPill(stringResource(it.label), it == open, color) { onPick(it) } }
    }
}

// The color a picked choice is filled with, the one of the profile, and the color of what is written over it
@Composable
private fun statFill(color: String?): Pair<Color, Color> {
    val profile = profileColor(color)
    val onFill = if (profile != null && profile.luminance() > UserDimens.StatLightColor) KaisouTheme.colors.onLightFill else KaisouTheme.colors.onAccentFill
    return (profile ?: MaterialTheme.colorScheme.primary) to onFill
}

// A choice of a few things in one track with equal parts, which tells it apart from the sections
@Composable
internal fun StatSegments(options: List<String>, picked: Int, color: String?, track: Color, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val dimens = KaisouTheme.dimens
    val tint = statFill(color).first.copy(alpha = UserDimens.StatTint)

    Row(modifier = modifier.fillMaxWidth().clip(CircleShape).background(track).padding(UserDimens.SwitchPadding)) {
        options.forEachIndexed { index, option ->
            val selected = index == picked
            Text(
                text = option,
                style = if (selected) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodySmall,
                color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(if (selected) tint else Color.Transparent)
                    .selectable(selected = selected, role = Role.Tab) { onPick(index) }
                    .padding(vertical = dimens.spaceSmall)
            )
        }
    }
}

// A pill of a section, the open one filled with the color of the profile and with heavier letters
@Composable
internal fun StatPill(text: String, selected: Boolean, color: String?, onClick: () -> Unit) {
    val dimens = KaisouTheme.dimens
    val (fill, onFill) = statFill(color)

    Text(
        text = text,
        style = if (selected) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodySmall,
        color = if (selected) onFill else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) fill else KaisouTheme.colors.elevated)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = dimens.spaceMedium, vertical = dimens.spaceSmall)
    )
}

// The overview: the totals and a card for each chart, in the color of the profile
private fun LazyListScope.overviewItems(state: Load<UserStats>, manga: Boolean, color: String?, onRetry: () -> Unit) {
    if (state is Load.Failed) {
        item(key = "stats-error") { DetailsError(onRetry = onRetry) }
        return
    }
    val stats = (state as? Load.Done)?.value
    if (stats == null) {
        item(key = "stats-loading") { StatsSkeleton() }
        return
    }
    val kind = if (manga) stats.manga else stats.anime
    item(key = "stats-totals-$manga") { Totals(kind, manga, color) }
    val amount = if (manga) R.string.user_stats_chapters else R.string.user_stats_hours
    barsItem("scores", manga, R.string.user_stats_score, kind.scores, amount, color, measures = listOf(StatMeasure.Titles, StatMeasure.Amount))
    barsItem("lengths", manga, if (manga) R.string.user_stats_chapter_count else R.string.user_stats_episode_count, kind.lengths, amount, color)
    item(key = "stats-formats-$manga") { SharesCard(R.string.user_stats_formats, formatShares(kind.formats)) }
    item(key = "stats-statuses-$manga") { SharesCard(R.string.user_stats_statuses, statusShares(kind.statuses, manga)) }
    item(key = "stats-countries-$manga") { SharesCard(R.string.user_stats_countries, countryShares(kind.countries)) }
    barsItem("released", manga, R.string.user_stats_release_year, kind.releaseYears, amount, color, fromEnd = true)
    barsItem("started", manga, if (manga) R.string.user_stats_read_year else R.string.user_stats_watch_year, kind.startYears, amount, color, fromEnd = true)
}

// Puts a chart of bars on the page, empty when it has no parts
private fun LazyListScope.barsItem(
    name: String,
    manga: Boolean,
    title: Int,
    buckets: List<StatBucket>,
    amount: Int,
    color: String?,
    measures: List<StatMeasure> = StatMeasure.entries,
    fromEnd: Boolean = false
) {
    item(key = "stats-$name-$manga") { BarsCard(title, buckets, measures, amount, manga, color, fromEnd) }
}

// A block of the statistics: its name over a card
@Composable
private fun StatsCard(title: Int, content: @Composable () -> Unit) {
    val dimens = KaisouTheme.dimens

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.screenPadding).padding(top = TitleDimens.BlockTop)) {
        BlockTitle(stringResource(title))
        Column(
            modifier = Modifier
                .padding(top = dimens.spaceSmall)
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(KaisouTheme.colors.elevated)
                .padding(dimens.spaceMedium)
        ) { content() }
    }
}

// The totals as tiles, three in a row, each number in the color of the profile over what it counts
@Composable
private fun Totals(kind: KindStats, manga: Boolean, color: String?) {
    val dimens = KaisouTheme.dimens
    val whole = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val decimal = remember { NumberFormat.getNumberInstance(Locale.getDefault()).apply { minimumFractionDigits = 1; maximumFractionDigits = 1 } }
    val accent = profileColor(color) ?: MaterialTheme.colorScheme.primary
    val tiles = if (manga) {
        listOf(
            R.string.user_total_manga to whole.format(kind.count),
            R.string.user_chapters_read to whole.format(kind.consumed),
            R.string.user_stats_volumes_read to whole.format(kind.volumes),
            R.string.user_stats_chapters_planned to whole.format(kind.planned),
            R.string.user_mean_score to decimal.format(kind.meanScore),
            R.string.user_stats_deviation to decimal.format(kind.deviation)
        )
    } else {
        listOf(
            R.string.user_total_anime to whole.format(kind.count),
            R.string.user_stats_episodes_watched to whole.format(kind.consumed),
            R.string.user_days_watched to decimal.format(kind.minutes / MinutesPerDay),
            R.string.user_stats_days_planned to decimal.format(kind.planned / MinutesPerDay),
            R.string.user_mean_score to decimal.format(kind.meanScore),
            R.string.user_stats_deviation to decimal.format(kind.deviation)
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.screenPadding).padding(top = TitleDimens.BlockTop),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)
    ) {
        tiles.chunked(UserDimens.StatTilesInRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
                row.forEach { (label, value) ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(UserDimens.StatTileHeight)
                            .clip(MaterialTheme.shapes.medium)
                            .background(KaisouTheme.colors.elevated)
                            .padding(dimens.spaceSmall),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(text = value, style = MaterialTheme.typography.titleMedium, color = accent, maxLines = 1)
                        Text(
                            text = stringResource(label),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

// A chart of bars with the choice of what they measure, the bars sliding sideways when they do not fit
@Composable
private fun BarsCard(title: Int, buckets: List<StatBucket>, measures: List<StatMeasure>, amount: Int, manga: Boolean, color: String?, fromEnd: Boolean) {
    val dimens = KaisouTheme.dimens
    var picked by rememberSaveable(title, manga) { mutableIntStateOf(0) }
    val measure = measures[picked.coerceIn(measures.indices)]
    val accent = profileColor(color) ?: MaterialTheme.colorScheme.primary
    val whole = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val decimal = remember { NumberFormat.getNumberInstance(Locale.getDefault()).apply { maximumFractionDigits = 1 } }
    val unknown = stringResource(R.string.user_stats_unknown_short)
    val values = buckets.map {
        when (measure) {
            StatMeasure.Titles -> it.count.toDouble()
            StatMeasure.Amount -> if (manga) it.amount.toDouble() else it.amount / MinutesPerHour
            StatMeasure.Score -> it.meanScore
        }
    }
    val top = values.maxOrNull()?.takeIf { it > 0 } ?: 1.0

    StatsCard(title) {
        val labels = measures.map {
            stringResource(
                when (it) {
                    StatMeasure.Titles -> R.string.user_titles
                    StatMeasure.Amount -> amount
                    StatMeasure.Score -> R.string.user_mean_score
                }
            )
        }
        StatSegments(labels, measures.indexOf(measure), color, MaterialTheme.colorScheme.background) { picked = it }
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            // With no bars the card keeps only the choice, with no room left under it
            if (buckets.isEmpty()) return@BoxWithConstraints

            // A few bars or short labels fit side by side, many years slide
            val fits = buckets.size <= UserDimens.StatBarsFitted
            val slot = maxWidth / buckets.size
            val width = if (fits) minOf(slot, UserDimens.StatBarSlotWidest) else max(UserDimens.StatBarSlot, slot)
            val slides = !fits && width * buckets.size > maxWidth
            val scroll = rememberScrollState(if (fromEnd) Int.MAX_VALUE else 0)

            // Bars that fit take no swipe, so the swipe still changes the section of the page
            Row(
                modifier = (if (slides) Modifier.horizontalScroll(scroll) else Modifier.fillMaxWidth()).padding(top = dimens.spaceMedium),
                horizontalArrangement = if (slides) Arrangement.Start else Arrangement.Center,
                verticalAlignment = Alignment.Bottom
            ) {
                buckets.forEachIndexed { index, bucket ->
                    val value = values[index]
                    Column(modifier = Modifier.width(width).padding(horizontal = UserDimens.StatBarGap), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (measure == StatMeasure.Score) decimal.format(value) else whole.format(value.roundToInt()),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            softWrap = false
                        )
                        GrowingBar((value / top).toFloat(), accent)
                        Text(
                            text = bucket.key ?: unknown,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(top = dimens.spaceExtraSmall)
                        )
                    }
                }
            }
        }
    }
}

// A bar that grows from the bottom to its share of the tallest, only measured again while it moves
@Composable
private fun GrowingBar(share: Float, color: Color) {
    val grown = remember { Animatable(0f) }
    LaunchedEffect(share) { grown.animateTo(share, tween(KaisouMotion.ExpandMillis)) }

    Box(modifier = Modifier.height(UserDimens.StatBarHeight).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Box(
            modifier = Modifier
                .widthIn(max = UserDimens.StatBarWidest)
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val height = maxOf((UserDimens.StatBarHeight.toPx() * grown.value).roundToInt(), UserDimens.StatBarMinimum.roundToPx())
                    val placed = measurable.measure(Constraints.fixed(constraints.maxWidth, height))
                    layout(placed.width, placed.height) { placed.place(0, 0) }
                }
                .clip(MaterialTheme.shapes.extraSmall)
                .background(color)
        )
    }
}

// A part of a whole, with its name, how many titles and its color
private class Share(val name: String, val count: Int, val color: Color)

// The formats with the names the app gives them
@Composable
private fun formatShares(buckets: List<StatBucket>): List<Share> {
    val keys = stringArrayResource(R.array.format_keys)
    val names = stringArrayResource(R.array.format_names)
    return shares(buckets) { key -> names.getOrNull(keys.indexOf(key)) }
}

// The states of the list, each with the color it has on the cards of the lists
@Composable
private fun statusShares(buckets: List<StatBucket>, manga: Boolean): List<Share> {
    val keys = stringArrayResource(R.array.title_list_keys)
    val names = stringArrayResource(if (manga) R.array.title_list_names_manga else R.array.title_list_names_anime)
    val palette = KaisouTheme.colors.chart
    val unknown = stringResource(R.string.user_stats_unknown)
    return buckets.map { Share(names.getOrNull(keys.indexOf(it.key)) ?: unknown, it.count, palette[ListTabs.StatusOrder.indexOf(it.key).coerceAtLeast(0) % palette.size]) }
}

// The countries with their names in the language of the phone
@Composable
private fun countryShares(buckets: List<StatBucket>): List<Share> =
    shares(buckets) { code -> runCatching { Locale.Builder().setRegion(code).build().displayCountry }.getOrNull() }

// Gives the parts their names and the colors of a chart in order
@Composable
private fun shares(buckets: List<StatBucket>, name: (String) -> String?): List<Share> {
    val palette = KaisouTheme.colors.chart
    val unknown = stringResource(R.string.user_stats_unknown)
    return buckets.mapIndexed { index, bucket ->
        Share(bucket.key?.let { name(it)?.takeIf(String::isNotBlank) ?: it } ?: unknown, bucket.count, palette[index % palette.size])
    }
}

// A card of parts of a whole: one bar split in them and under it each name with its count and percent
@Composable
private fun SharesCard(title: Int, parts: List<Share>) {
    val dimens = KaisouTheme.dimens
    val total = parts.sumOf { it.count }
    if (total == 0) {
        StatsCard(title) { Box(modifier = Modifier.fillMaxWidth().height(UserDimens.StatShareHeight).clip(CircleShape).background(KaisouTheme.colors.skeleton)) }
        return
    }
    val whole = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val percent = remember { NumberFormat.getPercentInstance(Locale.getDefault()) }

    StatsCard(title) {
        Row(
            modifier = Modifier.fillMaxWidth().height(UserDimens.StatShareHeight).clip(CircleShape),
            horizontalArrangement = Arrangement.spacedBy(UserDimens.StatBarGap)
        ) {
            parts.filter { it.count > 0 }.forEach { part ->
                Box(modifier = Modifier.weight(part.count.toFloat().coerceAtLeast(total * UserDimens.StatShareFloor)).fillMaxHeight().background(part.color))
            }
        }
        Column(modifier = Modifier.fillMaxWidth().padding(top = dimens.spaceMedium), verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
            parts.forEach { part ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
                    Box(modifier = Modifier.size(UserDimens.ListDot).clip(CircleShape).background(part.color))
                    Text(
                        text = part.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(text = whole.format(part.count), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
                    Text(
                        text = percent.format(part.count.toDouble() / total),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(UserDimens.StatPercentWidth)
                    )
                }
            }
        }
    }
}

// Placeholders of the tiles and of the first charts while the statistics are asked
@Composable
private fun StatsSkeleton() {
    val dimens = KaisouTheme.dimens

    SkeletonHost(modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.screenPadding).padding(top = TitleDimens.BlockTop)) {
        repeat(UserDimens.StatSkeletonRows) {
            Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
                repeat(UserDimens.StatTilesInRow) { Box(modifier = Modifier.weight(1f).height(UserDimens.StatTileHeight).skeleton(MaterialTheme.shapes.medium)) }
            }
            Spacer(modifier = Modifier.height(dimens.spaceSmall))
        }
        repeat(UserDimens.StatSkeletonRows) {
            Spacer(modifier = Modifier.height(TitleDimens.BlockTop))
            Box(modifier = Modifier.fillMaxWidth().height(UserDimens.StatBarHeight).skeleton(MaterialTheme.shapes.medium))
        }
    }
}
