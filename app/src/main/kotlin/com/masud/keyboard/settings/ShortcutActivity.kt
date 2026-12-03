package com.masud.keyboard.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.masud.keyboard.core.suggest.TextShortcuts
import com.masud.keyboard.data.ShortcutStore
import kotlinx.coroutines.launch

/**
 * The shortcut dialog over the app the user is typing in, opened from the keyboard's suggestion
 * bar: [save] adds the selected text as a shortcut, and [edit] changes an existing one. Saving
 * or cancelling closes it and returns to that app.
 */
class ShortcutActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = intent.getStringExtra(EXTRA_TEXT)?.takeIf(TextShortcuts::isValidText)
        val trigger = intent.getStringExtra(EXTRA_TRIGGER)
        if (text == null && trigger == null) {
            finish()
            return
        }
        setContent {
            QuilTheme {
                val scope = rememberCoroutineScope()
                val store = remember { ShortcutStore.get(this) }
                // Null until the shortcuts are read, so an edited one is filled in from the start.
                val saved by store.data.collectAsState(initial = null)
                val all = saved ?: return@QuilTheme
                val existing = trigger?.let { t -> all.shortcuts.firstOrNull { it.trigger == t } }
                if (trigger != null && existing == null) {
                    // Deleted in the meantime.
                    LaunchedEffect(Unit) { finish() }
                    return@QuilTheme
                }
                ShortcutDialog(
                    existing = existing,
                    all = all,
                    initialText = text.orEmpty(),
                    onDismiss = ::finish,
                    onSave = { newTrigger, newText ->
                        scope.launch {
                            store.updateData { it.put(newTrigger, newText, replacing = existing?.trigger) }
                            finish()
                        }
                    },
                )
            }
        }
    }

    companion object {
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_TRIGGER = "trigger"

        /** Offers to save [text] as a new shortcut. */
        fun save(context: Context, text: String) = start(context, Intent().putExtra(EXTRA_TEXT, text))

        /** Opens the shortcut [trigger] for editing. */
        fun edit(context: Context, trigger: String) = start(context, Intent().putExtra(EXTRA_TRIGGER, trigger))

        /** The keyboard is not an activity, so the dialog opens in a new task. */
        private fun start(context: Context, intent: Intent) {
            context.startActivity(
                intent.setClass(context, ShortcutActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
