package com.masud.keyboard.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.masud.keyboard.R
import com.masud.keyboard.core.language.spaceBarName
import com.masud.keyboard.core.settings.KeyboardSettings
import com.masud.keyboard.data.SettingsStore
import com.masud.keyboard.data.Themes
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Screens of the settings app. Encoded as strings so the back stack survives rotation. */
sealed interface Route {
    data object Home : Route
    data object Setup : Route
    data object Themes : Route
    data object Appearance : Route
    data object Feedback : Route
    data object Languages : Route
    data object Suggestions : Route
    data object About : Route

    /** Edits custom theme [themeId], or a new copy of [baseThemeId] when [themeId] is null. */
    data class Editor(val themeId: String?, val baseThemeId: String) : Route

    companion object {
        fun encode(route: Route): String = when (route) {
            is Editor -> "editor:${route.themeId.orEmpty()}:${route.baseThemeId}"
            else -> route.toString()
        }

        fun decode(text: String): Route = when {
            text.startsWith("editor:") -> text.split(':').let { Editor(it[1].ifEmpty { null }, it[2]) }
            else -> listOf(Home, Setup, Themes, Appearance, Feedback, Languages, Suggestions, About).firstOrNull { it.toString() == text } ?: Home
        }
    }
}

/** The current settings, and a way to change them; changes reach the keyboard live. */
class SettingsHandle(val value: KeyboardSettings, val update: (KeyboardSettings.() -> KeyboardSettings) -> Unit)

@Composable
fun rememberSettings(): SettingsHandle? {
    val context = LocalContext.current
    val store = remember { SettingsStore.get(context) }
    val scope = rememberCoroutineScope()
    val value by store.data.collectAsState(initial = null)
    val current = value ?: return null
    return SettingsHandle(current) { change -> scope.launch { store.updateData { it.change() } } }
}

@Composable
fun SettingsApp(status: SetupStatus, onEnable: () -> Unit, onChooseDefault: () -> Unit) {
    val setupDone = status.enabled && status.isDefault
    val stack = rememberSaveable(
        saver = listSaver(save = { it.map(Route::encode) }, restore = { it.map(Route::decode).toMutableStateList() }),
    ) { listOfNotNull(Route.Home, Route.Setup.takeIf { !setupDone }).toMutableStateList() }
    val route = stack.last()
    val navigate: (Route) -> Unit = { stack.add(it) }
    val back: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    BackHandler(enabled = stack.size > 1 && route !is Route.Editor, onBack = back)

    val settings = rememberSettings()
    when (route) {
        Route.Home -> HomeScreen(status, settings, navigate)
        Route.Setup -> SettingsScaffold(R.string.home_setup, back, scroll = false) {
            OnboardingScreen(
                status = status,
                onEnable = onEnable,
                onChooseDefault = onChooseDefault,
                onAddLanguages = { navigate(Route.Languages) },
            )
        }
        Route.Themes -> settings?.let { ThemesScreen(it, navigate, back) }
        is Route.Editor -> settings?.let { ThemeEditorScreen(it, route, back) }
        Route.Appearance -> settings?.let { AppearanceScreen(it, back) }
        Route.Feedback -> settings?.let { FeedbackScreen(it, back) }
        Route.Languages -> settings?.let { LanguagesScreen(it, back) }
        Route.Suggestions -> settings?.let { SuggestionsScreen(it, back) }
        Route.About -> AboutScreen(back)
    }
}

@Composable
private fun HomeScreen(status: SetupStatus, settings: SettingsHandle?, navigate: (Route) -> Unit) {
    val context = LocalContext.current
    SettingsScaffold(R.string.app_name, onBack = null) {
        if (!(status.enabled && status.isDefault)) {
            Card(
                onClick = { navigate(Route.Setup) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.home_setup_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.home_setup_body), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        val themeName = settings?.let { s ->
            val dark = androidx.compose.foundation.isSystemInDarkTheme()
            Themes.catalog(context, s.value).resolve(s.value.theme, dark).name
        }
        NavItem(R.string.home_languages, settings?.value?.languages?.enabled?.let { ids ->
            val packs = com.masud.keyboard.data.LanguagePacks.all(context)
            ids.mapNotNull { id -> packs.firstOrNull { it.id == id }?.pack?.spaceBarName }.joinToString()
        }) { navigate(Route.Languages) }
        NavItem(R.string.home_suggestions, settings?.value?.suggestions?.let { s ->
            listOfNotNull(
                stringResource(R.string.suggestions_show).takeIf { s.show },
                stringResource(R.string.suggestions_autocorrect).takeIf { s.autocorrect },
                stringResource(R.string.suggestions_next_word).takeIf { s.nextWord },
            ).joinToString().ifEmpty { stringResource(R.string.off) }
        }) { navigate(Route.Suggestions) }
        NavItem(R.string.home_themes, themeName) { navigate(Route.Themes) }
        NavItem(R.string.home_appearance, stringResource(R.string.home_appearance_body)) { navigate(Route.Appearance) }
        NavItem(R.string.home_feedback, settings?.value?.feedback?.let { f ->
            listOfNotNull(
                stringResource(R.string.feedback_sound).takeIf { f.sound },
                stringResource(R.string.feedback_vibration).takeIf { f.vibration },
            ).joinToString().ifEmpty { stringResource(R.string.off) }
        }) { navigate(Route.Feedback) }
        NavItem(
            R.string.home_setup,
            if (status.enabled && status.isDefault) stringResource(R.string.home_setup_body_done) else null,
        ) { navigate(Route.Setup) }
        NavItem(R.string.about, stringResource(R.string.about_summary)) { navigate(Route.About) }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        OutlinedTextField(
            state = rememberTextFieldState(),
            label = { Text(stringResource(R.string.home_try)) },
            lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
            // Like a messaging app, so automatic capitals can be tried here.
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences,
            ),
            modifier = Modifier.fillMaxWidth().padding(16.dp).visibleAboveKeyboard(),
        )
    }
}

@Composable
private fun NavItem(@StringRes title: Int, subtitle: String?, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            subtitle?.let {
                Text(arrowLabel(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null)
    }
}

/**
 * A screen with a top bar. [header] stays fixed under the bar (used for the live keyboard
 * preview); [content] scrolls when [scroll] is true.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScaffold(
    @StringRes title: Int,
    onBack: (() -> Unit)?,
    scroll: Boolean = true,
    actions: @Composable () -> Unit = {},
    header: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (onBack == null) {
                        // The home screen: the Quil mark beside the app's name.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(painterResource(R.drawable.ic_quil_mark), contentDescription = null, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(stringResource(title))
                        }
                    } else {
                        Text(stringResource(title))
                    }
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back))
                        }
                    }
                },
                actions = { actions() },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            header()
            val body = if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier
            Column(Modifier.weight(1f).then(body), content = content)
        }
    }
}

@Composable
fun SectionTitle(@StringRes text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

@Composable
fun SwitchRow(@StringRes title: Int, checked: Boolean, subtitle: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            subtitle?.let {
                Text(arrowLabel(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/**
 * A labelled slider. [onChange] fires while dragging (for live previews); [onDone] fires
 * when the finger lifts, which is when settings are written.
 */
@Composable
fun SliderRow(
    @StringRes title: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    valueText: (Float) -> String,
    enabled: Boolean = true,
    onDone: () -> Unit = {},
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            Text(valueText(value), style = MaterialTheme.typography.bodyMedium)
        }
        // Tick marks only help with a few stops; with many they turn the track into a dotted line.
        val stops = ((range.endInclusive - range.start) / step).roundToInt() - 1
        val steps = if (stops <= MAX_VISIBLE_STEPS) stops else 0
        Slider(
            value = value,
            onValueChange = { onChange((it / step).roundToInt() * step) },
            onValueChangeFinished = onDone,
            valueRange = range,
            steps = steps.coerceAtLeast(0),
            enabled = enabled,
        )
    }
}

private const val MAX_VISIBLE_STEPS = 20

/** A percentage slider: [onChange] while dragging, [onDone] when the finger lifts. */
@Composable
fun PercentSlider(
    @StringRes title: Int,
    value: Int,
    range: IntRange,
    step: Int,
    enabled: Boolean = true,
    onDone: () -> Unit,
    onChange: (Int) -> Unit,
) {
    val text = stringResource(R.string.percent, value)
    SliderRow(
        title = title,
        value = value.toFloat(),
        range = range.first.toFloat()..range.last.toFloat(),
        step = step.toFloat(),
        valueText = { text },
        enabled = enabled,
        onDone = onDone,
    ) { onChange(it.roundToInt()) }
}
