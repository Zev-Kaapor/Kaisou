package com.kaisou.app.features.home.ui.components

// Android framework
import android.content.Context
// Compose layouts and foundations
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
// Material 3 components
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
// Image loading
import coil3.compose.AsyncImage
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.browser.InAppBrowser
import com.kaisou.app.core.designsystem.components.ImageViewer
import com.kaisou.app.core.designsystem.components.ViewerImage
import com.kaisou.app.core.navigation.LocalAniLinks
import com.kaisou.app.features.title.ui.components.TrailerPlayer
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.home.ui.HomeDimens

// A text of AniList on a screen, with its markers resolved, links, pictures and videos that open outside the app when touched
@Composable
fun MarkdownContent(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, textAlign: TextAlign? = null, hideSpoilers: Boolean = false) {
    val dimens = KaisouTheme.dimens
    val link = MaterialTheme.colorScheme.primary
    val context = LocalContext.current
    val aniLinks = LocalAniLinks.current
    val uriHandler = remember(context, aniLinks) { InAppUriHandler(context, aniLinks) }
    val blocks = remember(text) { StatusMarkdown.blocks(text) }

    // The pictures of the text, which open in the viewer of the app, sliding between them
    val pictures = remember(blocks) { blocks.flatMap { if (it is MarkdownBlock.Line) it.parts else listOf(it) }.filterIsInstance<MarkdownBlock.Image>().map { it.url } }
    var viewing by remember { mutableIntStateOf(-1) }
    if (viewing >= 0) ImageViewer(images = pictures.map { ViewerImage(it) }, startIndex = viewing, onDismiss = { viewing = -1 })

    // The links of the text and the videos open in the browser that stays over the app
    CompositionLocalProvider(LocalUriHandler provides uriHandler) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(dimens.spaceMedium)) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Text -> MarkdownText(block.text, style, color, link, textAlign, hideSpoilers, Modifier.fillMaxWidth())
                is MarkdownBlock.Image -> MarkdownPicture(block, uriHandler, inline = false, covered = hideSpoilers, onView = { viewing = pictures.indexOf(it) })

                // Words and pictures of one line stay together in a row, which goes on to the next line when it is full
                is MarkdownBlock.Line -> FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall, if (block.centered) Alignment.CenterHorizontally else Alignment.Start),
                    verticalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    block.parts.forEach { part ->
                        when (part) {
                            is MarkdownBlock.Text -> MarkdownText(part.text, style, color, link, textAlign, hideSpoilers, fillWidth = false)
                            is MarkdownBlock.Image -> MarkdownPicture(part, uriHandler, inline = true, covered = hideSpoilers, onView = { viewing = pictures.indexOf(it) })
                            else -> Unit
                        }
                    }
                }
                MarkdownBlock.Rule -> HorizontalDivider(thickness = dimens.hairline, color = MaterialTheme.colorScheme.outline)
                is MarkdownBlock.Video -> MarkdownVideo(block, uriHandler, covered = hideSpoilers, link = link)
            }
        }
    }
    }
}

// A piece of text of the content, with the spoilers covered when asked and the titles starting from the size of its text
@Composable
private fun MarkdownText(
    text: String,
    style: TextStyle,
    color: Color,
    link: Color,
    textAlign: TextAlign?,
    hideSpoilers: Boolean,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = true
) {
    if (hideSpoilers) {
        SpoilerText(text, style, color, link, style.fontSize.takeIf { it.isSpecified } ?: HomeDimens.StatusHeadingSize, modifier, textAlign, fillWidth = fillWidth)
    } else {
        val rendered = remember(text, link) { StatusMarkdown.render(text, link, HomeDimens.StatusHeadingSize) }
        Text(text = rendered, style = style, color = color, textAlign = textAlign, modifier = modifier)
    }
}

// A picture has the width it was asked, in pixels or in a share of the line, taking the line when none was asked and it is alone
@Composable
private fun MarkdownPicture(picture: MarkdownBlock.Image, uriHandler: UriHandler, inline: Boolean, covered: Boolean, onView: (String) -> Unit) {
    val sized = picture.width != null

    // A picture of a spoiler is under a block until touched, as the words of a spoiler are
    val cover = KaisouTheme.colors.skeleton
    var opened by rememberSaveable { mutableStateOf(false) }
    val hidden = covered && picture.spoiler && !opened
    Box(
        modifier = if (inline) Modifier else Modifier.fillMaxWidth(),
        contentAlignment = if (picture.centered) Alignment.TopCenter else Alignment.TopStart
    ) {
        AsyncImage(
            model = picture.url,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .then(
                    when {
                        picture.width == null -> if (inline) Modifier else Modifier.fillMaxWidth()
                        picture.percent -> Modifier.fillMaxWidth(picture.width.coerceAtMost(PercentWhole) / PercentWhole.toFloat())
                        inline -> Modifier.width(picture.width.dp)
                        else -> Modifier.widthIn(max = picture.width.dp).fillMaxWidth()
                    }
                )
                .then(if (sized) Modifier else Modifier.heightIn(max = HomeDimens.StatusImageMaxHeight))
                .clip(MaterialTheme.shapes.medium)
                .drawWithContent {
                    drawContent()
                    if (hidden) drawRect(cover)
                }
                .clickable(role = Role.Button) { if (hidden) opened = true else picture.link?.let(uriHandler::openUri) ?: onView(picture.url) }
        )
    }
}

// A video: a YouTube one shows its picture and plays in place, any other a button, and a spoiler stays covered until touched
@Composable
private fun MarkdownVideo(video: MarkdownBlock.Video, uriHandler: UriHandler, covered: Boolean, link: Color) {
    val dimens = KaisouTheme.dimens
    val cover = KaisouTheme.colors.skeleton
    var opened by rememberSaveable { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    val hidden = covered && video.spoiler && !opened
    val thumbnail = remember(video.url) { if (video.youtube) StatusMarkdown.youtubeThumbnail(video.url) else null }
    val videoId = remember(video.url) { if (video.youtube) StatusMarkdown.youtubeId(video.url) else null }
    val open = {
        when {
            hidden -> opened = true
            videoId != null -> playing = true
            else -> uriHandler.openUri(video.url)
        }
    }
    val covering = Modifier.drawWithContent {
        drawContent()
        if (hidden) drawRect(cover)
    }

    if (thumbnail != null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(HomeDimens.StatusVideoRatio)
                .clip(MaterialTheme.shapes.medium)
                .background(KaisouTheme.colors.skeleton)
                .then(if (playing) Modifier else Modifier.clickable(role = Role.Button, onClick = open)),
            contentAlignment = Alignment.Center
        ) {
            // The player of the trailers of the titles, which opens the video in the browser when it cannot play it
            if (playing && videoId != null) {
                TrailerPlayer(
                    videoId = videoId,
                    onFailed = {
                        playing = false
                        uriHandler.openUri(video.url)
                    }
                )
                return@Box
            }
            AsyncImage(model = thumbnail, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().then(covering))
            if (!hidden) Icon(imageVector = KaisouIcons.PlayOutline, contentDescription = null, tint = Color.White, modifier = Modifier.size(HomeDimens.StatusVideoPlay))
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(KaisouTheme.colors.elevated)
                .then(covering)
                .clickable(role = Role.Button, onClick = open)
                .padding(horizontal = dimens.spaceLarge, vertical = dimens.spaceMedium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dimens.spaceMedium)
        ) {
            Icon(imageVector = KaisouIcons.PlayOutline, contentDescription = null, tint = link, modifier = Modifier.size(HomeDimens.StatusVideoIcon))
            Text(
                text = stringResource(if (video.youtube) R.string.md_open_youtube else R.string.md_open_video),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

// The whole of a line in percent, which is the most a picture can ask for
private const val PercentWhole = 100

// Opens the addresses of the links of a text in the browser that stays over the app
private class InAppUriHandler(private val context: Context, private val inApp: (String) -> Boolean) : UriHandler {
    // The addresses of a title, a character, a person of the staff or a studio open their own pages, the others open in the browser
    override fun openUri(uri: String) {
        if (!inApp(uri)) InAppBrowser.open(context, uri)
    }
}
