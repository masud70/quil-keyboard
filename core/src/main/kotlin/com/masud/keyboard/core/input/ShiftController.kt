package com.masud.keyboard.core.input

enum class ShiftState {
    OFF,

    /** One-shot: the next letter is upper case, then shift turns off. */
    ON,

    /** Caps lock (FR-01). */
    LOCKED;

    val isShifted: Boolean get() = this != OFF
}

/**
 * Shift and caps-lock state machine (FR-01). Tap shift for one capital letter; double-tap
 * within [doubleTapMillis] for caps lock; tap again to turn it off.
 */
class ShiftController(private val doubleTapMillis: Long = 300L) {
    var state: ShiftState = ShiftState.OFF
        private set

    /** Time of the tap that turned shift ON, while a second tap could still lock it. */
    private var lastTapAt: Long? = null

    fun onShiftTap(nowMillis: Long) {
        val isDoubleTap = lastTapAt?.let { nowMillis - it <= doubleTapMillis } ?: false
        state = when (state) {
            ShiftState.OFF -> ShiftState.ON
            ShiftState.ON -> if (isDoubleTap) ShiftState.LOCKED else ShiftState.OFF
            ShiftState.LOCKED -> ShiftState.OFF
        }
        lastTapAt = if (state == ShiftState.ON) nowMillis else null
    }

    /** Caps lock, from a long press on shift. */
    fun lock() {
        state = ShiftState.LOCKED
        lastTapAt = null
    }

    /** Call after a character is typed: one-shot shift ends, caps lock stays. */
    fun onCharacterTyped() {
        if (state == ShiftState.ON) state = ShiftState.OFF
        lastTapAt = null
    }

    /** Applies automatic capitalisation (e.g. start of a sentence); never overrides caps lock. */
    fun setAutoCaps(capitalize: Boolean) {
        if (state == ShiftState.LOCKED) return
        val newState = if (capitalize) ShiftState.ON else ShiftState.OFF
        if (newState != state) {
            state = newState
            lastTapAt = null
        }
    }

    fun reset() {
        state = ShiftState.OFF
        lastTapAt = null
    }
}
