package com.example

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w800dp-h2000dp")
class AllTabsTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun everyTabOpens() {
        listOf(
            "nav_motion", "nav_sensors", "nav_cal_x", "nav_cal_y", "nav_cal_z", "nav_cal_nozzle",
            "nav_cal_extruder", "nav_motion_tuning", "nav_test_extruder", "nav_test_bed",
            "nav_log", "nav_connection"
        ).forEach { tag ->
            rule.onNodeWithTag(tag).performClick()
            rule.waitForIdle()
        }
    }
}
