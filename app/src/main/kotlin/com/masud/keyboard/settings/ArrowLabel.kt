package com.masud.keyboard.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import com.masud.keyboard.keyboard.ArrowText

/**
 * [text] with each arrow ("Abc → Serbian") raised to the middle of the capitals, as on the
 * space bar ([ArrowText]).
 */
@Composable
fun arrowLabel(text: String): AnnotatedString {
    val shift = remember { ArrowText.baselineShift(null) }
    return remember(text, shift) {
        buildAnnotatedString {
            text.split(ArrowText.ARROW).forEachIndexed { i, part ->
                if (i > 0) withStyle(SpanStyle(baselineShift = BaselineShift(shift))) { append(ArrowText.ARROW) }
                append(part)
            }
        }
    }
}
