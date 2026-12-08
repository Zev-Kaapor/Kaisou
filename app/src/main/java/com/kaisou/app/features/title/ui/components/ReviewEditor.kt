package com.kaisou.app.features.title.ui.components

// Compose layouts and foundations
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
// Material 3 components
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
// UI styling and utilities
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.components.ConfirmDialog
import com.kaisou.app.core.designsystem.components.KaisouSwitch
import com.kaisou.app.core.designsystem.icons.KaisouIcons
import com.kaisou.app.core.designsystem.theme.KaisouTheme
import com.kaisou.app.features.home.data.ComposerUi
import com.kaisou.app.features.home.ui.components.EditorTexts
import com.kaisou.app.features.home.ui.components.StatusEditor
import com.kaisou.app.features.title.data.MyReview
import com.kaisou.app.features.title.data.ReviewDraft

// The screen to write a review or to change the one the user has: what AniList asks over the text, with formats and preview
@Composable
fun ReviewEditor(composer: ComposerUi, mine: MyReview?, onSave: (ReviewDraft) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    var summary by rememberSaveable(mine?.id) { mutableStateOf(mine?.summary.orEmpty()) }
    var score by rememberSaveable(mine?.id) { mutableStateOf(mine?.score?.takeIf { it > 0 }?.toString().orEmpty()) }
    var isPrivate by rememberSaveable(mine?.id) { mutableStateOf(mine?.isPrivate ?: false) }
    val number = score.toIntOrNull()

    StatusEditor(
        composer = composer,
        onPost = { body -> onSave(ReviewDraft(summary.trim(), body.trim(), number ?: 0, isPrivate)) },
        onClose = onClose,
        texts = if (mine != null) EditorTexts.ReviewEdit else EditorTexts.Review,
        initial = mine?.body.orEmpty(),
        header = { length ->
            ReviewFields(
                summary = summary,
                onSummary = { summary = it.take(SummaryMax) },
                score = score,
                onScore = { text -> score = text.filter(Char::isDigit).take(ScoreDigits).let { if ((it.toIntOrNull() ?: 0) > ScoreMax) ScoreMax.toString() else it } },
                isPrivate = isPrivate,
                onPrivate = { isPrivate = it },
                bodyLength = length,
                onDelete = if (mine != null && !composer.sending) onDelete else null
            )
        },
        isReady = { length -> summary.trim().length >= SummaryMin && number != null && number in ScoreMin..ScoreMax && length >= BodyMin }
    )
}

// The summary, the score and whether it is private, and how far the text is from the size AniList asks
@Composable
private fun ReviewFields(
    summary: String,
    onSummary: (String) -> Unit,
    score: String,
    onScore: (String) -> Unit,
    isPrivate: Boolean,
    onPrivate: (Boolean) -> Unit,
    bodyLength: Int,
    onDelete: (() -> Unit)?
) {
    val dimens = KaisouTheme.dimens
    var confirming by rememberSaveable { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth().padding(bottom = dimens.spaceLarge), verticalArrangement = Arrangement.spacedBy(dimens.spaceMedium)) {
        OutlinedTextField(
            value = summary,
            onValueChange = onSummary,
            label = { Text(stringResource(R.string.review_summary)) },
            supportingText = { Text(stringResource(R.string.review_summary_hint, SummaryMin, SummaryMax)) },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = score,
            onValueChange = onScore,
            label = { Text(stringResource(R.string.review_score, ScoreMin, ScoreMax)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.review_private), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
                Text(text = stringResource(R.string.review_private_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            KaisouSwitch(checked = isPrivate, onCheckedChange = onPrivate)
        }
        Text(
            text = stringResource(R.string.review_body_count, bodyLength, BodyMin),
            style = MaterialTheme.typography.labelMedium,
            color = if (bodyLength >= BodyMin) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
        )

        // A review that already exists can be deleted, after the question
        if (onDelete != null) {
            Row(
                modifier = Modifier.clip(CircleShape).clickable(role = Role.Button) { confirming = true }.padding(vertical = dimens.spaceSmall),
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceSmall),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(imageVector = KaisouIcons.Trash, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Text(text = stringResource(R.string.review_delete), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (confirming && onDelete != null) {
        ConfirmDialog(
            title = stringResource(R.string.review_delete_title),
            text = stringResource(R.string.review_delete_text),
            confirmLabel = stringResource(R.string.review_delete),
            cancelLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                confirming = false
                onDelete()
            },
            onDismiss = { confirming = false }
        )
    }
}

// What AniList asks of a review: how long its summary and its text are, and the score, in points up to a hundred
private const val SummaryMin = 20
private const val SummaryMax = 120
private const val BodyMin = 2200
private const val ScoreMin = 1
private const val ScoreMax = 100
private const val ScoreDigits = 3
