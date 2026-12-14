package com.example

import com.example.utils.parseLatestRelease
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GithubReleaseParserTest {

    private val releaseJson = """
        {
          "tag_name": "v1.094",
          "body": "إصلاحات وتحسينات",
          "assets": [
            {"name": "notes.txt", "browser_download_url": "https://x/notes.txt"},
            {"name": "Diwani-1.094-release.apk", "browser_download_url": "https://x/app.apk"}
          ]
        }
    """.trimIndent()

    @Test
    fun `extracts version notes and apk url`() {
        val info = parseLatestRelease(releaseJson)!!
        assertEquals("1.094", info.version)
        assertEquals("إصلاحات وتحسينات", info.notes)
        assertEquals("https://x/app.apk", info.apkUrl)
    }

    @Test
    fun `malformed response or missing apk yields null`() {
        assertNull(parseLatestRelease("not json"))
        assertNull(parseLatestRelease("""{"tag_name":"v1.094","assets":[]}"""))
    }
}
