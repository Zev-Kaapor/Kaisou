package com.kaisou.app.features.settings.ui

// UI styling and utilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
// Project resources
import com.kaisou.app.R
import com.kaisou.app.core.designsystem.components.OverlaySheet
import com.kaisou.app.features.home.data.HomeFreshness
import com.kaisou.app.features.home.data.RefreshEvery
import com.kaisou.app.features.home.data.ReturnEvery
import com.kaisou.app.features.settings.ui.components.Choice
import com.kaisou.app.features.settings.ui.components.ChoiceSheet
import com.kaisou.app.features.settings.ui.components.SettingsChoiceRow
import com.kaisou.app.features.settings.ui.components.SettingsGroup
import com.kaisou.app.features.settings.ui.components.SettingsNavigateRow
import com.kaisou.app.features.settings.ui.components.SettingsPage

// The name of each choice of how often the general shelves are asked again
private val RefreshEvery.label: Int
    get() = when (this) {
        RefreshEvery.Five -> R.string.settings_refresh_five
        RefreshEvery.Quarter -> R.string.settings_refresh_quarter
        RefreshEvery.Hour -> R.string.settings_refresh_hour
        RefreshEvery.SixHours -> R.string.settings_refresh_six_hours
        RefreshEvery.TwelveHours -> R.string.settings_refresh_twelve_hours
        RefreshEvery.Day -> R.string.settings_refresh_day
    }

// The name of each choice of how often the activities and the lists are asked again
private val ReturnEvery.label: Int
    get() = when (this) {
        ReturnEvery.Two -> R.string.settings_refresh_two
        ReturnEvery.Five -> R.string.settings_refresh_five
        ReturnEvery.Quarter -> R.string.settings_refresh_quarter
        ReturnEvery.HalfHour -> R.string.settings_refresh_half_hour
        ReturnEvery.FortyFive -> R.string.settings_refresh_forty_five
        ReturnEvery.Hour -> R.string.settings_refresh_hour
    }

// The settings of the Home, where the button to show or hide its parts opens the screen with a switch for each one
@Composable
fun HomeSettingsScreen(onBack: () -> Unit, onParts: () -> Unit, modifier: Modifier = Modifier) {
    val every by HomeFreshness.every.collectAsState()
    val refreshTitle = stringResource(R.string.settings_home_refresh)
    val choices = RefreshEvery.entries.map { option ->
        Choice(title = stringResource(option.label), isSelected = option == every, isDefault = option == HomeFreshness.Default) { HomeFreshness.set(option) }
    }

    val returning by HomeFreshness.returning.collectAsState()
    val newsTitle = stringResource(R.string.settings_home_news)
    val newsChoices = ReturnEvery.entries.map { option ->
        Choice(title = stringResource(option.label), isSelected = option == returning, isDefault = option == HomeFreshness.DefaultReturn) { HomeFreshness.set(option) }
    }

    SettingsPage(title = stringResource(R.string.settings_home), onBack = onBack, modifier = modifier) {
        SettingsGroup(title = stringResource(R.string.settings_home_components)) {
            SettingsNavigateRow(
                title = stringResource(R.string.settings_home_parts),
                subtitle = stringResource(R.string.settings_home_parts_subtitle),
                onClick = onParts
            )
        }
        SettingsGroup(title = stringResource(R.string.settings_home_data)) {
            SettingsChoiceRow(
                title = newsTitle,
                value = stringResource(returning.label),
                onClick = { OverlaySheet.show { ChoiceSheet(title = newsTitle, choices = newsChoices, onDismiss = OverlaySheet::dismiss) } }
            )
            SettingsChoiceRow(
                title = refreshTitle,
                value = stringResource(every.label),
                onClick = { OverlaySheet.show { ChoiceSheet(title = refreshTitle, choices = choices, onDismiss = OverlaySheet::dismiss) } }
            )
        }
    }
}
