package com.masud.keyboard.settings

import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Settings app entry point: onboarding (FR-60), themes and appearance (FR-40 to FR-54). */
class MainActivity : ComponentActivity() {

    private var status by mutableStateOf(SetupStatus(enabled = false, isDefault = false))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Known before the first frame, so onboarding opens only when setup is unfinished.
        refreshStatus()
        setContent {
            QuilTheme {
                SettingsApp(
                    status = status,
                    onEnable = { ImeSetup.openKeyboardSettings(this) },
                    onChooseDefault = { ImeSetup.showKeyboardPicker(this) },
                )
            }
        }
        // Android 8.x gives the first focusable view focus when a window opens, which put the
        // cursor in "Try the keyboard here" and opened the keyboard. The window's root takes
        // that focus instead; tapping a field moves focus there as usual. Android 9 and later
        // give no initial focus in touch mode.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            (window.decorView as ViewGroup).apply {
                descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
                isFocusableInTouchMode = true
                requestFocus()
            }
        }
    }

    // The user returns from system settings (resume) or closes the keyboard picker, which is a
    // dialog over this activity and only changes window focus.
    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) refreshStatus()
    }

    private fun refreshStatus() {
        status = ImeSetup.status(this)
    }
}
