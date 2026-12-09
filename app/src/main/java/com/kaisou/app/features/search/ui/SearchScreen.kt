package com.kaisou.app.features.search.ui

// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
// Material 3 components
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
// View model
import androidx.lifecycle.viewmodel.compose.viewModel
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.components.ComponentDimens
import com.kaisou.app.core.designsystem.components.LoadSlot
import com.kaisou.app.core.designsystem.components.SkeletonHost
import com.kaisou.app.core.designsystem.components.SlotPhase
import com.kaisou.app.core.designsystem.components.scrollIndicator
import com.kaisou.app.core.designsystem.components.skeleton
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.home.ui.components.HeaderAction
import com.kaisou.app.features.profile.data.ProfileRef
import com.kaisou.app.features.search.data.SearchHistory
import com.kaisou.app.features.search.data.SearchKind
import com.kaisou.app.features.search.data.SearchPage
import com.kaisou.app.features.title.ui.TitleDimens
import com.kaisou.app.features.title.ui.components.BlockTitle
import com.kaisou.app.features.title.ui.components.CardsBlock
import com.kaisou.app.features.title.ui.components.Chip
import com.kaisou.app.features.title.ui.components.DetailsError
import com.kaisou.app.features.title.ui.components.PeopleBlock
import com.kaisou.app.features.title.ui.components.PostersRowSkeleton
import com.kaisou.app.features.title.ui.components.RoundImage
import com.kaisou.app.features.title.ui.components.SeeAllArrow
import com.kaisou.app.features.user.data.UserPerson
import com.kaisou.app.features.user.data.UserStudio
import com.kaisou.app.features.user.ui.components.EmptyScreen

// The search of AniList: what is sent in the field comes back in a block for each kind, each with the arrow to its whole list
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenTitle: (Int) -> Unit,
    onOpenProfile: (ProfileRef) -> Unit,
    onOpenUser: (String) -> Unit,
    onOpenAll: (SearchKind, String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    val history by SearchHistory.words.collectAsState()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    // The field takes the focus when the screen opens with nothing searched, and lets go of it when the words are sent
    LaunchedEffect(Unit) { if (!state.started) focus.requestFocus() }
    val send = {
        viewModel.submit()
        focusManager.clearFocus()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
    ) {
        SearchField(words = viewModel.words, onChange = { viewModel.words = it }, onSend = send, onClear = viewModel::clear, onBack = onBack, focus = focus)

        when {
            !state.started && history.isEmpty() -> SearchHint()
            !state.started -> SearchHistoryList(
                history = history,
                onPick = {
                    viewModel.searchFor(it)
                    focusManager.clearFocus()
                },
                onRemove = SearchHistory::remove,
                onClear = SearchHistory::clear
            )
            state.allEmpty -> EmptyScreen(onClear = null)
            else -> SearchBlocks(
                state = state,
                ensure = viewModel::ensure,
                retry = viewModel::retry,
                onOpenTitle = onOpenTitle,
                onOpenProfile = onOpenProfile,
                onOpenUser = onOpenUser,
                onOpenAll = onOpenAll
            )
        }
    }
}

// The bar of the search: the way back, the field that sends the words with the key of the keyboard, the button that clears them and the one that sends
@Composable
private fun SearchField(words: String, onChange: (String) -> Unit, onSend: () -> Unit, onClear: () -> Unit, onBack: () -> Unit, focus: FocusRequester) {
    val dimens = KaisouTheme.dimens

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.spaceSmall, vertical = dimens.spaceExtraSmall),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HeaderAction(icon = KaisouIcons.Back, contentDescription = stringResource(R.string.cd_back), onClick = onBack)
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .background(KaisouTheme.colors.elevated)
                .padding(start = dimens.spaceMedium, top = dimens.spaceSmall, bottom = dimens.spaceSmall),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (words.isEmpty()) Text(text = stringResource(R.string.search_placeholder), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BasicTextField(
                    value = words,
                    onValueChange = onChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSend() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus)
                )
            }
            if (words.isNotEmpty()) {
                Icon(
                    imageVector = KaisouIcons.Close,
                    contentDescription = stringResource(R.string.cd_list_clear),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = dimens.spaceSmall).size(TitleDimens.SeeAllIcon).clip(CircleShape).clickable(role = Role.Button, onClick = onClear)
                )
            }
        }
        HeaderAction(icon = KaisouIcons.Search, contentDescription = stringResource(R.string.home_search), onClick = onSend)
    }
}

// What the screen says before anything is searched, when there is no history to show
@Composable
private fun SearchHint() {
    val dimens = KaisouTheme.dimens

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = dimens.spaceExtraLarge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(dimens.spaceMedium, Alignment.CenterVertically)
    ) {
        Icon(imageVector = KaisouIcons.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(SearchDimens.HintIcon))
        Text(text = stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

// The last searches, newest first, each one searching again when touched and going away with its cross, and the way to clear them all
@Composable
private fun SearchHistoryList(history: List<String>, onPick: (String) -> Unit, onRemove: (String) -> Unit, onClear: () -> Unit) {
    val dimens = KaisouTheme.dimens

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = dimens.screenPadding, vertical = dimens.spaceSmall),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceExtraSmall)
    ) {
        item(key = "history-title") {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.search_history),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = stringResource(R.string.search_history_clear),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClear).padding(horizontal = dimens.spaceMedium, vertical = dimens.spaceSmall)
                )
            }
        }
        items(history, key = { it }) { words ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.Button) { onPick(words) }
                    .padding(horizontal = dimens.spaceSmall, vertical = dimens.spaceSmall),
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(imageVector = KaisouIcons.Clock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(SearchDimens.HistoryIcon))
                Text(
                    text = words,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = KaisouIcons.Close,
                    contentDescription = stringResource(R.string.cd_search_history_remove),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(SearchDimens.HistoryIcon).clip(CircleShape).clickable(role = Role.Button) { onRemove(words) }
                )
            }
        }
    }
}

// The blocks of the kinds in their order: the placeholder of a kind that was not asked yet, which asks for itself when it comes on the screen
@Composable
private fun SearchBlocks(
    state: SearchUi,
    ensure: (SearchKind) -> Unit,
    retry: (SearchKind) -> Unit,
    onOpenTitle: (Int) -> Unit,
    onOpenProfile: (ProfileRef) -> Unit,
    onOpenUser: (String) -> Unit,
    onOpenAll: (SearchKind, String) -> Unit
) {
    val dimens = KaisouTheme.dimens
    val listState = rememberLazyListState()

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().scrollIndicator(listState),
        contentPadding = PaddingValues(bottom = dimens.spaceLarge)
    ) {
        SearchKind.entries.forEach { kind ->
            // A kind keeps its place in the list from the placeholder to the block, so the one gives way to the other with no jump
            item(key = kind.path) {
                LaunchedEffect(kind, state.asked) { ensure(kind) }
                SearchSlot(kind, state.sections[kind], state.asked, retry, onOpenTitle, onOpenProfile, onOpenUser, onOpenAll)
            }
        }
    }
}

// The place of one kind, which gives way from the placeholder to the block, or to the error, or to nothing when it found nothing
@Composable
private fun SearchSlot(
    kind: SearchKind,
    section: SearchSection?,
    asked: String,
    retry: (SearchKind) -> Unit,
    onOpenTitle: (Int) -> Unit,
    onOpenProfile: (ProfileRef) -> Unit,
    onOpenUser: (String) -> Unit,
    onOpenAll: (SearchKind, String) -> Unit
) {
    val page = section?.page
    val phase = when {
        page != null && page.isEmpty -> SlotPhase.Empty
        page != null -> SlotPhase.Done
        section?.failed == true -> SlotPhase.Failed
        else -> SlotPhase.Loading
    }

    LoadSlot(phase, loading = { SearchSkeleton(kind) }, failed = { DetailsError(onRetry = { retry(kind) }) }) {
        if (page != null) SearchBlock(kind, page, onOpenTitle, onOpenProfile, onOpenUser, onSeeAll = { onOpenAll(kind, asked) }.takeIf { page.hasMore })
    }
}

// The block of one kind: its title with the arrow when it has more, and what was found in the shape of the kind
@Composable
private fun SearchBlock(
    kind: SearchKind,
    page: SearchPage,
    onOpenTitle: (Int) -> Unit,
    onOpenProfile: (ProfileRef) -> Unit,
    onOpenUser: (String) -> Unit,
    onSeeAll: (() -> Unit)?
) {
    when (kind) {
        SearchKind.Anime, SearchKind.Manga -> CardsBlock(kind.title, page.cards, onOpenTitle, onSeeAll = onSeeAll)
        SearchKind.Users -> UsersBlock(page.users, onOpenUser, onSeeAll)
        SearchKind.Characters, SearchKind.Staff ->
            PeopleBlock(kind.title, page.people, onOpen = { person -> person.ref?.let(onOpenProfile) }, onSeeAll = onSeeAll, keepRoom = false)
        SearchKind.Studios -> StudiosBlock(page.studios, onOpenProfile, onSeeAll)
    }
}

// The users found, each a round picture with the name under it, in a row that slides
@Composable
private fun UsersBlock(users: List<UserPerson>, onOpen: (String) -> Unit, onSeeAll: (() -> Unit)?) {
    val dimens = KaisouTheme.dimens

    Column(modifier = Modifier.fillMaxWidth().padding(top = TitleDimens.BlockTop)) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.screenPadding), verticalAlignment = Alignment.CenterVertically) {
            BlockTitle(text = stringResource(R.string.search_users), modifier = Modifier.weight(1f))
            if (onSeeAll != null) SeeAllArrow(onSeeAll)
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = dimens.screenPadding),
            horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
            modifier = Modifier.padding(top = dimens.spaceSmall)
        ) {
            items(users, key = { it.id }) { user ->
                Column(
                    modifier = Modifier.width(SearchDimens.UserWidth).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { onOpen(user.name) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(dimens.spaceExtraSmall)
                ) {
                    RoundImage(url = user.avatar, size = SearchDimens.UserAvatar)
                    Text(text = user.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// The studios found, as the favourites of a person show theirs: a chip for each, wrapping over the lines
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudiosBlock(studios: List<UserStudio>, onOpen: (ProfileRef) -> Unit, onSeeAll: (() -> Unit)?) {
    val dimens = KaisouTheme.dimens

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.screenPadding).padding(top = TitleDimens.BlockTop)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BlockTitle(text = stringResource(R.string.search_studios), modifier = Modifier.weight(1f))
            if (onSeeAll != null) SeeAllArrow(onSeeAll)
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = dimens.spaceSmall),
            horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)
        ) {
            studios.forEach { studio -> Chip(text = studio.name, onClick = { onOpen(studio.ref) }) }
        }
    }
}

// The placeholder of the block of a kind, in the place of the block with the shape of what it will have: posters, faces, cards or pills
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchSkeleton(kind: SearchKind) {
    val dimens = KaisouTheme.dimens

    Column(modifier = Modifier.fillMaxWidth().padding(top = TitleDimens.BlockTop)) {
        // The title takes the height of the row with the arrow, which is what the block has when there is more to see
        SkeletonHost(modifier = Modifier.fillMaxWidth().height(TitleDimens.SeeAllTouch).padding(horizontal = dimens.screenPadding)) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                Box(modifier = Modifier.fillMaxWidth(SearchDimens.SkeletonTitleFraction).height(ComponentDimens.SkeletonLineHeight).skeleton())
            }
        }
        // The rows start at the padding and run to the edge of the screen, where they are cut, as the rows that slide are, and not squeezed
        Box(modifier = Modifier.fillMaxWidth().padding(start = dimens.screenPadding).padding(top = dimens.spaceSmall)) {
            when (kind) {
                SearchKind.Anime, SearchKind.Manga -> PostersRowSkeleton()
                SearchKind.Users -> SkeletonHost(modifier = Modifier.fillMaxWidth().clipToBounds()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall), modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true)) {
                        repeat(SearchDimens.SkeletonUsers) {
                            Column(modifier = Modifier.width(SearchDimens.UserWidth), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(dimens.spaceExtraSmall)) {
                                Box(modifier = Modifier.size(SearchDimens.UserAvatar).skeleton(CircleShape))
                                Box(modifier = Modifier.fillMaxWidth(SearchDimens.SkeletonNameFraction).height(ComponentDimens.SkeletonLineHeight).skeleton())
                            }
                        }
                    }
                }
                SearchKind.Characters, SearchKind.Staff -> SkeletonHost(modifier = Modifier.fillMaxWidth().clipToBounds()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall), modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true)) {
                        repeat(SearchDimens.SkeletonPeople) {
                            Column(modifier = Modifier.width(TitleDimens.PersonWidth), verticalArrangement = Arrangement.spacedBy(dimens.spaceExtraSmall)) {
                                Box(modifier = Modifier.fillMaxWidth().aspectRatio(TitleDimens.PersonRatio).skeleton(MaterialTheme.shapes.medium))
                                Box(modifier = Modifier.fillMaxWidth(SearchDimens.SkeletonNameFraction).height(ComponentDimens.SkeletonLineHeight).skeleton())
                            }
                        }
                    }
                }
                SearchKind.Studios -> SkeletonHost(modifier = Modifier.fillMaxWidth().padding(end = dimens.screenPadding)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall), verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall)) {
                        SearchDimens.ChipWidths.forEach { width -> Box(modifier = Modifier.width(width).height(SearchDimens.ChipHeight).skeleton(CircleShape)) }
                    }
                }
            }
        }
    }
}
