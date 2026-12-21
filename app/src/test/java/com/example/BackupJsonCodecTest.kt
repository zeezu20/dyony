package com.example

import com.example.backup.BackupData
import com.example.backup.BackupError
import com.example.backup.BackupException
import com.example.backup.BackupJsonCodec
import com.example.backup.BackupWarning
import com.example.backup.Base64Codec
import com.example.data.AppSetting
import com.example.data.Category
import com.example.data.Debt
import com.example.data.Expense
import com.example.data.Party
import com.example.data.Payment
import com.example.data.TeamMember
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests for the manual JSON backup codec. Robolectric supplies the platform
 * `org.json` implementation used on devices.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupJsonCodecTest {

    private val schemaVersion = 3

    private fun sampleData() = BackupData(
        parties = listOf(
            Party(id = 1, name = "أحمد", phone = "0770", partyType = "customer",
                createdAt = 1_700_000_000_000, preferredCurrency = "IQD",
                shareCode = "X1", isDeleted = false, deletedAt = null),
            Party(id = 2, name = "Ali", isDeleted = true, deletedAt = 1_700_000_100_000)
        ),
        debts = listOf(
            Debt(id = 10, partyId = 1, type = "credit", amount = 1250.5, currency = "IQD",
                date = 1_700_000_200_000, dueDate = null, note = "ملاحظة",
                collateral = "جهاز", collateralType = "device",
                collateralReturnedAt = null, originalExchangeRate = 1320.0,
                reminderDate = 1_700_000_300_000, attachmentPath = "a1.jpg",
                recordedBy = "admin", isDeleted = false, deletedAt = null),
            Debt(id = 11, partyId = 2, type = "debit", amount = 99.0, currency = "USD")
        ),
        payments = listOf(
            Payment(id = 20, debtId = 10, amount = 50.0, date = 1_700_000_400_000,
                exchangeRate = 1310.0, recordedBy = "admin", attachmentPath = null)
        ),
        expenses = listOf(
            Expense(id = 30, amount = 10.25, date = 1_700_000_500_000, categoryId = 40, note = "شاي"),
            Expense(id = 31, amount = 5.0, categoryId = null, note = null)
        ),
        categories = listOf(Category(id = 40, name = "مصاريف")),
        settings = listOf(
            AppSetting("language", "ar"),
            AppSetting("onboarding_seen", "true"),
            AppSetting("pin_code", "1234"),
            AppSetting("pin_enabled", "true")
        ),
        teamMembers = listOf(
            TeamMember(id = 50, name = "سارة", email = "s@x.com", role = "admin",
                isActive = true, createdAt = 1_700_000_600_000)
        )
    )

    private fun encode(data: BackupData = sampleData()): String =
        BackupJsonCodec.encode(
            data = data,
            schemaVersion = schemaVersion,
            appVersion = "1.098",
            createdAtUtc = BackupJsonCodec.formatUtc(1_700_000_700_000)
        )

    private fun assertRejected(expected: BackupError, json: String) {
        try {
            BackupJsonCodec.decode(json, schemaVersion)
            fail("expected BackupException($expected) but nothing was thrown")
        } catch (e: BackupException) {
            assertEquals(expected, e.error)
        }
    }

    /** Full document → parse back → every field must survive the trip. */
    @Test
    fun `roundtrip preserves every table and field`() {
        val original = sampleData()
        val decoded = BackupJsonCodec.decode(encode(original), schemaVersion)

        assertEquals(original.parties, decoded.data.parties)
        assertEquals(original.debts, decoded.data.debts)
        assertEquals(original.payments, decoded.data.payments)
        assertEquals(original.expenses, decoded.data.expenses)
        assertEquals(original.categories, decoded.data.categories)
        assertEquals(original.teamMembers, decoded.data.teamMembers)
        assertTrue(decoded.warnings.isEmpty())
    }

    @Test
    fun `document header contains the required keys`() {
        val root = JSONObject(encode())
        assertEquals("diwani-backup", root.getString("magic"))
        assertEquals(3, root.getInt("schemaVersion"))
        assertEquals(1, root.getInt("formatVersion"))
        assertEquals("diwaniDB", root.getString("databaseName"))
        assertEquals("1.098", root.getString("appVersion"))
        assertTrue(root.getString("createdAtUtc").endsWith("Z"))
        val entities = root.getJSONArray("entities")
        assertEquals(7, entities.length())
        val entityNames = (0 until entities.length()).map { entities.getString(it) }.toSet()
        assertEquals(
            setOf("parties", "debts", "payments", "expenses", "categories", "settings", "teamMembers"),
            entityNames
        )
        val counts = root.getJSONObject("counts")
        assertEquals(2, counts.getInt("parties"))
        assertEquals(2, counts.getInt("settings")) // pin_code/pin_enabled excluded
        val data = root.getJSONObject("data")
        for (key in listOf("parties", "debts", "payments", "expenses", "categories", "settings", "teamMembers")) {
            assertTrue("missing $key", data.has(key))
        }
    }

    // ---- PIN exclusion -----------------------------------------------------------

    @Test
    fun `pin settings are excluded from the exported document`() {
        val json = encode()
        assertFalse(json.contains("pin_code"))
        assertFalse(json.contains("pin_enabled"))
        assertFalse(json.contains("1234"))
    }

    @Test
    fun `pin settings inside an incoming file are stripped on import`() {
        // Hand-craft a file that carries PIN rows (e.g. written by another tool).
        val root = JSONObject(encode())
        val settings = root.getJSONObject("data").getJSONArray("settings")
        settings.put(JSONObject().put("key", "pin_code").put("value", "9999"))
        settings.put(JSONObject().put("key", "pin_enabled").put("value", "true"))
        root.getJSONObject("counts").put("settings", settings.length())

        val decoded = BackupJsonCodec.decode(root.toString(), schemaVersion)
        assertFalse(decoded.data.settings.any { it.key == "pin_code" })
        assertFalse(decoded.data.settings.any { it.key == "pin_enabled" })
        assertTrue(decoded.data.settings.any { it.key == "language" })
    }

    // ---- validation failures -----------------------------------------------------

    @Test
    fun `wrong magic is rejected`() {
        val json = encode().replace("diwani-backup", "other-backup", ignoreCase = false)
        assertRejected(BackupError.WRONG_MAGIC_JSON, json)
    }

    @Test
    fun `file from a newer schema is rejected as unsupported`() {
        try {
            BackupJsonCodec.decode(encode(), expectedSchemaVersion = 2)
            fail("expected SCHEMA_NEWER")
        } catch (e: BackupException) {
            assertEquals(BackupError.SCHEMA_NEWER, e.error)
        }
    }

    @Test
    fun `file from an older schema is rejected as unsupported`() {
        try {
            BackupJsonCodec.decode(encode(), expectedSchemaVersion = 4)
            fail("expected SCHEMA_OLDER")
        } catch (e: BackupException) {
            assertEquals(BackupError.SCHEMA_OLDER, e.error)
        }
    }

    @Test
    fun `malformed json is rejected`() {
        assertRejected(BackupError.INVALID_JSON, "{not json")
        assertRejected(BackupError.INVALID_JSON, "")
        assertRejected(BackupError.INVALID_JSON, "[]")
    }

    @Test
    fun `missing table is rejected`() {
        val root = JSONObject(encode())
        root.getJSONObject("data").remove("payments")
        // counts still claims 1 payment, but the table itself is gone first.
        assertRejected(BackupError.MISSING_TABLE, root.toString())
    }

    @Test
    fun `counts mismatch is rejected`() {
        val root = JSONObject(encode())
        root.getJSONObject("counts").put("debts", 99)
        assertRejected(BackupError.COUNT_MISMATCH, root.toString())
    }

    @Test
    fun `extra count key is rejected`() {
        val root = JSONObject(encode())
        root.getJSONObject("counts").put("ghosts", 1)
        assertRejected(BackupError.UNKNOWN_TABLE, root.toString())
    }

    @Test
    fun `missing counts entry is rejected`() {
        val root = JSONObject(encode())
        root.getJSONObject("counts").remove("teamMembers")
        assertRejected(BackupError.COUNT_MISMATCH, root.toString())
    }

    @Test
    fun `duplicate primary key is rejected`() {
        val root = JSONObject(encode())
        val parties = root.getJSONObject("data").getJSONArray("parties")
        parties.put(parties.getJSONObject(0)) // same id twice
        root.getJSONObject("counts").put("parties", 3)
        assertRejected(BackupError.PRIMARY_KEY_CONFLICT, root.toString())
    }

    @Test
    fun `missing required field is rejected`() {
        val root = JSONObject(encode())
        root.getJSONObject("data").getJSONArray("debts").getJSONObject(0).remove("amount")
        assertRejected(BackupError.INVALID_JSON, root.toString())
    }

    @Test
    fun `wrong field type is rejected`() {
        val root = JSONObject(encode())
        root.getJSONObject("data").getJSONArray("parties").getJSONObject(0).put("id", "one")
        assertRejected(BackupError.INVALID_JSON, root.toString())
    }

    @Test
    fun `wrong boolean type is rejected`() {
        val root = JSONObject(encode())
        root.getJSONObject("data").getJSONArray("parties").getJSONObject(0).put("isDeleted", "true")
        assertRejected(BackupError.INVALID_JSON, root.toString())
    }

    @Test
    fun `non integral id is rejected`() {
        val root = JSONObject(encode())
        root.getJSONObject("data").getJSONArray("categories").getJSONObject(0).put("id", 1.5)
        assertRejected(BackupError.INVALID_JSON, root.toString())
    }

    @Test
    fun `unknown extra fields are ignored`() {
        val root = JSONObject(encode())
        root.getJSONObject("data").getJSONArray("parties").getJSONObject(0).put("futureField", 42)
        root.put("futureTopLevel", "ignored")
        val decoded = BackupJsonCodec.decode(root.toString(), schemaVersion)
        assertEquals(2, decoded.data.parties.size)
    }

    @Test
    fun `oversized document is rejected`() {
        val big = " ".repeat(BackupJsonCodec.MAX_JSON_BYTES + 1)
        assertRejected(BackupError.FILE_TOO_LARGE, big)
    }

    @Test
    fun `deeply nested document is rejected`() {
        val depth = BackupJsonCodec.MAX_NESTING_DEPTH + 1
        var inner = "1"
        repeat(depth) { inner = "{\"k\":" + inner + "}" }
        val bomb = "{\"magic\":\"diwani-backup\",\"x\":" + inner + "}"
        assertRejected(BackupError.INVALID_JSON, bomb)
    }

    // ---- relations ----------------------------------------------------------------

    @Test
    fun `orphan relations are accepted with a warning`() {
        val root = JSONObject(encode())
        // debt 11 now points at a party that does not exist
        root.getJSONObject("data").getJSONArray("debts").getJSONObject(1).put("partyId", 777)
        val decoded = BackupJsonCodec.decode(root.toString(), schemaVersion)
        assertEquals(setOf(BackupWarning.ORPHAN_RELATIONS), decoded.warnings)
        assertEquals(2, decoded.data.debts.size)
    }

    @Test
    fun `valid relations produce no warnings`() {
        val decoded = BackupJsonCodec.decode(encode(), schemaVersion)
        assertTrue(decoded.warnings.isEmpty())
    }

    // ---- null handling -------------------------------------------------------------

    @Test
    fun `explicit json nulls decode to kotlin nulls`() {
        val decoded = BackupJsonCodec.decode(encode(), schemaVersion)
        val debt = decoded.data.debts.first { it.id == 11 }
        assertEquals(null, debt.dueDate)
        assertEquals(null, debt.note)
        assertEquals(null, debt.attachmentPath)
        val expense = decoded.data.expenses.first { it.id == 31 }
        assertEquals(null, expense.categoryId)
    }

    @Test
    fun `json null for a required field is rejected`() {
        val root = JSONObject(encode())
        root.getJSONObject("data").getJSONArray("categories").getJSONObject(0).put("name", JSONObject.NULL)
        assertRejected(BackupError.INVALID_JSON, root.toString())
    }

    // ---- document hygiene ----------------------------------------------------------

    @Test
    fun `leading BOM is accepted`() {
        val decoded = BackupJsonCodec.decode("\uFEFF" + encode(), schemaVersion)
        assertEquals(2, decoded.data.parties.size)
    }

    @Test
    fun `content after the document is rejected`() {
        assertRejected(BackupError.INVALID_JSON, encode() + " trailing garbage")
        assertRejected(BackupError.INVALID_JSON, encode() + "{}")
    }

    @Test
    fun `different database name is rejected`() {
        val root = JSONObject(encode())
        root.put("databaseName", "some_other_db")
        assertRejected(BackupError.WRONG_DATABASE_NAME, root.toString())
    }

    @Test
    fun `unknown table in data is rejected`() {
        val root = JSONObject(encode())
        root.getJSONObject("data").put("ghosts", JSONArray())
        assertRejected(BackupError.UNKNOWN_TABLE, root.toString())
    }

    @Test
    fun `duplicate name in entities is rejected`() {
        val root = JSONObject(encode())
        root.put("entities", JSONArray().apply {
            listOf("parties", "parties", "debts", "payments", "expenses", "categories", "settings")
                .forEach { put(it) }
        })
        assertRejected(BackupError.UNKNOWN_TABLE, root.toString())
    }

    @Test
    fun `unknown name in entities is rejected`() {
        val root = JSONObject(encode())
        root.put("entities", JSONArray().apply {
            listOf("parties", "debts", "payments", "expenses", "categories", "settings", "ghosts")
                .forEach { put(it) }
        })
        assertRejected(BackupError.UNKNOWN_TABLE, root.toString())
    }

    @Test
    fun `zero primary key is rejected`() {
        val root = JSONObject(encode())
        root.getJSONObject("data").getJSONArray("parties").getJSONObject(0).put("id", 0)
        assertRejected(BackupError.INVALID_ID, root.toString())
    }

    // ---- number fidelity ------------------------------------------------------------

    @Test
    fun `non finite amount cannot be encoded`() {
        val data = sampleData().copy(
            debts = listOf(Debt(id = 1, partyId = 1, type = "credit", amount = Double.NaN, currency = "USD"))
        )
        try {
            encode(data)
            fail("expected INVALID_JSON for NaN")
        } catch (e: BackupException) {
            assertEquals(BackupError.INVALID_JSON, e.error)
        }
    }

    @Test
    fun `nan in an incoming file is rejected`() {
        val json = encode().replace(
            "\"amount\":1250.5",
            "\"amount\":NaN"
        )
        assertRejected(BackupError.INVALID_JSON, json)
    }

    @Test
    fun `long max value survives the round trip exactly`() {
        val data = sampleData().copy(
            debts = listOf(
                Debt(id = 1, partyId = 1, type = "credit", amount = 1.0, currency = "USD",
                    date = Long.MAX_VALUE)
            )
        )
        val decoded = BackupJsonCodec.decode(encode(data), schemaVersion)
        assertEquals(Long.MAX_VALUE, decoded.data.debts[0].date)
    }

    @Test
    fun `double precision survives the round trip exactly`() {
        val tricky = 0.1 + 0.2 // 0.30000000000000004
        val data = sampleData().copy(
            payments = listOf(Payment(id = 1, debtId = 1, amount = tricky))
        )
        val decoded = BackupJsonCodec.decode(encode(data), schemaVersion)
        assertEquals(tricky, decoded.data.payments[0].amount, 0.0)
    }

    @Test
    fun `arabic emoji newlines quotes and backslashes survive the round trip`() {
        val nasty = "عربي 😀\n\"اقتباس\" \\ مائل\t"
        val data = sampleData().copy(
            parties = listOf(Party(id = 1, name = nasty)),
            debts = emptyList(), payments = emptyList(), expenses = emptyList(),
            categories = emptyList(), settings = emptyList(), teamMembers = emptyList()
        )
        val decoded = BackupJsonCodec.decode(encode(data), schemaVersion)
        assertEquals(nasty, decoded.data.parties[0].name)
    }

    @Test
    fun `duplicate raw json key is rejected`() {
        // A duplicated key in the raw text (parties appears twice in counts).
        val json = encode().replace(
            "\"parties\":2",
            "\"parties\":2,\"parties\":2"
        )
        try {
            BackupJsonCodec.decode(json, schemaVersion)
            fail("expected a rejection for the duplicate key")
        } catch (e: BackupException) {
            // AOSP org.json throws on duplicate keys → INVALID_JSON; other
            // implementations may collapse them → caught by the counts checks.
            assertTrue(
                e.error == BackupError.INVALID_JSON || e.error == BackupError.COUNT_MISMATCH
            )
        }
    }

    @Test
    fun `empty database round trips to empty`() {
        val decoded = BackupJsonCodec.decode(encode(BackupData()), schemaVersion)
        assertEquals(0, decoded.data.parties.size)
        assertEquals(0, decoded.data.debts.size)
        assertEquals(0, decoded.data.payments.size)
        assertEquals(0, decoded.data.expenses.size)
        assertEquals(0, decoded.data.categories.size)
        assertEquals(0, decoded.data.settings.size)
        assertEquals(0, decoded.data.teamMembers.size)
        assertTrue(decoded.warnings.isEmpty())
    }

    // ---- embedded attachments ------------------------------------------------------

    @Test
    fun `attachments round trip`() {
        val original = sampleData().copy(
            attachments = mapOf(
                "a1.jpg" to Base64Codec.encode("fake-jpeg-bytes".toByteArray()),
                "invoice_scan_2.jpg" to Base64Codec.encode(ByteArray(100) { it.toByte() })
            )
        )
        val decoded = BackupJsonCodec.decode(encode(original), schemaVersion)
        assertEquals(original.attachments, decoded.data.attachments)
        assertTrue(decoded.warnings.isEmpty())
    }

    @Test
    fun `empty attachments are omitted from the document`() {
        assertFalse(JSONObject(encode()).has("attachments"))
    }

    @Test
    fun `file without attachments section decodes to empty map`() {
        // Files created before this feature: no `attachments` key at all.
        val decoded = BackupJsonCodec.decode(encode(), schemaVersion)
        assertEquals(emptyMap<String, String>(), decoded.data.attachments)
    }

    @Test
    fun `invalid base64 attachment is rejected`() {
        val root = JSONObject(encode())
        root.put("attachments", JSONObject().put("a1.jpg", "not base64!!"))
        assertRejected(BackupError.INVALID_ATTACHMENT, root.toString())
    }

    @Test
    fun `empty attachment payload is rejected`() {
        val root = JSONObject(encode())
        root.put("attachments", JSONObject().put("a1.jpg", ""))
        assertRejected(BackupError.INVALID_ATTACHMENT, root.toString())
    }

    @Test
    fun `non string attachment payload is rejected`() {
        val root = JSONObject(encode())
        root.put("attachments", JSONObject().put("a1.jpg", 42))
        assertRejected(BackupError.INVALID_ATTACHMENT, root.toString())
    }

    @Test
    fun `attachment section of wrong type is rejected`() {
        val root = JSONObject(encode())
        root.put("attachments", "not an object")
        assertRejected(BackupError.INVALID_ATTACHMENT, root.toString())
    }

    @Test
    fun `attachment name with directory traversal is rejected`() {
        val root = JSONObject(encode())
        root.put("attachments", JSONObject().put("../evil.jpg", "Zg=="))
        assertRejected(BackupError.INVALID_ATTACHMENT, root.toString())
    }

    @Test
    fun `attachment name with subdirectory is rejected`() {
        val root = JSONObject(encode())
        root.put("attachments", JSONObject().put("sub/evil.jpg", "Zg=="))
        assertRejected(BackupError.INVALID_ATTACHMENT, root.toString())
    }

    @Test
    fun `missing embedded attachment is reported as a warning`() {
        // The sample data references a1.jpg but the file embeds something else.
        val root = JSONObject(encode())
        root.put("attachments", JSONObject().put("other.jpg", "Zg=="))
        val decoded = BackupJsonCodec.decode(root.toString(), schemaVersion)
        assertTrue(decoded.warnings.contains(BackupWarning.ATTACHMENT_MISSING))
    }

    @Test
    fun `complete embedded attachments produce no warning`() {
        val root = JSONObject(encode())
        root.put("attachments", JSONObject().put("a1.jpg", "Zg=="))
        val decoded = BackupJsonCodec.decode(root.toString(), schemaVersion)
        assertFalse(decoded.warnings.contains(BackupWarning.ATTACHMENT_MISSING))
    }

    @Test
    fun `old file without attachments never warns about them`() {
        // References a1.jpg but has no `attachments` section (pre-feature file).
        val decoded = BackupJsonCodec.decode(encode(), schemaVersion)
        assertFalse(decoded.warnings.contains(BackupWarning.ATTACHMENT_MISSING))
    }
}
