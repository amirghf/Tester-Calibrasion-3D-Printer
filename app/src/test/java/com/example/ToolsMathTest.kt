package com.example

import com.example.ui.state.ToolsMath
import org.junit.Assert.*
import org.junit.Test

class ToolsMathTest {
    @Test
    fun readsInputs() {
        val map = ToolsMath.parseInputs(listOf("x_min: TRIGGERED", "filament: open", "ok"))
        assertEquals(mapOf("x_min" to true, "filament" to false), map)
    }

    @Test
    fun readsTuning() {
        val lines = listOf(
            "M203 X200.00 Y200.00 Z10.00 E50.00", "M204 P500.00 R500.00 T100.00",
            "M205 S0.10 J0.013 C1", "M593 X F0.0 D0.10", "M593 Y F35.0 D0.10"
        )
        assertEquals(listOf(200.0, 200.0, 10.0, 500.0, 100.0, 0.013, 0.0, 35.0), ToolsMath.parseTuning(lines))
    }

    @Test
    fun rejectsUnsafeValues() {
        assertFalse(ToolsMath.isValid(0, 1000.0))
        assertTrue(ToolsMath.isValid(6, 0.0))
    }
}
