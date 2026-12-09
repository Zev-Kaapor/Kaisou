package com.kaisou.app.features.settings.ui

// Android permissions
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
// Compose state and runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
// UI styling and utilities
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.components.OverlaySheet
import com.kaisou.app.core.designsystem.components.Toasts
import com.kaisou.app.features.notifications.data.NotificationCategory
import com.kaisou.app.features.notifications.data.NotificationInterval
import com.kaisou.app.features.notifications.data.NotificationNotifier
import com.kaisou.app.features.notifications.data.NotificationSettings
import com.kaisou.app.features.notifications.data.NotificationStore
import com.kaisou.app.features.notifications.data.NotificationWork
import com.kaisou.app.features.settings.ui.components.Choice
import com.kaisou.app.features.settings.ui.components.ChoiceSheet
import com.kaisou.app.features.settings.ui.components.SettingsActionRow
import com.kaisou.app.features.settings.ui.components.SettingsChoiceRow
import com.kaisou.app.features.settings.ui.components.SettingsDivider
import com.kaisou.app.features.settings.ui.components.SettingsGroup
import com.kaisou.app.features.settings.ui.components.SettingsPage
import com.kaisou.app.features.settings.ui.components.SettingsSwitchRow

// The news on the phone: whether the app tells them, how often it looks for them and which kinds, with the permission when missing
@Composable
fun NotificationsSettingsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val settings by NotificationStore.settings.collectAsState()

    // Android 13 and newer need the permission to show anything, which is asked here when the user wants the news
    var allowed by remember { mutableStateOf(NotificationNotifier.canPost(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }

    val checking = stringResource(R.string.notif_settings_checking)
    val intervalTitle = stringResource(R.string.notif_settings_interval)
    val intervalChoices = NotificationInterval.entries.map { interval ->
        Choice(stringResource(interval.titleRes), interval == settings.interval, interval == NotificationSettings().interval) { NotificationStore.setInterval(interval) }
    }

    SettingsPage(title = stringResource(R.string.notif_title), onBack = onBack, modifier = modifier) {
        // Without the permission the news only show inside the app, which the line tells before offering to allow it
        if (!allowed) {
            SettingsGroup(title = stringResource(R.string.settings_group_permission)) {
                SettingsActionRow(
                    title = stringResource(R.string.notif_settings_permission),
                    subtitle = stringResource(R.string.notif_settings_permission_subtitle),
                    onClick = { permission.launch(Manifest.permission.POST_NOTIFICATIONS) }
                )
            }
        }

        SettingsGroup(title = stringResource(R.string.settings_group_checking)) {
            SettingsSwitchRow(
                title = stringResource(R.string.notif_settings_enabled),
                subtitle = stringResource(R.string.notif_settings_enabled_subtitle),
                checked = settings.enabled,
                onCheckedChange = { NotificationStore.setEnabled(it) }
            )
            SettingsDivider()
            SettingsChoiceRow(
                title = intervalTitle,
                value = stringResource(settings.interval.titleRes),
                onClick = { OverlaySheet.show { ChoiceSheet(title = intervalTitle, choices = intervalChoices, onDismiss = OverlaySheet::dismiss) } }
            )
            SettingsDivider()
            SettingsActionRow(
                title = stringResource(R.string.notif_settings_check),
                subtitle = stringResource(R.string.notif_settings_check_subtitle),
                onClick = {
                    NotificationWork.checkNow(context)
                    Toasts.show(checking)
                }
            )
        }

        SettingsGroup(title = stringResource(R.string.settings_group_notify)) {
            SettingsSwitchRow(
                title = stringResource(R.string.notif_settings_activity),
                subtitle = stringResource(R.string.notif_settings_activity_subtitle),
                checked = settings.activity,
                onCheckedChange = { NotificationStore.setCategory(NotificationCategory.Activity, it) }
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.notif_settings_airing),
                subtitle = stringResource(R.string.notif_settings_airing_subtitle),
                checked = settings.airing,
                onCheckedChange = { NotificationStore.setCategory(NotificationCategory.Airing, it) }
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.notif_settings_titles),
                subtitle = stringResource(R.string.notif_settings_titles_subtitle),
                checked = settings.titles,
                onCheckedChange = { NotificationStore.setCategory(NotificationCategory.Titles, it) }
            )
        }
    }
}
