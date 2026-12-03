package com.masud.keyboard.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.masud.keyboard.R
import com.masud.keyboard.core.settings.ThemeSelection
import com.masud.keyboard.core.theme.KeyboardTheme
import com.masud.keyboard.data.Themes

/** Pick the active theme, or one per system mode (FR-40, FR-41), and open the editor. */
@Composable
fun ThemesScreen(settings: SettingsHandle, navigate: (Route) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val catalog = Themes.catalog(context, settings.value)
    val selection = settings.value.theme
    // Which slot the grid edits while following the system; starts on the current mode.
    var editingDark by rememberSaveable { mutableStateOf(systemDark) }
    val selectedId = when {
        !selection.followSystem -> selection.themeId
        editingDark -> selection.darkThemeId
        else -> selection.lightThemeId
    }
    fun select(id: String) = settings.update {
        copy(theme = if (theme.followSystem) theme.select(id, editingDark) else theme.copy(themeId = id))
    }

    SettingsScaffold(R.string.home_themes, onBack) {
        SwitchRow(
            R.string.themes_follow_system,
            selection.followSystem,
            stringResource(R.string.themes_follow_system_body),
        ) { follow ->
            settings.update {
                // Keep showing what is on screen now when switching modes.
                val active = theme.activeThemeId(systemDark)
                copy(theme = if (follow) theme.copy(followSystem = true) else ThemeSelection(
                    followSystem = false, themeId = active,
                    lightThemeId = theme.lightThemeId, darkThemeId = theme.darkThemeId,
                ))
            }
        }
        if (selection.followSystem) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                listOf(false to R.string.themes_light_slot, true to R.string.themes_dark_slot).forEachIndexed { i, (dark, label) ->
                    SegmentedButton(
                        selected = editingDark == dark,
                        onClick = { editingDark = dark },
                        shape = SegmentedButtonDefaults.itemShape(i, 2),
                    ) { Text(stringResource(label)) }
                }
            }
        }

        if (catalog.custom.isNotEmpty()) {
            SectionTitle(R.string.themes_custom)
            ThemeGrid(catalog.custom, selectedId, ::select) { navigate(Route.Editor(it.id, it.id)) }
        }
        SectionTitle(R.string.themes_builtin)
        ThemeGrid(catalog.builtIn, selectedId, ::select, onEdit = null)

        OutlinedButton(
            onClick = { navigate(Route.Editor(themeId = null, baseThemeId = selectedId)) },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) { Text(stringResource(R.string.themes_customise)) }
    }
}

@Composable
private fun ThemeGrid(
    themes: List<KeyboardTheme>,
    selectedId: String,
    onSelect: (String) -> Unit,
    onEdit: ((KeyboardTheme) -> Unit)?,
) {
    // A plain two-column grid; the list is short and lives inside a scrolling column.
    Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        themes.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { theme ->
                    ThemeCard(theme, theme.id == selectedId, { onSelect(theme.id) }, onEdit?.let { { it(theme) } },
                        Modifier.weight(1f))
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ThemeCard(
    theme: KeyboardTheme,
    selected: Boolean,
    onClick: () -> Unit,
    onEdit: (() -> Unit)?,
    modifier: Modifier,
) {
    OutlinedCard(
        onClick = onClick,
        border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Box {
            ThemeThumbnail(theme)
            if (selected) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(6.dp).size(24.dp).align(Alignment.TopEnd),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_check),
                        stringResource(R.string.theme_selected),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(3.dp),
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(44.dp)) {
            Text(
                theme.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 12.dp),
            )
            if (onEdit != null) {
                IconButton(onClick = onEdit) {
                    Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.editor_title_edit))
                }
            }
        }
    }
}
