package com.masud.keyboard.settings

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * Keeps a focused text field, with [margin] around it, fully above the keyboard. On its own,
 * Compose scrolls a focused field only until its edge touches the keyboard, which leaves the
 * field's bottom border and typing area at the keyboard's edge. This scrolls again once the
 * keyboard has opened (and whenever its height changes), taking the margin with it.
 */
fun Modifier.visibleAboveKeyboard(margin: Dp = 16.dp): Modifier = composed {
    val requester = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val keyboardHeight = WindowInsets.ime.getBottom(density)
    val marginPx = with(density) { margin.toPx() }
    LaunchedEffect(focused, keyboardHeight, size) {
        if (focused && keyboardHeight > 0) {
            requester.bringIntoView(Rect(0f, -marginPx, size.width.toFloat(), size.height + marginPx))
        }
    }
    onSizeChanged { size = it }
        .bringIntoViewRequester(requester)
        .onFocusChanged { focused = it.hasFocus }
}
