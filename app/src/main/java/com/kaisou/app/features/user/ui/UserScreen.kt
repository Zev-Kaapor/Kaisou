package com.kaisou.app.features.user.ui

// Android framework
import android.content.Intent
import java.text.NumberFormat
import java.util.Locale
// Compose layouts and gestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
// Material 3 components
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
// View model and images
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
// Project resources
import com.kaisou.app.R
import com.kaisou.app.features.settings.data.rememberAdultFilter
import com.kaisou.app.core.designsystem.theme.KaisouMotion
import com.kaisou.app.core.navigation.NavSections
import com.kaisou.app.core.navigation.NavSectionsHost
import com.kaisou.app.features.title.ui.TitleDimens
import com.kaisou.app.features.title.ui.components.EnterScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlinx.coroutines.launch
import android.content.ClipData
import android.content.ClipboardManager
import com.kaisou.app.core.browser.InAppBrowser
import com.kaisou.app.features.user.data.PeopleKind
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.painter.Painter
import com.kaisou.app.core.designsystem.components.ComponentDimens
import com.kaisou.app.core.designsystem.components.NewButton
import com.kaisou.app.core.designsystem.components.Toasts
import com.kaisou.app.core.designsystem.components.rememberNewButtonState
import com.kaisou.app.core.language.AppLanguage
import com.kaisou.app.core.designsystem.components.rememberKeptListState
import com.kaisou.app.core.designsystem.components.scrollIndicator
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.home.ui.HomeDimens
import com.kaisou.app.features.home.ui.components.HeaderAction
import com.kaisou.app.features.home.ui.components.HeaderPill
import com.kaisou.app.features.home.ui.components.EditorTexts
import com.kaisou.app.features.home.ui.components.StatusEditor
import com.kaisou.app.features.profile.data.ProfileRef
import com.kaisou.app.features.title.data.Load
import com.kaisou.app.features.title.ui.components.Chip
import com.kaisou.app.features.title.ui.components.TagTip
import com.kaisou.app.features.title.ui.components.DetailsError
import com.kaisou.app.features.user.ui.components.ActivityActions
import com.kaisou.app.features.user.ui.components.UserSkeleton
import com.kaisou.app.features.user.ui.components.profileColor
import com.kaisou.app.features.user.ui.components.userCommunityItems
import com.kaisou.app.features.user.ui.components.userListsItems
import com.kaisou.app.features.user.ui.components.StatsPage
import com.kaisou.app.features.user.ui.components.userStatsItems
import androidx.compose.runtime.LaunchedEffect
import com.kaisou.app.features.user.data.FavouriteKind
import com.kaisou.app.features.user.data.UserUi
import com.kaisou.app.features.user.ui.components.userOverviewItems

// The page of a person of AniList: the banner under back and share that turn into a solid bar, picture, name, follow and sections
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserScreen(
    onBack: () -> Unit,
    onOpenTitle: (Int) -> Unit,
    onOpenProfile: (ProfileRef) -> Unit,
    onOpenActivity: (name: String, id: Int) -> Unit,
    onOpenSingleActivity: (Int) -> Unit,
    onOpenFavourites: (name: String, kind: FavouriteKind) -> Unit,
    onEditFavourites: (name: String, kind: FavouriteKind) -> Unit,
    onOpenList: (name: String, manga: Boolean, tab: String) -> Unit,
    onOpenPeople: (id: Int, kind: PeopleKind) -> Unit,
    onOpenReview: (id: Int) -> Unit,
    onOpenThread: (id: Int) -> Unit,
    onOpenFeed: (id: Int, kind: CommunityKind) -> Unit,
    onOpenUser: (name: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UserViewModel = viewModel()
) {
    val dimens = KaisouTheme.dimens
    val state by viewModel.state.collectAsState()
    val recent by viewModel.recent.collectAsState()
    val allows = rememberAdultFilter()
    val counts by viewModel.counts.collectAsState()
    val translate by viewModel.translate.collectAsState()
    val translatedAbout by viewModel.about.collectAsState()
    val lists: UserListsViewModel = viewModel()
    val listsState by lists.state.collectAsState()
    val stats: UserStatsViewModel = viewModel()
    val statsState by stats.state.collectAsState()
    val statsEntries by stats.entries.collectAsState()
    val statsTitles by stats.titles.collectAsState()
    val statsCharacters by stats.characters.collectAsState()
    val community: UserCommunityViewModel = viewModel()

    // What the buttons of the messages in the community do: the heart and the bell here, the comments on the page of the message
    val messageActions = remember(community) {
        ActivityActions(isOwn = false, onLike = community.buttons::toggleLike, onFollow = community.buttons::toggleFollow, onOpenReplies = onOpenSingleActivity, onDelete = {})
    }
    val reviews by community.reviews.state.collectAsState()
    val threads by community.threads.state.collectAsState()
    val comments by community.comments.state.collectAsState()
    val messages by community.messages.state.collectAsState()
    val messageComposer by community.writer.composer.collectAsState()
    val listState = rememberKeptListState(viewModel.scroll)
    val newButton = rememberNewButtonState(listState)
    val context = LocalContext.current
    val user = (state as? Load.Done)?.value
    val density = LocalDensity.current
    var tab by viewModel::tab

    // Whether the button to send a message shows, only in the community of another person, and the room it takes at the end
    val canMessage = tab == UserTab.Community && user != null && community.writer.canWrite
    val buttonRoom = if (canMessage) ComponentDimens.NewButtonHeight + ComponentDimens.NewButtonBottom else 0.dp
    val scope = rememberCoroutineScope()

    // How far the items of the section that was just opened have come in, from nothing to all, and how far to the side they start
    var enter by remember { mutableFloatStateOf(1f) }
    var enterShift by remember { mutableFloatStateOf(0f) }

    // The sections go to the bar of the app while the page is there, and are taken from it when the page goes
    val barOwner = remember { Any() }
    DisposableEffect(barOwner) { onDispose { NavSectionsHost.clear(barOwner) } }
    val tabLabels = UserTab.entries.map { stringResource(it.label) }
    val statusBar = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()

    // The bar is clear over the banner and turns solid before the page gets under it, following the scroll
    val solidOffset = with(density) { (UserDimens.BannerHeight + statusBar).toPx() } * HomeDimens.HeaderSolidFraction
    val barProgress by remember(solidOffset) {
        derivedStateOf { if (listState.firstVisibleItemIndex > 0) 1f else (listState.firstVisibleItemScrollOffset / solidOffset).coerceIn(0f, 1f) }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
    ) {
        val shiftPx = with(density) { maxWidth.toPx() } * TitleDimens.SectionShift

        // Opens a section: its items slide in from the side it is on, the page stays where it is
        val openTab: (Int) -> Unit = { index ->
            if (index != tab.ordinal) {
                enterShift = if (index > tab.ordinal) shiftPx else -shiftPx
                enter = 0f
                tab = UserTab.entries[index]
                scope.launch { animate(0f, 1f, animationSpec = tween(KaisouMotion.ExpandMillis)) { value, _ -> enter = value } }
            }
        }

        // The lists and the statistics are asked for the first time their section is open
        LaunchedEffect(tab, stats.key) {
            if (tab == UserTab.Lists) lists.ensureLoaded()
            if (tab == UserTab.Stats) stats.ensureLoaded()
            if (tab == UserTab.Community) community.ensureLoaded()
        }

        // The section that is open is read here, in the composition, so the bar follows it when it changes
        val openIndex = tab.ordinal
        SideEffect { NavSectionsHost.show(barOwner, NavSections(tabLabels, UserTab.entries.map { it.icon }, openIndex), openTab) }

        // A swipe to the side opens the section next to this one, the rows that slide sideways keeping their own swipes
        val swipe by rememberUpdatedState { to: Int -> openTab((tab.ordinal + to).coerceIn(0, UserTab.entries.lastIndex)) }
        val swipeDistance = with(density) { UserDimens.SwipeDistance.toPx() }
        val swipes = Modifier.pointerInput(Unit) {
            var moved = 0f
            detectHorizontalDragGestures(
                onDragStart = { moved = 0f },
                onDragEnd = { if (abs(moved) > swipeDistance) swipe(if (moved < 0) 1 else -1) }
            ) { _, amount -> moved += amount }
        }

        LazyColumn(state = listState, modifier = Modifier.fillMaxSize().then(swipes).scrollIndicator(listState)) {
            when {
                user != null -> {
                    item(key = "header") { UserHeader(user, counts, bannerTop = statusBar, onFollow = viewModel::toggleFollow, onPeople = { onOpenPeople(user.id, it) }) }

                    // Each section shows its own blocks, which come in as it is opened
                    with(EnterScope(this, { enter }, { enterShift })) {
                        when (tab) {
                            UserTab.Overview -> userOverviewItems(
                                if (translate) user.copy(about = translatedAbout ?: user.about) else user,
                                recent,
                                onOpenTitle,
                                onOpenProfile,
                                onOpenActivity = { onOpenActivity(user.name, user.id) },
                                onOpenSingleActivity = onOpenSingleActivity,
                                onOpenFavourites = { onOpenFavourites(user.name, it) },
                                onEditFavourites = if (user.isSelf) ({ onEditFavourites(user.name, it) }) else null,
                                allows = allows
                            )
                            UserTab.Lists -> userListsItems(
                                state = listsState,
                                onOpenTitle = onOpenTitle,
                                onRetry = lists::ensureLoaded,
                                onOpenList = { manga, tab -> onOpenList(user.name, manga, tab) }
                            )
                            UserTab.Stats -> userStatsItems(
                                page = StatsPage(statsState, statsEntries[stats.key], statsTitles, statsCharacters),
                                viewModel = stats,
                                color = user.color,
                                allows = allows,
                                onOpenTitle = onOpenTitle,
                                onOpenProfile = onOpenProfile
                            )
                            UserTab.Community -> userCommunityItems(
                                reviews = reviews,
                                threads = threads,
                                comments = comments,
                                messages = messages,
                                allows = allows,
                                onOpenReview = onOpenReview,
                                onOpenThread = onOpenThread,
                                onOpenActivity = onOpenSingleActivity,
                                onOpenAll = { onOpenFeed(user.id, it) },
                                onOpenUser = onOpenUser,
                                messageActions = messageActions,
                                onRetry = community::ensureLoaded
                            )
                        }
                    }
                    item(key = "end") { Spacer(modifier = Modifier.height(dimens.spaceLarge + buttonRoom)) }
                }
                state is Load.Failed -> item(key = "error") { Column(modifier = Modifier.padding(top = statusBar + dimens.spaceLarge)) { DetailsError(onRetry = viewModel::load) } }
                else -> item(key = "loading") { UserSkeleton(bannerTop = statusBar, showFollow = !viewModel.isSelf) }
            }
        }
        // The screen of writing a message to the person, over their page
        messageComposer?.let { composer ->
            StatusEditor(composer = composer, texts = EditorTexts.Message, onPost = community.writer::send, onClose = community.writer::close, onPostPrivate = { community.writer.send(it, isPrivate = true) })
        }

        // The button to send a message, over the community of another person, losing its words as the page goes down
        LaunchedEffect(tab) { newButton.wide = true }
        if (canMessage) {
            NewButton(
                text = stringResource(R.string.user_message_write),
                wide = newButton.wide,
                onClick = community.writer::open,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = ComponentDimens.NewButtonEnd, bottom = ComponentDimens.NewButtonBottom)
            )
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background.copy(alpha = barProgress))
                .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                .padding(horizontal = dimens.spaceSmall, vertical = dimens.spaceExtraSmall),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeaderAction(icon = KaisouIcons.Back, contentDescription = stringResource(R.string.cd_back), onClick = onBack, backdrop = true)
            Text(
                text = user?.name.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = dimens.spaceSmall)
                    .alpha(barProgress)
            )

            // The translation of what they say of themselves, on until turned off, and the pencil are only in the overview
            val onOverview = tab == UserTab.Overview
            val canTranslate = onOverview && user != null && user.about.isNotBlank() && AppLanguage.needsTranslation
            val url = user?.siteUrl

            // The pencil is only on the page of the user, on its own backdrop, and opens the profile settings in the app browser
            AnimatedVisibility(visible = onOverview && user?.isSelf == true) {
                HeaderAction(
                    icon = KaisouIcons.Edit,
                    contentDescription = stringResource(R.string.cd_edit_profile),
                    onClick = { InAppBrowser.open(context, EditProfileUrl) },
                    backdrop = true
                )
            }
            val translateButton: @Composable (Boolean) -> Unit = { backdrop ->
                HeaderAction(
                    icon = KaisouIcons.Translate,
                    contentDescription = stringResource(R.string.title_translate),
                    onClick = viewModel::toggleTranslate,
                    active = translate,
                    backdrop = backdrop,
                    activeTint = profileColor(user?.color)
                )
            }

            // The translation and the share share one pill that grows and shrinks as the translation comes and goes
            if (url != null) {
                HeaderPill {
                    AnimatedVisibility(visible = canTranslate) { translateButton(false) }
                    HeaderAction(
                        icon = KaisouIcons.Share,
                        contentDescription = stringResource(R.string.cd_share),
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
                            context.startActivity(Intent.createChooser(send, null))
                        }
                    )
                }

                // The menu of more sits apart, on its own round backdrop
                UserMenu(user = user, url = url)
            } else {
                AnimatedVisibility(visible = canTranslate) { translateButton(true) }
            }
        }
    }
}

// The three dots of a page: to see the person on AniList, copy their id, and, for someone else, block them there
@Composable
private fun UserMenu(user: UserUi, url: String) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val copied = stringResource(R.string.user_id_copied)
    val blockHint = stringResource(R.string.user_block_hint)

    Box {
        HeaderAction(icon = KaisouIcons.More, contentDescription = stringResource(R.string.cd_more), onClick = { open = true }, backdrop = true)
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large) {
            MenuChoice(rememberVectorPainter(KaisouIcons.ExternalLink), R.string.user_view_anilist) {
                open = false
                InAppBrowser.open(context, url)
            }
            MenuChoice(rememberVectorPainter(KaisouIcons.Copy), R.string.user_copy_id) {
                open = false
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(null, user.id.toString()))
                Toasts.show(copied)
            }

            // AniList only lets its own site block a person, so the choice opens their page there with a word on what to do
            if (!user.isSelf) {
                MenuChoice(painterResource(R.drawable.ic_block_user), R.string.user_block) {
                    open = false
                    InAppBrowser.open(context, url)
                    Toasts.show(blockHint)
                }
            }
        }
    }
}

// A choice of the menu of a page, with its icon and its words
@Composable
private fun MenuChoice(icon: Painter, label: Int, onClick: () -> Unit) {
    DropdownMenuItem(
        leadingIcon = { Icon(painter = icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(UserDimens.FollowIcon)) },
        text = { Text(text = stringResource(label), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface) },
        onClick = onClick
    )
}

// The banner, fading into the page at its foot, with the picture, name and follow button over it, and under it the counts
@Composable
private fun UserHeader(user: UserUi, counts: Pair<Int, Int>?, bannerTop: Dp, onFollow: () -> Unit, onPeople: (PeopleKind) -> Unit) {
    val dimens = KaisouTheme.dimens
    val whole = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }

    Column {
        Box(modifier = Modifier.fillMaxWidth().height(UserDimens.BannerHeight + bannerTop)) {
            user.banner?.let { AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0f to Color.Transparent, UserDimens.BannerClear to Color.Transparent, 1f to MaterialTheme.colorScheme.background))
            )
            Row(
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = dimens.screenPadding),
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // The picture has no gray under it, as it came
                Box(modifier = Modifier.size(UserDimens.Avatar).clip(CircleShape)) {
                    user.avatar?.let { AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dimens.spaceExtraSmall)) {
                    // Held, the name says the ones the person had before, as AniList does
                    val name = @Composable {
                        Text(text = user.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (user.previousNames.isEmpty()) {
                        name()
                    } else {
                        TagTip(stringResource(R.string.user_previous_names, user.previousNames.joinToString(", ")), content = name, translate = false)
                    }

                    // The year they joined and whether they follow the user, with the follow button at their side, between the two
                    Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(dimens.spaceExtraSmall)) {
                            user.joinedYear?.let { Fact(R.drawable.ic_member_since, stringResource(R.string.user_joined, it.toString())) }
                            if (user.isFollower && !user.isSelf) Fact(R.drawable.ic_people, stringResource(if (user.isFollowing) R.string.user_follow_each_other else R.string.user_follows_you))
                        }
                        if (!user.isSelf) FollowButton(following = user.isFollowing, color = user.color, onClick = onFollow)
                    }
                    user.badge?.let { Chip(text = it, textColor = MaterialTheme.colorScheme.primary) }
                }
            }
        }

        // How many they follow and how many follow them, as two cards that open the people
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.screenPadding).padding(top = dimens.spaceMedium),
            horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Count(counts?.second?.let(whole::format), stringResource(R.string.user_stat_following), Modifier.weight(1f)) { onPeople(PeopleKind.Following) }
            Count(
                counts?.first?.let(whole::format),
                stringResource(if (counts?.first == 1) R.string.user_stat_follower else R.string.user_stat_followers),
                Modifier.weight(1f)
            ) { onPeople(PeopleKind.Followers) }
        }
    }
}

// A line of what is known of a person with its icon, quiet under their name
@Composable
private fun Fact(icon: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(KaisouTheme.dimens.spaceExtraSmall), verticalAlignment = Alignment.CenterVertically) {
        Icon(painter = painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(UserDimens.FactIcon))
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// A count of a person as a card that opens its people: the number in the accent over the word, blank while it comes
@Composable
private fun Count(number: String?, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .height(UserDimens.CountHeight)
            .clip(MaterialTheme.shapes.medium)
            .background(KaisouTheme.colors.elevated)
            .clickable(role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = number.orEmpty(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

// The button to follow: a small pill in the color of the profile, with a person and a plus or a tick, and the words
@Composable
private fun FollowButton(following: Boolean, color: String?, onClick: () -> Unit) {
    val dimens = KaisouTheme.dimens
    val colors = KaisouTheme.colors

    // The usual red when the color of the profile is not known
    val fill = profileColor(color) ?: colors.follow
    val content = if (fill.luminance() > LightFill) colors.onLightFill else colors.onAccentFill

    Row(
        modifier = Modifier
            .height(UserDimens.FollowSize)
            .clip(CircleShape)
            .background(fill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = dimens.spaceMedium),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceExtraSmall),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painter = painterResource(if (following) R.drawable.ic_user_check else R.drawable.ic_user_add), contentDescription = null, tint = content, modifier = Modifier.size(UserDimens.FollowIcon))
        Text(
            text = stringResource(if (following) R.string.user_following else R.string.user_follow),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = content,
            maxLines = 1
        )
    }
}

// How bright a color is from which what is over it is dark
private const val LightFill = 0.35f

// The page of the site where the profile is changed, which the pencil opens, since AniList lets only its site change it
private const val EditProfileUrl = "https://anilist.co/settings"
