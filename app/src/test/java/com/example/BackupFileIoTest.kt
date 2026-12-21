package com.example

import com.example.backup.AzmCodec
import com.example.backup.BackupError
import com.example.backup.BackupException
import com.example.backup.BackupFileIo
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Pure-JVM tests for the content-based detection and strict UTF-8 helpers of
 * [BackupFileIo] (the SAF stream methods need a device/provider and are
 * exercised on-device).
 */
class BackupFileIoTest {

    // ---- kind detection (from content, never from extension) ----------------------

    @Test
    fun `azm magic bytes are detected as azm`() {
        val file = AzmCodec.encrypt("payload".toByteArray(), "password-12345".toCharArray())
        assertEquals(BackupFileIo.BackupKind.AZM, BackupFileIo.detectKind(file))
    }

    @Test
    fun `a json object is detected as json`() {
        val json = """{"magic":"diwani-backup"}""".toByteArray()
        assertEquals(BackupFileIo.BackupKind.JSON, BackupFileIo.detectKind(json))
    }

    @Test
    fun `json with a leading bom or whitespace is detected`() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            """{"magic":"diwani-backup"}""".toByteArray()
        assertEquals(BackupFileIo.BackupKind.JSON, BackupFileIo.detectKind(bom))

        val spaced = "\n\t  {\"a\":1}".toByteArray()
        assertEquals(BackupFileIo.BackupKind.JSON, BackupFileIo.detectKind(spaced))
    }

    @Test
    fun `unknown content is rejected`() {
        assertNull(BackupFileIo.detectKind("hello world".toByteArray()))
        assertNull(BackupFileIo.detectKind(ByteArray(0)))
        assertNull(BackupFileIo.detectKind("[1,2,3]".toByteArray())) // not our format
    }

    // ---- strict UTF-8 --------------------------------------------------------------

    @Test
    fun `valid utf8 with arabic and emoji decodes exactly`() {
        val text = "عربي 😀 نص"
        assertEquals(text, BackupFileIo.decodeUtf8(text.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun `malformed utf8 is rejected instead of replaced`() {
        // 0xC3 starts a 2-byte sequence; 0x28 is an illegal continuation byte.
        val malformed = byteArrayOf(0x7B.toByte(), 0xC3.toByte(), 0x28.toByte())
        try {
            BackupFileIo.decodeUtf8(malformed)
            fail("expected INVALID_JSON for malformed UTF-8")
        } catch (e: BackupException) {
            assertEquals(BackupError.INVALID_JSON, e.error)
        }
    }

    // ---- suggested file name --------------------------------------------------------

    @Test
    fun `suggested file name uses the timestamp and correct extension`() {
        val name = BackupFileIo.suggestedFileName(BackupFileIo.BackupKind.AZM, 0L)
        assertTrue(name.startsWith("diwani_backup_"))
        assertTrue(name.endsWith(".azm"))

        val jsonName = BackupFileIo.suggestedFileName(BackupFileIo.BackupKind.JSON, 0L)
        assertTrue(jsonName.endsWith(".json"))
    }

    // ---- stream-less byte helpers ----------------------------------------------------

    @Test
    fun `round trip through decodeUtf8 is byte exact for the golden payload`() {
        val bytes = "بيانات 123 \u0000\u0001".toByteArray(Charsets.UTF_8)
        assertArrayEquals(bytes, BackupFileIo.decodeUtf8(bytes).toByteArray(Charsets.UTF_8))
    }
}
