package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.backup.Base64Codec
import com.example.data.Debt
import com.example.data.Payment
import com.example.utils.AttachmentBackup
import com.example.utils.AttachmentStore
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Tests for embedding/restoring attachment images. Image re-encoding itself
 * needs real bitmap decoding (device-only); the collection fallback, the
 * Base64 wiring and the path-traversal guards are covered here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AttachmentBackupTest {

    private lateinit var app: Application

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        AttachmentStore.dir(app).listFiles()?.forEach { it.delete() }
    }

    private fun debtWith(path: String?) =
        Debt(id = 10, partyId = 1, type = "credit", amount = 1.0, currency = "USD",
            attachmentPath = path)

    // ---- collect -------------------------------------------------------------------

    @Test
    fun `collect embeds referenced files as base64`() {
        val payload = "not-a-real-image-but-decodable-as-bytes".toByteArray()
        File(AttachmentStore.dir(app), "a1.jpg").writeBytes(payload)

        val result = AttachmentBackup.collect(
            app,
            debts = listOf(debtWith("a1.jpg")),
            payments = emptyList()
        )

        assertEquals(setOf("a1.jpg"), result.keys)
        assertArrayEquals(payload, Base64Codec.decode(result.getValue("a1.jpg")))
    }

    @Test
    fun `collect skips missing files without failing`() {
        val result = AttachmentBackup.collect(
            app,
            debts = listOf(debtWith("ghost.jpg"), debtWith(null)),
            payments = listOf(Payment(id = 20, debtId = 10, amount = 1.0, attachmentPath = "gone.jpg"))
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun `collect returns empty map when nothing references an attachment`() {
        val result = AttachmentBackup.collect(
            app,
            debts = listOf(debtWith(null)),
            payments = emptyList()
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun `collect accepts a legacy absolute path and keeps the base name`() {
        val payload = "legacy".toByteArray()
        File(AttachmentStore.dir(app), "old.jpg").writeBytes(payload)

        val result = AttachmentBackup.collect(
            app,
            debts = listOf(debtWith("/data/user/0/app/files/attachments/old.jpg")),
            payments = emptyList()
        )

        assertEquals(setOf("old.jpg"), result.keys)
    }

    // ---- writeBack -----------------------------------------------------------------

    @Test
    fun `writeBack stores files in the attachments directory`() {
        AttachmentBackup.writeBack(app, mapOf("restored.jpg" to byteArrayOf(1, 2, 3)))

        val written = File(AttachmentStore.dir(app), "restored.jpg")
        assertTrue(written.exists())
        assertArrayEquals(byteArrayOf(1, 2, 3), written.readBytes())
    }

    @Test
    fun `writeBack skips names that try to escape the directory`() {
        AttachmentBackup.writeBack(
            app,
            mapOf(
                "../evil.jpg" to byteArrayOf(1),
                "sub/evil.jpg" to byteArrayOf(2),
                ".." to byteArrayOf(3),
                "" to byteArrayOf(4)
            )
        )

        assertFalse(File(app.filesDir, "evil.jpg").exists())
        assertFalse(File(AttachmentStore.dir(app), "evil.jpg").exists())
        assertEquals(0, AttachmentStore.dir(app).listFiles()?.size ?: 0)
    }

    @Test
    fun `writeBack never overwrites an existing file`() {
        val original = "original".toByteArray()
        File(AttachmentStore.dir(app), "keep.jpg").writeBytes(original)

        AttachmentBackup.writeBack(app, mapOf("keep.jpg" to "foreign".toByteArray()))

        assertArrayEquals(original, File(AttachmentStore.dir(app), "keep.jpg").readBytes())
    }

    @Test
    fun `writeBack ignores empty payloads`() {
        AttachmentBackup.writeBack(app, mapOf("empty.jpg" to ByteArray(0)))
        assertFalse(File(AttachmentStore.dir(app), "empty.jpg").exists())
    }
}
