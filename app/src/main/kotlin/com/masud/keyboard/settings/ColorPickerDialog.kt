package com.masud.keyboard.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.masud.keyboard.R
import com.masud.keyboard.core.theme.ThemeColor
import kotlin.math.roundToInt
import android.graphics.Color as AndroidColor

/** Quick picks; the sliders and hex field reach any colour. */
private val SWATCHES = listOf(
    "#FFFFFF", "#E8EAED", "#9AA0A6", "#3C4043", "#202124", "#000000",
    "#D93025", "#F28B82", "#E37400", "#FDD663", "#188038", "#81C995",
    "#1A73E8", "#8AB4F8", "#A142F4", "#C58AF9", "#E52592", "#FF8BCB",
).map(ThemeColor::parse)

/** Colour picker with hue, saturation, brightness and opacity sliders and a hex field (FR-42). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPickerDialog(
    title: String,
    initial: ThemeColor,
    onDismiss: () -> Unit,
    onPick: (ThemeColor) -> Unit,
) {
    val hsv = remember { FloatArray(3).also { AndroidColor.colorToHSV(initial.argb, it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var saturation by remember { mutableFloatStateOf(hsv[1]) }
    var brightness by remember { mutableFloatStateOf(hsv[2]) }
    var alpha by remember { mutableIntStateOf(initial.alpha) }
    val color = ThemeColor(AndroidColor.HSVToColor(alpha, floatArrayOf(hue, saturation, brightness)))
    var hexText by remember { mutableStateOf(initial.toHex()) }
    var hexError by remember { mutableStateOf(false) }

    fun set(c: ThemeColor, updateHex: Boolean = true) {
        val values = FloatArray(3)
        AndroidColor.colorToHSV(c.argb, values)
        // Keep the hue when the colour is grey, so the hue slider doesn't jump to red.
        if (values[1] > 0f && values[2] > 0f) hue = values[0]
        saturation = values[1]
        brightness = values[2]
        alpha = c.alpha
        if (updateHex) hexText = c.toHex()
        hexError = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        confirmButton = { TextButton(onClick = { onPick(color) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // Checkerboard-free preview: the colour over the dialog surface, with a border.
                Box(
                    Modifier.fillMaxWidth().height(48.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                        .background(color.compose(), RoundedCornerShape(8.dp)),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SWATCHES.forEach { swatch ->
                        Box(
                            Modifier.size(32.dp)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                .background(swatch.compose(), CircleShape)
                                .clickable { set(swatch) },
                        )
                    }
                }
                fun updated() { hexText = color.toHex(); hexError = false }
                SliderRow(R.string.picker_hue, hue, 0f..360f, 1f, { "${it.roundToInt()}°" }) {
                    hue = it; updated()
                }
                SliderRow(R.string.picker_saturation, saturation * 100, 0f..100f, 1f, { "${it.roundToInt()}%" }) {
                    saturation = it / 100; updated()
                }
                SliderRow(R.string.picker_brightness, brightness * 100, 0f..100f, 1f, { "${it.roundToInt()}%" }) {
                    brightness = it / 100; updated()
                }
                SliderRow(R.string.picker_opacity, alpha * 100f / 255, 0f..100f, 1f, { "${it.roundToInt()}%" }) {
                    alpha = (it * 255 / 100).roundToInt(); updated()
                }
                OutlinedTextField(
                    value = hexText,
                    onValueChange = { text ->
                        hexText = text
                        val parsed = runCatching { ThemeColor.parse(text.trim()) }.getOrNull()
                        hexError = parsed == null
                        parsed?.let { set(it, updateHex = false) }
                    },
                    label = { Text(stringResource(R.string.picker_hex)) },
                    isError = hexError,
                    supportingText = if (hexError) ({ Text(stringResource(R.string.picker_hex_invalid)) }) else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    )
}
