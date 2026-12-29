package com.yourname.katvid.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {

    @Test
    fun `formats minutes, seconds and tenths`() {
        assertEquals("0:00.0", Formatters.duration(0))
        assertEquals("1:15.4", Formatters.duration(75_400))
        assertEquals("59:59.9", Formatters.duration(3_599_999))
    }

    @Test
    fun `adds hours for long videos`() {
        assertEquals("1:01:01.5", Formatters.duration(3_661_500))
    }

    @Test
    fun `negative time shows as zero`() {
        assertEquals("0:00.0", Formatters.duration(-500))
    }
}
