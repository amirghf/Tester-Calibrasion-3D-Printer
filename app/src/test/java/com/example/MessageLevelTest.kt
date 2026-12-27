package com.example

import com.example.ui.components.MessageLevel
import com.example.ui.components.messageLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class MessageLevelTest {
    @Test
    fun levelsAreDetected() {
        assertEquals(MessageLevel.ERROR, messageLevel("خطا در هومینگ"))
        assertEquals(MessageLevel.WARNING, messageLevel("ایمنی: ابتدا محور X را هوم کنید"))
        assertEquals(MessageLevel.INFO, messageLevel("هومینگ انجام شد"))
    }
}
