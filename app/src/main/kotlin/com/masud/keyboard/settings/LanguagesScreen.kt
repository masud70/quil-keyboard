package com.masud.keyboard.settings

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.masud.keyboard.R
import com.masud.keyboard.core.language.InputMethod
import com.masud.keyboard.core.pack.PackEntry
import com.masud.keyboard.data.Language
import com.masud.keyboard.data.LanguagePacks
import com.masud.keyboard.data.PackDownloads
import com.masud.keyboard.data.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Turn languages on and off (FR-11); the keyboard switches between the enabled ones (FR-13).
 * More languages can be downloaded (FR-12), and word suggestions for phonetic typing
 * turned off (FR-23).
 */
@Composable
fun LanguagesScreen(settings: SettingsHandle, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { SettingsStore.get(context) }
    val revision = settings.value.languages.packsRevision
    val available = remember(revision) { LanguagePacks.all(context) }
    val enabled = settings.value.languages.enabled
    var removing by remember { mutableStateOf<Language?>(null) }

    LaunchedEffect(Unit) { PackDownloads.cleanUp(context) }

    SettingsScaffold(R.string.home_languages, onBack) {
        Text(
            stringResource(R.string.languages_switch_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
        available.forEach { language ->
            val pack = language.pack
            val on = pack.id in enabled
            // The last enabled language can't be turned off.
            val canToggle = !on || enabled.size > 1
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
                    .toggleable(on, enabled = canToggle, role = Role.Checkbox) { value ->
                        settings.update { copy(languages = languages.withEnabled(pack.id, value)) }
                    }
                    .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    val phonetic = pack.input == InputMethod.PHONETIC
                    Text(arrowLabel(languageTitle(pack.name, pack.nativeName, phonetic)), style = MaterialTheme.typography.bodyLarge)
                    val kind = if (phonetic) {
                        stringResource(R.string.languages_phonetic, pack.nativeName)
                    } else {
                        stringResource(R.string.languages_direct)
                    }
                    Text(
                        language.download?.let { stringResource(R.string.languages_downloaded, kind, it.version) } ?: kind,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (language.download != null) {
                    TextButton(onClick = { removing = language }) { Text(stringResource(R.string.languages_remove)) }
                }
                Checkbox(checked = on, onCheckedChange = null, enabled = canToggle)
            }
        }
        if (available.any { it.pack.input == InputMethod.PHONETIC && it.pack.suggestions != null }) {
            SectionTitle(R.string.languages_phonetic_section)
            SwitchRow(
                R.string.languages_suggestions,
                checked = settings.value.languages.phoneticSuggestions,
                subtitle = stringResource(R.string.languages_suggestions_summary),
            ) { on -> settings.update { copy(languages = languages.copy(phoneticSuggestions = on)) } }
        }
        SectionTitle(R.string.languages_more)
        MoreLanguages(installed = available) { entry ->
            // Installed: turn it on, and tell the keyboard to reload its languages.
            store.updateData { s -> s.copy(languages = s.languages.packsChanged(System.currentTimeMillis(), enabledId = entry.id)) }
        }
    }

    removing?.let { language ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.languages_remove_title, language.pack.nativeName)) },
            text = { Text(stringResource(R.string.languages_remove_body)) },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    scope.launch {
                        // Turn it off first, so the keyboard stops using it before its files go.
                        store.updateData { s -> s.copy(languages = s.languages.packsChanged(System.currentTimeMillis(), removedId = language.id)) }
                        PackDownloads.remove(context, language.id)
                        store.updateData { s -> s.copy(languages = s.languages.packsChanged(System.currentTimeMillis())) }
                    }
                }) { Text(stringResource(R.string.languages_remove)) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private sealed interface Catalog {
    data object Idle : Catalog
    data object Loading : Catalog
    data class Loaded(val packs: List<PackEntry>, val skipped: Int) : Catalog
    data class Failed(val message: String) : Catalog
}

/**
 * The downloadable languages. Nothing is fetched until the user asks, and the screen says where
 * the list comes from first (NFR-12).
 */
@Composable
private fun MoreLanguages(installed: List<Language>, onInstalled: suspend (PackEntry) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var catalog by remember { mutableStateOf<Catalog>(Catalog.Idle) }
    val progress = remember { mutableStateMapOf<String, Float>() }
    val errors = remember { mutableStateMapOf<String, String>() }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    if (!PackDownloads.isConfigured) {
        Text(stringResource(R.string.languages_not_configured), color = muted, modifier = Modifier.padding(16.dp))
        return
    }
    Text(
        stringResource(R.string.languages_more_body, PackDownloads.host),
        style = MaterialTheme.typography.bodyMedium,
        color = muted,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )

    fun load() {
        catalog = Catalog.Loading
        scope.launch {
            catalog = try {
                val result = PackDownloads.fetchIndex()
                Catalog.Loaded(result.packs, result.problems.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Catalog.Failed(e.message ?: e.toString())
            }
        }
    }

    when (val c = catalog) {
        Catalog.Idle -> OutlinedButton(onClick = ::load, modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.languages_find))
        }
        Catalog.Loading -> Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(stringResource(R.string.languages_finding), modifier = Modifier.padding(start = 12.dp))
        }
        is Catalog.Failed -> Column(Modifier.padding(horizontal = 16.dp)) {
            Text(c.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp))
            OutlinedButton(onClick = ::load) { Text(stringResource(R.string.languages_retry)) }
        }
        is Catalog.Loaded -> {
            val installedVersions = installed.mapNotNull { l -> l.download?.let { l.id to it.version } }.toMap()
            val bundledIds = installed.filter { it.download == null }.map { it.id }.toSet()
            // Bundled languages are never offered; installed ones only when there is a newer version.
            val offered = c.packs
                .filter { it.id !in bundledIds && (installedVersions[it.id] ?: 0) < it.version }
                .sortedBy { it.name.lowercase() }
            if (offered.isEmpty()) {
                Text(stringResource(R.string.languages_none), color = muted, modifier = Modifier.padding(16.dp))
            }
            // A long list gets a search box; it matches the English and the native name.
            var query by rememberSaveable { mutableStateOf("") }
            if (offered.size > SEARCH_FROM) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.languages_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            val q = query.trim()
            val shown = if (q.isEmpty()) offered else offered.filter { it.name.contains(q, ignoreCase = true) || it.nativeName.contains(q, ignoreCase = true) }
            if (offered.isNotEmpty() && shown.isEmpty()) {
                Text(stringResource(R.string.languages_search_none), color = muted, modifier = Modifier.padding(16.dp))
            }
            shown.forEach { entry ->
                val isUpdate = entry.id in installedVersions
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(arrowLabel(languageTitle(entry.name, entry.nativeName, entry.isPhonetic)), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.languages_size, Formatter.formatShortFileSize(context, entry.size), entry.licence),
                            style = MaterialTheme.typography.bodyMedium,
                            color = muted,
                        )
                        errors[entry.id]?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                    }
                    val p = progress[entry.id]
                    if (p != null) {
                        CircularProgressIndicator(progress = { p }, modifier = Modifier.size(28.dp).padding(2.dp))
                    } else {
                        Button(onClick = {
                            errors.remove(entry.id)
                            progress[entry.id] = 0f
                            scope.launch {
                                try {
                                    var shown = 0
                                    PackDownloads.install(context, entry) { f ->
                                        val percent = (f * 100).toInt()
                                        if (percent != shown) {
                                            shown = percent
                                            progress[entry.id] = f
                                        }
                                    }
                                    onInstalled(entry)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    errors[entry.id] = e.message ?: e.toString()
                                } finally {
                                    progress.remove(entry.id)
                                }
                            }
                        }) { Text(stringResource(if (isUpdate) R.string.languages_update else R.string.languages_download)) }
                    }
                }
            }
            if (c.skipped > 0) {
                Text(
                    pluralStringResource(R.plurals.languages_skipped, c.skipped, c.skipped),
                    style = MaterialTheme.typography.bodyMedium,
                    color = muted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** The download list gets a search box once it is longer than this. */
private const val SEARCH_FROM = 8

/**
 * How a language is named in the lists: "Serbian · Српски" for a keyboard, and "Abc → Serbian"
 * for the version typed with English letters, so the two can't be confused.
 */
@Composable
private fun languageTitle(name: String, nativeName: String, phonetic: Boolean): String = when {
    phonetic -> stringResource(R.string.languages_phonetic_title, name)
    nativeName == name -> name
    else -> "$name · $nativeName"
}
