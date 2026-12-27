package com.example

import com.example.ui.state.VibrationMath
import org.junit.Assert.assertEquals
import org.junit.Test

class VibrationMathTest {
    @Test
    fun constantSignalHasNoVibration() {
        val samples = List(20) { floatArrayOf(0f, 0f, 9.8f) }
        assertEquals(0.0, VibrationMath.rms(samples), 0.001)
    }

    @Test
    fun picksClearlyBetterFrequency() {
        assertEquals(40, VibrationMath.best(listOf(0 to 1.0, 40 to 0.5, 50 to 0.8)))
        assertEquals(0, VibrationMath.best(listOf(0 to 1.0, 40 to 0.95)))
    }
}
