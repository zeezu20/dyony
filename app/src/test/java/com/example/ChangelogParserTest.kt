package com.example

import com.example.utils.parseChangelog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChangelogParserTest {

    private val json = """
        {"versions":[
          {"version":"1.093","date":"2026-12-14","added":["ميزة"],"fixed":["إصلاح"],"improved":[]},
          {"version":"1.092","date":"2026-12-13","added":[],"fixed":[],"improved":["تحسين"]}
        ]}
    """.trimIndent()

    @Test
    fun `parses newest first and keeps sections`() {
        val entries = parseChangelog(json)
        assertEquals(2, entries.size)
        assertEquals("1.093", entries[0].version)
        assertEquals(listOf("ميزة"), entries[0].added)
        assertEquals(listOf("إصلاح"), entries[0].fixed)
        assertTrue(entries[0].improved.isEmpty())
        assertEquals("1.092", entries[1].version)
    }

    @Test
    fun `malformed json never throws`() {
        assertTrue(parseChangelog("not json").isEmpty())
        assertTrue(parseChangelog("""{"versions":"oops"}""").isEmpty())
    }
}
