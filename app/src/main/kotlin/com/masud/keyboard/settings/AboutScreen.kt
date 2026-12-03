package com.masud.keyboard.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masud.keyboard.BuildConfig
import com.masud.keyboard.R

/** A licence, with its full text in the app's assets where one is shipped. */
private enum class Licence(val title: String, val asset: String?, val url: String) {
    APACHE("Apache License 2.0", "licences/Apache-2.0.txt", "https://www.apache.org/licenses/LICENSE-2.0"),
    MPL("Mozilla Public License 2.0", "licences/MPL-2.0.txt", "https://mozilla.org/MPL/2.0/"),
    CC_BY_SA("Creative Commons Attribution-ShareAlike 4.0", null, "https://creativecommons.org/licenses/by-sa/4.0/"),
    OFL_HIND("SIL Open Font License 1.1", "fonts/hind_siliguri_OFL.txt", "https://openfontlicense.org"),
    OFL_NOTO("SIL Open Font License 1.1", "fonts/noto_sans_bengali_OFL.txt", "https://openfontlicense.org"),
    UNICODE("Unicode License v3", "emoji/LICENSE-Unicode.txt", "https://www.unicode.org/license.txt"),
}

/** Something the app or its languages are built from, with its copyright and licence. */
private class Credit(val name: String, val detail: String, val licence: Licence)

/** Every third-party part, as listed in docs/licence-register.md. Keep the two in step. */
private val CREDITS = listOf(
    Credit("Quil Keyboard", "The app, its layouts, themes and the languages written for it.", Licence.APACHE),
    Credit("Kotlin, kotlinx.coroutines, kotlinx.serialization", "© JetBrains s.r.o. and Kotlin contributors.", Licence.APACHE),
    Credit("AndroidX: Core, Activity, DataStore, Jetpack Compose, Material 3", "© The Android Open Source Project.", Licence.APACHE),
    Credit(
        "English word list",
        "From the AOSP LatinIME word list, © The Android Open Source Project. Changed: frequencies turned into costs, non-words dropped.",
        Licence.APACHE,
    ),
    Credit(
        "English next words",
        "Counted in Simple English Wikipedia, by Wikipedia contributors. Changed: only which word follows which is kept.",
        Licence.CC_BY_SA,
    ),
    Credit("Emoji list", "From Unicode's emoji-test.txt, © Unicode, Inc.", Licence.UNICODE),
    Credit("Hind Siliguri font", "© 2015 Indian Type Foundry.", Licence.OFL_HIND),
    Credit("Noto Sans Bengali font", "© 2022 The Noto Project Authors.", Licence.OFL_NOTO),
    Credit(
        "Avro Phonetic rules (Bangla and Assamese downloads)",
        "From ibus-avro and jsAvroPhonetic, © OmicronLab. Converted to JSON; for Assamese, ৰ is typed for র.",
        Licence.MPL,
    ),
    Credit(
        "Bangla words and next words (Bangla download)",
        "Merged from wordfreq by Robyn Speer, FrequencyWords by Hermit Dave (from OpenSubtitles) and Bangla Wikipedia by its contributors. Changed: merged, filtered and turned into costs.",
        Licence.CC_BY_SA,
    ),
)

/**
 * About the app: its version and licence, and the open-source licences of everything it is
 * built from (NFR-50). The libraries' own licence files don't survive Android's build, so the
 * texts are shipped in assets/licences/ and shown here.
 */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var shown by remember { mutableStateOf<Licence?>(null) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    SettingsScaffold(R.string.about, onBack) {
        Text(
            stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
        Text(
            stringResource(R.string.about_body),
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
            modifier = Modifier.padding(16.dp),
        )
        SectionTitle(R.string.about_licences)
        for (credit in CREDITS) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable { shown = credit.licence }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(credit.name, style = MaterialTheme.typography.titleSmall)
                Text(credit.detail, style = MaterialTheme.typography.bodyMedium, color = muted)
                Text(credit.licence.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }

    shown?.let { licence ->
        val link = stringResource(R.string.about_licence_link, licence.title, licence.url)
        val full = remember(licence) {
            licence.asset?.let { path -> runCatching { context.assets.open(path).bufferedReader().use { it.readText() } }.getOrNull() }
        }
        val text = full ?: link
        AlertDialog(
            onDismissRequest = { shown = null },
            title = { Text(licence.title) },
            text = {
                Text(
                    text,
                    fontFamily = if (licence.asset != null) FontFamily.Monospace else FontFamily.Default,
                    fontSize = if (licence.asset != null) 11.sp else 14.sp,
                    modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = { TextButton(onClick = { shown = null }) { Text(stringResource(R.string.about_close)) } },
        )
    }
}
