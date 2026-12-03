package com.masud.keyboard.settings

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.core.net.toUri
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.masud.keyboard.R
import com.masud.keyboard.core.settings.BuiltInThemes
import com.masud.keyboard.core.settings.OneHandedMode
import com.masud.keyboard.core.theme.BackgroundImage
import com.masud.keyboard.core.theme.KeyboardTheme
import com.masud.keyboard.core.theme.ThemeColor
import com.masud.keyboard.core.theme.ThemeColors
import com.masud.keyboard.core.theme.ThemeFonts
import com.masud.keyboard.core.theme.ThemeLoader
import com.masud.keyboard.data.BackgroundImages
import com.masud.keyboard.data.Themes
import com.masud.keyboard.keyboard.Typefaces
import java.util.UUID

/** Every editable colour, with its label (FR-42). */
private class ColorField(@StringRes val label: Int, val get: (ThemeColors) -> ThemeColor, val set: ThemeColors.(ThemeColor) -> ThemeColors)

private val COLOR_FIELDS = listOf(
    ColorField(R.string.colour_background, { it.background }, { copy(background = it) }),
    ColorField(R.string.colour_key, { it.key }, { copy(key = it) }),
    ColorField(R.string.colour_function_key, { it.functionKey }, { copy(functionKey = it) }),
    ColorField(R.string.colour_key_pressed, { it.keyPressed }, { copy(keyPressed = it) }),
    ColorField(R.string.colour_label, { it.label }, { copy(label = it) }),
    ColorField(R.string.colour_hint, { it.hint }, { copy(hint = it) }),
    ColorField(R.string.colour_accent, { it.accent }, { copy(accent = it) }),
    ColorField(R.string.colour_accent_label, { it.accentLabel }, { copy(accentLabel = it) }),
    ColorField(R.string.colour_popup, { it.popupBackground }, { copy(popupBackground = it) }),
    ColorField(R.string.colour_key_border, { it.keyBorder }, { copy(keyBorder = it) }),
)

/** Themes survive rotation as their JSON file text. */
private val ThemeSaver = Saver<KeyboardTheme, String>(save = { ThemeLoader.write(it) }, restore = { ThemeLoader.parse(it) })

/** Create or edit a custom theme with a live preview (FR-42 to FR-46). */
@Composable
fun ThemeEditorScreen(settings: SettingsHandle, route: Route.Editor, onClose: () -> Unit) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val newName = stringResource(R.string.themes_new_name, "%s")
    val original = rememberSaveable(saver = ThemeSaver) {
        val catalog = Themes.catalog(context, settings.value)
        route.themeId?.let(catalog::find) ?: run {
            val base = catalog.find(route.baseThemeId) ?: catalog.builtIn.first()
            val id = BuiltInThemes.CUSTOM_PREFIX + UUID.randomUUID().toString().take(8)
            base.copy(id = id, name = newName.format(base.name))
        }
    }
    var draft by rememberSaveable(stateSaver = ThemeSaver) { mutableStateOf(original) }
    val isNew = route.themeId == null
    var editingColor by remember { mutableStateOf<ColorField?>(null) }
    var cropping by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    // Pictures picked but never saved in a theme are deleted when the editor closes.
    fun close() {
        BackgroundImages.deleteUnused(context, settings.value.backgroundFilesInUse())
        onClose()
    }

    fun save() {
        val updated = settings.value.saveCustomTheme(draft, select = isNew, systemIsDark = systemDark)
        settings.update { saveCustomTheme(draft, select = isNew, systemIsDark = systemDark) }
        BackgroundImages.deleteUnused(context, updated.backgroundFilesInUse())
        onClose()
    }

    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri: Uri? ->
        if (uri != null) cropping = uri.toString()
    }

    cropping?.let { uri ->
        val appearance = settings.value.appearance
        val rows = 4 + if (appearance.numberRow) 1 else 0
        val keyboardHeightDp = rows * 56f * appearance.heightPercent / 100f + 8f
        val screenWidthDp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp().value }
        val aspect = screenWidthDp / keyboardHeightDp
        BackHandler { cropping = null }
        ImageCropScreen(
            uri = uri.toUri(),
            aspectRatio = aspect,
            onCancel = { cropping = null },
            onSaved = { name ->
                draft = draft.copy(backgroundImage = BackgroundImage(name, draft.backgroundImage?.dim ?: 0.3f))
                cropping = null
            },
        )
        return
    }

    BackHandler { if (draft != original) confirmDiscard = true else close() }

    SettingsScaffold(
        title = if (isNew) R.string.editor_title_new else R.string.editor_title_edit,
        onBack = { if (draft != original) confirmDiscard = true else close() },
        actions = {
            TextButton(onClick = ::save, enabled = draft.name.isNotBlank() && (isNew || draft != original)) {
                Text(stringResource(R.string.editor_save))
            }
        },
        header = {
            // One-handed mode would hide half the preview, so the editor always shows full width.
            KeyboardPreview(draft, settings.value.appearance.copy(oneHanded = OneHandedMode.OFF))
        },
    ) {
        OutlinedTextField(
            value = draft.name,
            onValueChange = { draft = draft.copy(name = it.take(40)) },
            label = { Text(stringResource(R.string.editor_name)) },
            singleLine = true,
            isError = draft.name.isBlank(),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )

        SectionTitle(R.string.editor_colours)
        val contrast = ThemeColor.contrast(draft.colors.label, draft.colors.key)
        if (contrast < 4.5) {
            Text(
                stringResource(R.string.editor_low_contrast, String.format(LocalConfiguration.current.locales[0], "%.1f", contrast)),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        COLOR_FIELDS.forEach { field ->
            ColorRow(stringResource(field.label), field.get(draft.colors)) { editingColor = field }
        }

        SectionTitle(R.string.editor_shape)
        SliderRow(
            R.string.editor_corner_radius, draft.cornerRadiusDp, 0f..KeyboardTheme.MAX_CORNER_RADIUS_DP, 1f,
            { "${it.toInt()} dp" },
        ) { draft = draft.copy(cornerRadiusDp = it) }
        SliderRow(
            R.string.editor_border_width, draft.keyBorderWidthDp, 0f..KeyboardTheme.MAX_BORDER_WIDTH_DP, 0.5f,
            { "$it dp" },
        ) { draft = draft.copy(keyBorderWidthDp = it) }

        SectionTitle(R.string.editor_font)
        ThemeFonts.all.forEach { font ->
            val family = remember(font.id) { FontFamily(Typefaces.get(context, font.id)) }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
                    .selectable(draft.font == font.id, role = Role.RadioButton) { draft = draft.copy(font = font.id) }
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                RadioButton(selected = draft.font == font.id, onClick = null)
                Text(font.displayName, Modifier.weight(1f).padding(start = 12.dp))
                Text("Aa অআ", fontFamily = family, style = MaterialTheme.typography.titleMedium)
            }
        }

        SectionTitle(R.string.editor_background)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
            OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }) {
                Text(stringResource(if (draft.backgroundImage == null) R.string.editor_background_choose else R.string.editor_background_change))
            }
            if (draft.backgroundImage != null) {
                TextButton(onClick = { draft = draft.copy(backgroundImage = null) }) {
                    Text(stringResource(R.string.editor_background_remove))
                }
            }
        }
        draft.backgroundImage?.let { image ->
            SliderRow(
                R.string.editor_background_dim, image.dim * 100, 0f..BackgroundImage.MAX_DIM * 100, 5f,
                { "${it.toInt()}%" },
            ) { draft = draft.copy(backgroundImage = image.copy(dim = it / 100f)) }
        }

        if (!isNew) {
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.padding(16.dp)) {
                Text(stringResource(R.string.editor_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    }

    editingColor?.let { field ->
        ColorPickerDialog(
            title = stringResource(field.label),
            initial = field.get(draft.colors),
            onDismiss = { editingColor = null },
        ) { color ->
            draft = draft.copy(colors = field.set(draft.colors, color))
            editingColor = null
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.editor_discard_title)) },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; close() }) { Text(stringResource(R.string.editor_discard)) } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.editor_keep_editing)) } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.editor_delete_confirm, original.name)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    val updated = settings.value.deleteCustomTheme(original.id)
                    settings.update { deleteCustomTheme(original.id) }
                    BackgroundImages.deleteUnused(context, updated.backgroundFilesInUse())
                    onClose()
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ColorRow(label: String, color: ThemeColor, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Box(
            Modifier.size(32.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                .background(color.compose(), RoundedCornerShape(8.dp)),
        )
        Column(Modifier.padding(start = 16.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(color.toHex(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
