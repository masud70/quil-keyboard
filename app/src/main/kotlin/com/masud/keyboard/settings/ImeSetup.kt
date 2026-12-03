package com.masud.keyboard.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager

data class SetupStatus(val enabled: Boolean, val isDefault: Boolean)

/** Checks and drives the two system steps a keyboard needs before it can be used (FR-60). */
object ImeSetup {

    fun status(context: Context): SetupStatus {
        val imm = context.getSystemService(InputMethodManager::class.java)
        val enabled = imm.enabledInputMethodList.any { it.packageName == context.packageName }
        val defaultId = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        val isDefault = defaultId?.let(ComponentName::unflattenFromString)?.packageName == context.packageName
        return SetupStatus(enabled = enabled, isDefault = enabled && isDefault)
    }

    fun openKeyboardSettings(context: Context) {
        context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
    }

    fun showKeyboardPicker(context: Context) {
        context.getSystemService(InputMethodManager::class.java).showInputMethodPicker()
    }
}
