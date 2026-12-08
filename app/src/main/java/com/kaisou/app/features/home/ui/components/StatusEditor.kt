package com.kaisou.app.features.home.ui.components

// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
// Material 3 components
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
// Image loading and coroutines
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
// Project resources
import com.kaisou.app.R
import androidx.annotation.StringRes
import com.kaisou.app.core.browser.InAppBrowser
import com.kaisou.app.core.designsystem.components.ConfirmDialog
import com.kaisou.app.core.designsystem.components.ImmersiveDialogEffect
import com.kaisou.app.core.designsystem.components.KaisouSheet
import com.kaisou.app.core.designsystem.components.KaisouSwitch
import com.kaisou.app.core.designsystem.components.LocalSheetClose
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.home.data.ComposerUi
import com.kaisou.app.features.home.data.MentionSearch
import com.kaisou.app.features.home.data.MentionUser
import com.kaisou.app.features.home.ui.HomeDimens
import com.kaisou.app.features.user.ui.FilterButton

// The words of the screen of writing: its title, its hint, what it asks before posting and what it says when it fails
class EditorTexts(@StringRes val title: Int, @StringRes val hint: Int, @StringRes val confirmTitle: Int, @StringRes val confirmText: Int, @StringRes val failed: Int) {
    // The words of each use of the editor
    companion object {
        val Message = EditorTexts(R.string.message_title, R.string.message_hint, R.string.status_confirm_title, R.string.message_confirm_text, R.string.message_failed)
        val Reply = EditorTexts(R.string.reply_title, R.string.story_reply_hint, R.string.status_confirm_title, R.string.reply_confirm_text, R.string.story_reply_failed)
        val ReplyEdit = EditorTexts(R.string.reply_editing, R.string.story_reply_hint, R.string.status_confirm_title, R.string.reply_confirm_text, R.string.story_reply_failed)
        val Status = EditorTexts(R.string.status_title, R.string.status_hint, R.string.status_confirm_title, R.string.status_confirm_text, R.string.status_failed)
        val Review = EditorTexts(R.string.review_title, R.string.review_hint, R.string.status_confirm_title, R.string.review_confirm_text, R.string.review_failed)
        val ReviewEdit = EditorTexts(R.string.review_title_edit, R.string.review_hint, R.string.status_confirm_title, R.string.review_confirm_text, R.string.review_failed)
    }
}

// The screen to write a status, with the way back, the preview and the post button, which asks first, and the format buttons
@Composable
fun StatusEditor(
    composer: ComposerUi,
    onPost: (String) -> Unit,
    onClose: () -> Unit,
    texts: EditorTexts = EditorTexts.Status,
    initial: String = "",
    onPostPrivate: ((String) -> Unit)? = null,
    header: (@Composable (bodyLength: Int) -> Unit)? = null,
    isReady: (bodyLength: Int) -> Boolean = { true }
) {
    // Whether there is a text that would be lost, told by the screen, and whether the user is being asked about leaving
    var hasText by remember { mutableStateOf(false) }
    var discarding by rememberSaveable { mutableStateOf(false) }

    // The way back, the back button and a touch outside leave at once when there is nothing written, and ask first when there is
    val leave = { if (hasText && !composer.sent) discarding = true else onClose() }

    Dialog(
        onDismissRequest = leave,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        ImmersiveDialogEffect()
        StatusEditorContent(
            composer = composer,
            texts = texts,
            initial = initial,
            onPost = onPost,
            onPostPrivate = onPostPrivate,
            header = header,
            isReady = isReady,
            onBack = leave,
            onClose = onClose,
            onHasText = { hasText = it }
        )
    }

    if (discarding) {
        ConfirmDialog(
            title = stringResource(R.string.status_discard_title),
            text = stringResource(R.string.status_discard_text),
            confirmLabel = stringResource(R.string.status_discard_confirm),
            cancelLabel = stringResource(R.string.status_discard_cancel),
            onConfirm = {
                discarding = false
                onClose()
            },
            onDismiss = { discarding = false }
        )
    }
}

// The content of the editor of a status
@Composable
private fun StatusEditorContent(
    composer: ComposerUi,
    texts: EditorTexts,
    initial: String,
    onPost: (String) -> Unit,
    onPostPrivate: ((String) -> Unit)?,
    header: (@Composable (bodyLength: Int) -> Unit)?,
    isReady: (bodyLength: Int) -> Boolean,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onHasText: (Boolean) -> Unit
) {
    val dimens = KaisouTheme.dimens
    val colors = KaisouTheme.colors
    var value by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    var preview by rememberSaveable { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    var isPrivate by rememberSaveable { mutableStateOf(false) }
    var asking by remember { mutableStateOf<MarkdownFormat?>(null) }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val canPost = value.text.isNotBlank() && !composer.sending && isReady(value.text.trim().length)

    // What the text was before each change, to undo it, and what was undone, to do it again. Typing in one go is a single step
    val past = remember { mutableStateListOf<TextFieldValue>() }
    val undone = remember { mutableStateListOf<TextFieldValue>() }
    var lastStep by remember { mutableLongStateOf(0L) }
    fun change(next: TextFieldValue, apart: Boolean = false) {
        if (next.text != value.text) {
            val now = System.currentTimeMillis()
            if (apart || now - lastStep > TypingStepMillis || past.isEmpty()) past.add(value)
            lastStep = now
            undone.clear()
        }
        value = next
    }

    // The name being typed after an @ at the cursor, and the people AniList has for it, asked a moment after the typing stops
    val mention = remember(value.text, value.selection) {
        val end = value.selection.end.coerceIn(0, value.text.length)
        MentionTyping.find(value.text.substring(0, end))?.groupValues?.get(1)
    }
    var suggestions by remember { mutableStateOf<List<MentionUser>>(emptyList()) }
    LaunchedEffect(mention) {
        suggestions = emptyList()
        val typed = mention ?: return@LaunchedEffect
        delay(MentionPauseMillis)
        suggestions = MentionSearch.find(typed)
    }

    // Puts the name of a person in the place of what was typed after the @, and goes on after it
    fun insertMention(user: MentionUser) {
        val end = value.selection.end.coerceIn(0, value.text.length)
        val before = value.text.substring(0, end)
        val start = before.lastIndexOf('@')
        if (start < 0) return
        val inserted = before.substring(0, start) + "@" + user.name + " "
        change(TextFieldValue(inserted + value.text.substring(end), TextRange(inserted.length)), apart = true)
    }

    // Lying down there is little height, so the buttons of the formats go in a single row
    val landscape = LocalWindowInfo.current.containerSize.let { it.width > it.height }
    val context = LocalContext.current

    LaunchedEffect(composer.sent) { if (composer.sent) onClose() }
    LaunchedEffect(value.text.isNotBlank()) { onHasText(value.text.isNotBlank()) }
    LaunchedEffect(preview) { if (!preview) focus.requestFocus() }

    val faint = MaterialTheme.colorScheme.onSurfaceVariant
    val highlighter = remember(faint) {
        VisualTransformation { text ->
            TransformedText(StatusMarkdown.highlight(text.text, marker = faint.copy(alpha = HomeDimens.MarkerAlpha), quote = faint), OffsetMapping.Identity)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
    ) {
        // The way back, the preview and the post
        Row(
            modifier = Modifier.fillMaxWidth().height(dimens.buttonHeight).padding(start = dimens.spaceSmall, end = dimens.screenPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = KaisouIcons.Back,
                contentDescription = stringResource(R.string.cd_back),
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(dimens.buttonHeight).clip(CircleShape).clickable(onClick = onBack).padding(dimens.spaceMedium)
            )
            Text(
                text = stringResource(texts.title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            Row(
                modifier = Modifier.clip(CircleShape).clickable { preview = !preview }.padding(end = dimens.spaceMedium),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = preview, onCheckedChange = { preview = it })
                Text(text = stringResource(R.string.status_preview), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground)
            }
            Box(
                modifier = Modifier
                    .size(HomeDimens.StatusSendSize)
                    .alpha(if (canPost || composer.sending) 1f else HomeDimens.StatusDisabledAlpha)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(colors.buttonStart, colors.buttonEnd)))
                    .clickable(enabled = canPost) {
                        // The field lets go of the focus, or the keyboard comes back by itself when the question closes
                        focusManager.clearFocus()
                        confirming = true
                    },
                contentAlignment = Alignment.Center
            ) {
                if (composer.sending) {
                    CircularProgressIndicator(
                        color = colors.onAccentFill,
                        strokeWidth = HomeDimens.StatusSpinnerStroke,
                        modifier = Modifier.size(HomeDimens.StatusSpinner)
                    )
                } else {
                    Icon(imageVector = KaisouIcons.Send, contentDescription = stringResource(R.string.status_post), tint = colors.onAccentFill, modifier = Modifier.size(HomeDimens.StatusSendIcon))
                }
            }
        }

        // The fields that go with the text, when there are, over it and scrolling with it, and then the text itself
        Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(dimens.screenPadding)) {
            header?.invoke(value.text.trim().length)

            // The text, with its markers styled while typed, or as the site shows it over the field, which stays so the keyboard stays
            Box(modifier = Modifier.fillMaxWidth()) {
                if (value.text.isEmpty() && !preview) {
                    Text(text = stringResource(texts.hint), style = MaterialTheme.typography.bodyLarge, color = faint)
                }
                BasicTextField(
                    value = value,
                    onValueChange = { change(it) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    visualTransformation = highlighter,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    enabled = !composer.sending,
                    modifier = Modifier.fillMaxWidth().alpha(if (preview) 0f else 1f).focusRequester(focus)
                )
                if (preview) {
                    MarkdownContent(
                        text = value.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
                    )
                }
            }
        }

        // The people for the name typed after an @, in a row that slides, and a touch puts the name in the text
        if (suggestions.isNotEmpty() && !preview) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = dimens.screenPadding, vertical = dimens.spaceExtraSmall),
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall)
            ) {
                suggestions.forEach { user ->
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.elevated)
                            .clickable { insertMention(user) }
                            .padding(start = dimens.spaceExtraSmall, end = dimens.spaceMedium, top = dimens.spaceExtraSmall, bottom = dimens.spaceExtraSmall),
                        horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = user.avatar,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(HomeDimens.MentionAvatar).clip(CircleShape).background(colors.skeleton)
                        )
                        Text(text = user.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground, maxLines = 1)
                    }
                }
            }
        }

        // Undo and redo
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.spaceSmall).alpha(if (preview) HomeDimens.StatusDisabledAlpha else 1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HistoryButton(icon = KaisouIcons.Undo, description = R.string.status_undo, enabled = past.isNotEmpty() && !preview) {
                undone.add(value)
                value = past.removeAt(past.lastIndex)
            }
            HistoryButton(icon = KaisouIcons.Redo, description = R.string.status_redo, enabled = undone.isNotEmpty() && !preview) {
                past.add(value)
                value = undone.removeAt(undone.lastIndex)
            }
        }

        if (composer.failed) {
            Text(
                text = stringResource(texts.failed),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = dimens.screenPadding, vertical = dimens.spaceSmall)
            )
        }

        // The buttons of the formats, two rows of seven, over the keyboard. They do nothing while the preview is on
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.spaceSmall).alpha(if (preview) HomeDimens.StatusDisabledAlpha else 1f)
        ) {
            MarkdownFormat.entries.chunked(if (landscape) MarkdownFormat.entries.size else FormatsPerRow).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    row.forEach { format ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(dimens.buttonHeight)
                                .clip(CircleShape)
                                .clickable(enabled = !preview) {
                                    if (format.asksAddress) asking = format else change(StatusMarkdown.apply(value, format), apart = true)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = format.icon(),
                                contentDescription = stringResource(format.description()),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirming && onPostPrivate != null) {
        // A message can go only to the person, so it asks in a sheet that has the switch for it
        MessageSheet(
            title = stringResource(texts.confirmTitle),
            text = stringResource(texts.confirmText),
            isPrivate = isPrivate,
            onPrivate = { isPrivate = it },
            onPost = { if (isPrivate) onPostPrivate(value.text) else onPost(value.text) },
            onLink = { InAppBrowser.open(context, RulesUrl) },
            onDismiss = { confirming = false }
        )
    } else if (confirming) {
        ConfirmDialog(
            title = stringResource(texts.confirmTitle),
            text = stringResource(texts.confirmText),
            confirmLabel = stringResource(R.string.status_post),
            cancelLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                confirming = false
                onPost(value.text)
            },
            onDismiss = { confirming = false },
            linkLabel = stringResource(R.string.status_learn_more),
            onLink = { InAppBrowser.open(context, RulesUrl) }
        )
    }
    asking?.let { format ->
        AddressDialog(
            onConfirm = { address ->
                change(StatusMarkdown.apply(value, format, address), apart = true)
                asking = null
            },
            onDismiss = { asking = null }
        )
    }
}

// A round button of the history of the text, dimmed when there is nothing to undo or to do again
@Composable
private fun HistoryButton(icon: ImageVector, @StringRes description: Int, enabled: Boolean, onClick: () -> Unit) {
    val dimens = KaisouTheme.dimens
    Icon(
        imageVector = icon,
        contentDescription = stringResource(description),
        tint = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier
            .size(dimens.buttonHeight)
            .alpha(if (enabled) 1f else HomeDimens.StatusDisabledAlpha)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(dimens.spaceMedium)
    )
}

// What a message asks before it goes: a sheet with the words of the rules, a card with the switch of the private one, cancel and post
@Composable
private fun MessageSheet(
    title: String,
    text: String,
    isPrivate: Boolean,
    onPrivate: (Boolean) -> Unit,
    onPost: () -> Unit,
    onLink: () -> Unit,
    onDismiss: () -> Unit
) {
    val dimens = KaisouTheme.dimens
    val accent = MaterialTheme.colorScheme.primary

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        ImmersiveDialogEffect()
        KaisouSheet(onDismiss = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
            val closeSheet = LocalSheetClose.current

            // The name of the sheet
            Row(
                modifier = Modifier.fillMaxWidth().height(dimens.buttonHeight).padding(horizontal = dimens.screenPadding),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
            }

            // The words of the rules, with the link to them at their end, and the card of the private message
            Column(
                modifier = Modifier.padding(horizontal = dimens.screenPadding, vertical = dimens.spaceMedium),
                verticalArrangement = Arrangement.spacedBy(dimens.spaceLarge)
            ) {
                Text(
                    text = buildAnnotatedString {
                        append(text)
                        append(" ")
                        withLink(
                            LinkAnnotation.Clickable(
                                tag = RulesTag,
                                styles = TextLinkStyles(SpanStyle(color = accent)),
                                linkInteractionListener = { onLink() }
                            )
                        ) { append(stringResource(R.string.status_learn_more)) }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .background(KaisouTheme.colors.elevated)
                        .clickable(role = Role.Switch) { onPrivate(!isPrivate) }
                        .padding(horizontal = dimens.spaceMedium, vertical = dimens.spaceSmall),
                    horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(imageVector = KaisouIcons.Lock, contentDescription = null, tint = accent)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.message_private),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.message_private_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    KaisouSwitch(checked = isPrivate, onCheckedChange = null)
                }
            }

            // Cancel closes it as it was, post sends it as the card says
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.screenPadding).padding(top = dimens.spaceSmall, bottom = dimens.spaceMedium),
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium)
            ) {
                FilterButton(text = stringResource(R.string.action_cancel), filled = false, onClick = closeSheet, modifier = Modifier.weight(1f))
                FilterButton(
                    text = stringResource(R.string.status_post),
                    filled = true,
                    onClick = {
                        onPost()
                        closeSheet()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

// Asks for the address of a link, a picture or a video, to put it in the text
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddressDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    val dimens = KaisouTheme.dimens
    var address by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(modifier = Modifier.padding(dimens.spaceExtraLarge), verticalArrangement = Arrangement.spacedBy(dimens.spaceLarge)) {
                Text(text = stringResource(R.string.status_address_title), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text(stringResource(R.string.status_address_label)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text(text = stringResource(R.string.action_cancel), maxLines = 1)
                    }
                    Button(
                        onClick = { onConfirm(address.trim()) },
                        enabled = address.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.onBackground,
                            contentColor = MaterialTheme.colorScheme.background
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(text = stringResource(R.string.status_address_add), maxLines = 1)
                    }
                }
            }
        }
    }
}

// The icon and the name of each format
private fun MarkdownFormat.icon(): ImageVector = when (this) {
    MarkdownFormat.Bold -> KaisouIcons.Bold
    MarkdownFormat.Italic -> KaisouIcons.Italic
    MarkdownFormat.Strikethrough -> KaisouIcons.Strikethrough
    MarkdownFormat.Spoiler -> KaisouIcons.Spoiler
    MarkdownFormat.Link -> KaisouIcons.Link
    MarkdownFormat.Image -> KaisouIcons.Image
    MarkdownFormat.Youtube -> KaisouIcons.Youtube
    MarkdownFormat.OrderedList -> KaisouIcons.ListOrdered
    MarkdownFormat.UnorderedList -> KaisouIcons.ListBulleted
    MarkdownFormat.Heading -> KaisouIcons.Heading
    MarkdownFormat.Center -> KaisouIcons.AlignCenter
    MarkdownFormat.Quote -> KaisouIcons.Quote
    MarkdownFormat.Code -> KaisouIcons.Code
    MarkdownFormat.Video -> KaisouIcons.Video
}

// Gives the description of a format for the screen readers
private fun MarkdownFormat.description(): Int = when (this) {
    MarkdownFormat.Bold -> R.string.md_bold
    MarkdownFormat.Italic -> R.string.md_italic
    MarkdownFormat.Strikethrough -> R.string.md_strikethrough
    MarkdownFormat.Spoiler -> R.string.md_spoiler
    MarkdownFormat.Link -> R.string.md_link
    MarkdownFormat.Image -> R.string.md_image
    MarkdownFormat.Youtube -> R.string.md_youtube
    MarkdownFormat.OrderedList -> R.string.md_ordered
    MarkdownFormat.UnorderedList -> R.string.md_bulleted
    MarkdownFormat.Heading -> R.string.md_heading
    MarkdownFormat.Center -> R.string.md_center
    MarkdownFormat.Quote -> R.string.md_quote
    MarkdownFormat.Code -> R.string.md_code
    MarkdownFormat.Video -> R.string.md_video
}

// How many buttons of formats are in a row, how long a pause makes typing a new step to undo, and where the rules of AniList are
private const val FormatsPerRow = 7
private const val TypingStepMillis = 800L
private const val RulesTag = "rules"

// How long the typing of a name after an @ rests before the people are asked, and what that typing looks like: two letters or more
private const val MentionPauseMillis = 600L
private val MentionTyping = Regex("(?<![A-Za-z0-9_])@([A-Za-z0-9_]{2,20})$")
private const val RulesUrl = "https://anilist.co/forum/thread/14"
