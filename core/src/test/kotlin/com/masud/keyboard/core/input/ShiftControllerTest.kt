package com.masud.keyboard.core.input

import kotlin.test.Test
import kotlin.test.assertEquals

class ShiftControllerTest {

    private val shift = ShiftController(doubleTapMillis = 300)

    @Test
    fun `single tap gives one capital letter`() {
        shift.onShiftTap(1_000)
        assertEquals(ShiftState.ON, shift.state)
        shift.onCharacterTyped()
        assertEquals(ShiftState.OFF, shift.state)
    }

    @Test
    fun `double tap locks caps and typing keeps it`() {
        shift.onShiftTap(1_000)
        shift.onShiftTap(1_200)
        assertEquals(ShiftState.LOCKED, shift.state)
        shift.onCharacterTyped()
        assertEquals(ShiftState.LOCKED, shift.state)
        shift.onShiftTap(5_000)
        assertEquals(ShiftState.OFF, shift.state)
    }

    @Test
    fun `slow second tap turns shift off`() {
        shift.onShiftTap(1_000)
        shift.onShiftTap(1_400)
        assertEquals(ShiftState.OFF, shift.state)
    }

    @Test
    fun `tap after auto caps turns shift off instead of locking`() {
        shift.setAutoCaps(true)
        shift.onShiftTap(1_000)
        assertEquals(ShiftState.OFF, shift.state)
    }

    @Test
    fun `auto caps never overrides caps lock`() {
        shift.onShiftTap(1_000)
        shift.onShiftTap(1_100)
        shift.setAutoCaps(false)
        assertEquals(ShiftState.LOCKED, shift.state)
    }

    @Test
    fun `a long press locks, and a tap unlocks`() {
        shift.lock()
        assertEquals(ShiftState.LOCKED, shift.state)
        shift.setAutoCaps(false)
        assertEquals(ShiftState.LOCKED, shift.state)
        shift.onShiftTap(1_000)
        assertEquals(ShiftState.OFF, shift.state)
    }
}
