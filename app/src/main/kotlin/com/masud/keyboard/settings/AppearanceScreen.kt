package com.masud.keyboard.settings

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.masud.keyboard.R
import com.masud.keyboard.core.layout.KeyType
import com.masud.keyboard.core.settings.Appearance
import com.masud.keyboard.core.settings.Feedback
import com.masud.keyboard.core.settings.OneHandedMode
import com.masud.keyboard.data.Themes
import com.masud.keyboard.ime.KeyFeedback

/** Height, number row, spacing, label size, key preview and one-handed mode (FR-50 to FR-53). */
@Composable
fun AppearanceScreen(settings: SettingsHandle, onBack: () -> Unit) {
    val context = LocalContext.current
    val stored = settings.value.appearance
    // Follows the stored value, and runs ahead of it while a slider is dragged.
    var draft by remember(stored) { mutableStateOf(stored) }
    val commit = { settings.update { copy(appearance = draft) } }
    fun set(value: Appearance) {
        draft = value
        settings.update { copy(appearance = value) }
    }
    val theme = Themes.catalog(context, settings.value).resolve(settings.value.theme, isSystemInDarkTheme())

    SettingsScaffold(
        R.string.home_appearance,
        onBack,
        actions = {
            TextButton(onClick = { set(Appearance()) }, enabled = stored != Appearance()) {
                Text(stringResource(R.string.appearance_reset))
            }
        },
        header = { KeyboardPreview(theme, draft) },
    ) {
        PercentSlider(R.string.appearance_height, draft.heightPercent, Appearance.HEIGHT_RANGE, 5, onDone = commit) {
            draft = draft.copy(heightPercent = it)
        }
        PercentSlider(R.string.appearance_spacing, draft.keySpacingPercent, Appearance.SPACING_RANGE, 10, onDone = commit) {
            draft = draft.copy(keySpacingPercent = it)
        }
        PercentSlider(R.string.appearance_label_size, draft.labelSizePercent, Appearance.LABEL_RANGE, 5, onDone = commit) {
            draft = draft.copy(labelSizePercent = it)
        }
        PercentSlider(R.string.appearance_corners, draft.cornerPercent, Appearance.CORNER_RANGE, 10, onDone = commit) {
            draft = draft.copy(cornerPercent = it)
        }
        SwitchRow(R.string.appearance_number_row, draft.numberRow, stringResource(R.string.appearance_number_row_body)) {
            set(draft.copy(numberRow = it))
        }
        SwitchRow(R.string.appearance_key_popup, draft.keyPopup, stringResource(R.string.appearance_key_popup_body)) {
            set(draft.copy(keyPopup = it))
        }
        SectionTitle(R.string.appearance_one_handed)
        val modes = listOf(
            OneHandedMode.OFF to R.string.off,
            OneHandedMode.LEFT to R.string.appearance_one_handed_left,
            OneHandedMode.RIGHT to R.string.appearance_one_handed_right,
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            modes.forEachIndexed { i, (mode, label) ->
                SegmentedButton(
                    selected = draft.oneHanded == mode,
                    onClick = { set(draft.copy(oneHanded = mode)) },
                    shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                ) { Text(stringResource(label)) }
            }
        }
    }
}

/** Keypress sound and vibration with separate strengths (FR-54). */
@Composable
fun FeedbackScreen(settings: SettingsHandle, onBack: () -> Unit) {
    val context = LocalContext.current
    val stored = settings.value.feedback
    var draft by remember(stored) { mutableStateOf(stored) }
    val feedback = remember { KeyFeedback(context) }
    val commit = { settings.update { copy(feedback = draft) } }
    fun set(value: Feedback) {
        draft = value
        settings.update { copy(feedback = value) }
    }
    fun test() {
        feedback.settings = draft
        feedback.onKeyDown(KeyType.CHAR)
    }

    SettingsScaffold(R.string.home_feedback, onBack) {
        SwitchRow(R.string.feedback_sound, draft.sound, stringResource(R.string.feedback_system_note)) {
            set(draft.copy(sound = it))
        }
        PercentSlider(R.string.feedback_volume, draft.soundVolumePercent, 1..100, 1, enabled = draft.sound, onDone = {
            commit()
            test()
        }) { draft = draft.copy(soundVolumePercent = it) }
        SwitchRow(R.string.feedback_vibration, draft.vibration) { set(draft.copy(vibration = it)) }
        PercentSlider(R.string.feedback_strength, draft.vibrationStrengthPercent, 1..100, 1, enabled = draft.vibration, onDone = {
            commit()
            test()
        }) { draft = draft.copy(vibrationStrengthPercent = it) }
        OutlinedButton(onClick = ::test, modifier = Modifier.padding(16.dp)) {
            Text(stringResource(R.string.feedback_test))
        }
    }
}
