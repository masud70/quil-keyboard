package com.masud.keyboard.core.theme

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlin.math.pow

/**
 * An ARGB colour. In theme files it is written `#RRGGBB` (opaque) or `#AARRGGBB`;
 * opaque colours are always written in the short form so files round-trip unchanged.
 */
@JvmInline
@Serializable(with = ThemeColorSerializer::class)
value class ThemeColor(val argb: Int) {
    val alpha: Int get() = (argb ushr 24) and 0xFF
    val red: Int get() = (argb shr 16) and 0xFF
    val green: Int get() = (argb shr 8) and 0xFF
    val blue: Int get() = argb and 0xFF

    fun toHex(): String =
        if (alpha == 0xFF) "#%06X".format(argb and 0xFFFFFF) else "#%08X".format(argb)

    /** WCAG relative luminance, 0 (black) to 1 (white). */
    fun luminance(): Double {
        fun channel(c: Int): Double {
            val s = c / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(red) + 0.7152 * channel(green) + 0.0722 * channel(blue)
    }

    override fun toString(): String = toHex()

    companion object {
        private val HEX = Regex("#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})")

        fun parse(text: String): ThemeColor {
            require(HEX.matches(text)) { "'$text' is not a colour; use #RRGGBB or #AARRGGBB" }
            val digits = text.substring(1)
            val value = digits.toLong(16)
            return ThemeColor(if (digits.length == 6) (0xFF000000 or value).toInt() else value.toInt())
        }

        /** WCAG contrast ratio between two colours, from 1 to 21. */
        fun contrast(a: ThemeColor, b: ThemeColor): Double {
            val la = a.luminance()
            val lb = b.luminance()
            return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
        }
    }
}

object ThemeColorSerializer : KSerializer<ThemeColor> {
    override val descriptor = PrimitiveSerialDescriptor("ThemeColor", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: ThemeColor) = encoder.encodeString(value.toHex())

    override fun deserialize(decoder: Decoder): ThemeColor =
        try {
            ThemeColor.parse(decoder.decodeString())
        } catch (e: IllegalArgumentException) {
            throw SerializationException(e.message, e)
        }
}
