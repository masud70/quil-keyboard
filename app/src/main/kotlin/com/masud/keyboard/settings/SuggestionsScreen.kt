package com.masud.keyboard.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.masud.keyboard.R
import com.masud.keyboard.core.suggest.LearnedWords
import com.masud.keyboard.data.LanguagePacks
import com.masud.keyboard.data.LearnedStore
import kotlinx.coroutines.launch

/**
 * Word suggestions, autocorrect, next-word prediction, text shortcuts and learned words (FR-30
 * to FR-33). Shortcuts are edited here, and learned words can be seen and deleted.
 */
@Composable
fun SuggestionsScreen(settings: SettingsHandle, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { LearnedStore.get(context) }
    val learned by store.data.collectAsState(initial = LearnedWords())
    var clearing by remember { mutableStateOf<String?>(null) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val s = settings.value.suggestions

    SettingsScaffold(R.string.home_suggestions, onBack) {
        SwitchRow(R.string.suggestions_show, s.show, stringResource(R.string.suggestions_show_summary)) { on ->
            settings.update { copy(suggestions = suggestions.copy(show = on)) }
        }
        SwitchRow(R.string.suggestions_autocorrect, s.autocorrect, stringResource(R.string.suggestions_autocorrect_summary)) { on ->
            settings.update { copy(suggestions = suggestions.copy(autocorrect = on)) }
        }
        SwitchRow(R.string.suggestions_next_word, s.nextWord, stringResource(R.string.suggestions_next_word_summary)) { on ->
            settings.update { copy(suggestions = suggestions.copy(nextWord = on)) }
        }
        SwitchRow(R.string.suggestions_learn, s.learnWords, stringResource(R.string.suggestions_learn_summary)) { on ->
            settings.update { copy(suggestions = suggestions.copy(learnWords = on)) }
        }

        ShortcutsSection()

        SectionTitle(R.string.suggestions_learned)
        val languages = learned.languages.keys.filter { learned.learned(it).isNotEmpty() }.sorted()
        if (languages.isEmpty()) {
            Text(stringResource(R.string.suggestions_learned_none), color = muted, modifier = Modifier.padding(16.dp))
        }
        val packs = remember { LanguagePacks.all(context) }
        for (id in languages) {
            val name = packs.firstOrNull { it.id == id }?.pack?.nativeName ?: id
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp),
            ) {
                Text(name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { clearing = id }) { Text(stringResource(R.string.suggestions_learned_clear)) }
            }
            for (word in learned.learned(id)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                ) {
                    Text(word, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = { scope.launch { store.updateData { it.remove(id, word) } } }) {
                        Text(stringResource(R.string.suggestions_learned_delete))
                    }
                }
            }
        }
        Text(
            stringResource(R.string.suggestions_privacy),
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
            modifier = Modifier.padding(16.dp),
        )
    }

    clearing?.let { id ->
        AlertDialog(
            onDismissRequest = { clearing = null },
            title = { Text(stringResource(R.string.suggestions_learned_clear_title)) },
            confirmButton = {
                TextButton(onClick = {
                    clearing = null
                    scope.launch { store.updateData { it.clear(id) } }
                }) { Text(stringResource(R.string.suggestions_learned_clear)) }
            },
            dismissButton = { TextButton(onClick = { clearing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
