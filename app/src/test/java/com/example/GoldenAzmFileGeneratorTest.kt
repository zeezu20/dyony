package com.example

import com.example.backup.AzmCodec
import org.junit.Test
import java.io.File

/**
 * ONE-SHOT generator for `src/test/resources/golden_v1.azm`.
 * Run once, verify the file exists, then delete this class — the permanent
 * reader test lives in [GoldenAzmFileTest].
 */
class GoldenAzmFileGeneratorTest {

    @Test
    fun `generate the golden azm file only when it does not exist yet`() {
        val target = File("src/test/resources/golden_v1.azm")
        if (target.exists()) {
            // The golden file is frozen; never overwrite it (a regeneration
            // would silently mask format breaks).
            return
        }
        val payload = GOLDEN_PAYLOAD.toByteArray(Charsets.UTF_8)
        val file = AzmCodec.encrypt(payload, GOLDEN_PASSWORD.toCharArray())
        target.parentFile.mkdirs()
        target.writeBytes(file)
        println("WROTE ${target.absolutePath} (${file.size} bytes)")
        // Must be readable back with the same password.
        val roundTrip = AzmCodec.decrypt(target.readBytes(), GOLDEN_PASSWORD.toCharArray())
        assert(roundTrip.contentEquals(payload))
    }

    companion object {
        const val GOLDEN_PASSWORD = "golden-password-123"
        val GOLDEN_PAYLOAD = """
            {"magic":"diwani-backup","formatVersion":1,"schemaVersion":3,
             "databaseName":"diwaniDB","golden":true,"note":"frozen v1 sample — Arabic: مرحبا 😀"}
        """.trimIndent()
    }
}
