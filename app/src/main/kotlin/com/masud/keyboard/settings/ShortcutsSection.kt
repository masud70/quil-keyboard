package com.masud.keyboard.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masud.keyboard.R
import com.masud.keyboard.core.suggest.TextShortcuts
import com.masud.keyboard.data.ShortcutStore
import kotlinx.coroutines.launch

/** Text shortcuts (tnku → Thank you): the list, with adding, editing and deleting. */
@Composable
fun ShortcutsSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { ShortcutStore.get(context) }
    val saved by store.data.collectAsState(initial = TextShortcuts())
    // null: no dialog; "": adding; otherwise the trigger being edited.
    var editing by remember { mutableStateOf<String?>(null) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    SectionTitle(R.string.shortcuts)
    Text(
        stringResource(R.string.shortcuts_summary),
        style = MaterialTheme.typography.bodyMedium,
        color = muted,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
    if (saved.shortcuts.isEmpty()) {
        Text(stringResource(R.string.shortcuts_none), color = muted, modifier = Modifier.padding(16.dp))
    }
    for (shortcut in saved.shortcuts) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { editing = shortcut.trigger }
                .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(shortcut.trigger, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    shortcut.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = { scope.launch { store.updateData { it.remove(shortcut.trigger) } } }) {
                Text(stringResource(R.string.shortcuts_delete))
            }
        }
    }
    OutlinedButton(onClick = { editing = "" }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(stringResource(R.string.shortcuts_add))
    }

    editing?.let { trigger ->
        val existing = saved.shortcuts.firstOrNull { it.trigger == trigger }
        ShortcutDialog(
            existing = existing,
            all = saved,
            onDismiss = { editing = null },
            onSave = { newTrigger, text ->
                editing = null
                scope.launch { store.updateData { it.put(newTrigger, text, replacing = existing?.trigger) } }
            },
        )
    }
}

/**
 * Adds or edits a shortcut: [existing] to edit one, or null to add one, with [initialText] as
 * its text (the text selected when it comes from the keyboard). The shortcut field takes focus,
 * so the keyboard opens there.
 */
@Composable
internal fun ShortcutDialog(
    existing: TextShortcuts.Shortcut?,
    all: TextShortcuts,
    onDismiss: () -> Unit,
    onSave: (trigger: String, text: String) -> Unit,
    initialText: String = "",
) {
    // The cursor starts at the end of an existing shortcut, ready to change it.
    var triggerField by remember {
        val start = existing?.trigger.orEmpty()
        mutableStateOf(TextFieldValue(start, TextRange(start.length)))
    }
    val trigger = triggerField.text
    var text by remember { mutableStateOf(existing?.text ?: initialText) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val triggerValid = TextShortcuts.isValidTrigger(trigger)
    val textValid = TextShortcuts.isValidText(text)
    val clash = all.shortcuts.firstOrNull {
        it.trigger.equals(trigger.trim(), ignoreCase = true) && it.trigger != existing?.trigger
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.shortcuts_add else R.string.shortcuts_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = triggerField,
                    onValueChange = { if (it.text.length <= TextShortcuts.MAX_TRIGGER_LENGTH) triggerField = it },
                    label = { Text(stringResource(R.string.shortcuts_trigger)) },
                    singleLine = true,
                    // A shortcut is typed as it is: no capitals or corrections.
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                    modifier = Modifier.focusRequester(focus),
                    isError = trigger.isNotEmpty() && !triggerValid,
                    supportingText = {
                        Text(
                            when {
                                trigger.isNotEmpty() && !triggerValid -> stringResource(R.string.shortcuts_trigger_invalid)
                                clash != null -> stringResource(R.string.shortcuts_trigger_replaces, clash.trigger)
                                else -> stringResource(R.string.shortcuts_trigger_hint)
                            },
                        )
                    },
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(TextShortcuts.MAX_TEXT_LENGTH) },
                    label = { Text(stringResource(R.string.shortcuts_text)) },
                    minLines = 2,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = triggerValid && textValid, onClick = { onSave(trigger.trim(), text) }) {
                Text(stringResource(R.string.shortcuts_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
