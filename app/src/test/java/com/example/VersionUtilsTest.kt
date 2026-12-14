package com.example

import com.example.utils.isNewer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionUtilsTest {

    @Test
    fun `compares parts numerically not as decimal or text`() {
        assertTrue(isNewer("1.100", "1.99"))
        assertTrue(isNewer("1.093", "1.092"))
        assertTrue(isNewer("2.000", "1.999"))
        assertFalse(isNewer("1.092", "1.092"))
        assertFalse(isNewer("1.091", "1.092"))
    }

    @Test
    fun `handles v prefix and malformed values safely`() {
        assertTrue(isNewer("v1.093", "1.092"))
        assertFalse(isNewer("garbage", "1.092"))
        assertFalse(isNewer("", ""))
    }
}
