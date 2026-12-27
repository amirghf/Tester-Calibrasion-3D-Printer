package com.example

import com.example.ui.state.CalMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalMathTest {
    @Test
    fun stepsAreScaledByMeasuredDistance() {
        assertEquals(81.63, CalMath.newSteps(80.0, 100.0, 98.0)!!, 0.001)
    }

    @Test
    fun unrealisticMeasurementIsRejected() {
        assertNull(CalMath.newSteps(80.0, 100.0, 20.0))
        assertNull(CalMath.newSteps(80.0, 100.0, 200.0))
    }

    @Test
    fun nozzleOffsetFollowsLogicalZ() {
        assertEquals(-1.95, CalMath.nozzleOffset(-1.95, 5.0), 0.001)
        assertEquals(-2.05, CalMath.nozzleOffset(-1.95, 4.9), 0.001)
    }
}
