package com.example

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.backup.BackupData
import com.example.backup.BackupError
import com.example.backup.BackupException
import com.example.backup.BackupManager
import com.example.backup.Base64Codec
import com.example.data.AppDatabase
import com.example.data.AppSetting
import com.example.data.Category
import com.example.data.Debt
import com.example.data.Expense
import com.example.data.Party
import com.example.data.Payment
import com.example.data.TeamMember
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Room-backed tests for [BackupManager]: snapshot, atomic restore, PIN
 * preservation, rollback on failure and JSON round trips.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupManagerTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private lateinit var manager: BackupManager

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        manager = BackupManager(
            db = db,
            appVersionName = "1.098",
            appVersionCode = 1098,
            nowProvider = { 1_700_000_700_000L }
        )
    }

    @After
    fun teardown() {
        db.close()
    }

    private suspend fun seedSmallDatabase() {
        val dao = db.backupDao()
        dao.insertParties(listOf(Party(id = 1, name = "أحمد"), Party(id = 2, name = "Ali")))
        dao.insertDebts(listOf(Debt(id = 10, partyId = 1, type = "credit", amount = 100.0, currency = "USD")))
        dao.insertPayments(listOf(Payment(id = 20, debtId = 10, amount = 40.0)))
        dao.insertExpenses(listOf(Expense(id = 30, amount = 5.0)))
        dao.insertCategories(listOf(Category(id = 40, name = "مصاريف")))
        dao.insertSettings(
            listOf(
                AppSetting("language", "ar"),
                AppSetting("pin_code", "1234"),
                AppSetting("pin_enabled", "true")
            )
        )
        dao.insertTeamMembers(listOf(TeamMember(id = 50, name = "سارة")))
    }

    // ---- snapshot -----------------------------------------------------------------

    @Test
    fun `snapshot reads all seven tables`() = runBlocking {
        seedSmallDatabase()
        val snapshot = manager.snapshot()

        assertEquals(2, snapshot.parties.size)
        assertEquals(1, snapshot.debts.size)
        assertEquals(1, snapshot.payments.size)
        assertEquals(1, snapshot.expenses.size)
        assertEquals(1, snapshot.categories.size)
        assertEquals(1, snapshot.teamMembers.size)
        assertEquals("أحمد", snapshot.parties[0].name)
        assertEquals(100.0, snapshot.debts[0].amount, 0.0)
    }

    @Test
    fun `snapshot never contains the pin settings`() = runBlocking {
        seedSmallDatabase()
        val snapshot = manager.snapshot()
        assertEquals(listOf("language"), snapshot.settings.map { it.key })
    }

    // ---- restore ------------------------------------------------------------------

    @Test
    fun `restore replaces all tables with the incoming data`() = runBlocking {
        seedSmallDatabase()
        val snapshot = manager.snapshot()

        // Wipe the "device" and change everything.
        val dao = db.backupDao()
        dao.clearParties(); dao.clearDebts(); dao.clearPayments()
        dao.clearExpenses(); dao.clearCategories(); dao.clearTeamMembers()
        dao.insertParties(listOf(Party(id = 99, name = "غيره")))

        manager.restore(snapshot)

        val after = manager.snapshot()
        assertEquals(listOf("أحمد", "Ali"), after.parties.map { it.name })
        assertEquals(1, after.debts.size)
        assertEquals(1, after.payments.size)
        assertEquals(1, after.expenses.size)
        assertEquals(1, after.categories.size)
        assertEquals(1, after.teamMembers.size)
        assertEquals(1, after.settings.size) // only `language` — no pin in the file
    }

    @Test
    fun `snapshot and restore include soft deleted rows with their ids`() = runBlocking {
        val dao = db.backupDao()
        val deletedParty = Party(id = 7, name = "محذوف", isDeleted = true, deletedAt = 1_700_000_100_000L)
        val deletedDebt = Debt(
            id = 70, partyId = 7, type = "credit", amount = 10.0, currency = "USD",
            isDeleted = true, deletedAt = 1_700_000_100_000L
        )
        dao.insertParties(listOf(Party(id = 6, name = "موجود"), deletedParty))
        dao.insertDebts(listOf(deletedDebt))

        val snapshot = manager.snapshot()
        assertEquals(listOf(6, 7), snapshot.parties.map { it.id })
        assertEquals(listOf(deletedParty), snapshot.parties.filter { it.isDeleted })

        // Wipe and restore: soft-deleted rows must come back with their ids.
        dao.clearParties(); dao.clearDebts()
        manager.restore(snapshot)
        val after = manager.snapshot()
        assertEquals(listOf(6, 7), after.parties.map { it.id })
        assertEquals(deletedParty, after.parties.first { it.id == 7 })
        assertEquals(deletedDebt, after.debts.first { it.id == 70 })
    }

    @Test
    fun `restore preserves the local pin settings`() = runBlocking {
        seedSmallDatabase() // local pin_code=1234, pin_enabled=true
        val snapshot = manager.snapshot() // file has NO pin rows

        // Incoming file claims different pin values (attacker or old tool).
        val incoming = snapshot.copy(
            settings = snapshot.settings + listOf(
                AppSetting("pin_code", "9999"),
                AppSetting("pin_enabled", "false")
            )
        )
        manager.restore(incoming)

        val dao = db.backupDao()
        val settings = dao.getAllSettings().associateBy { it.key }
        assertEquals("1234", settings["pin_code"]?.value)      // untouched
        assertEquals("true", settings["pin_enabled"]?.value)   // untouched
        assertEquals("ar", settings["language"]?.value)
    }

    @Test
    fun `failed restore rolls back and keeps the original data`() = runBlocking {
        seedSmallDatabase()
        val before = manager.snapshot()

        // Duplicate primary key inside the incoming data makes the insert
        // fail after the clears already ran — the transaction must roll back.
        val corrupt = before.copy(
            parties = listOf(
                Party(id = 7, name = "أ"),
                Party(id = 7, name = "ب")
            )
        )
        try {
            manager.restore(corrupt)
            fail("expected a BackupException")
        } catch (e: BackupException) {
            // expected
        }

        val after = manager.snapshot()
        assertEquals(before.parties.map { it.name }.sorted(), after.parties.map { it.name }.sorted())
        assertEquals(before.debts, after.debts)
        assertEquals(before.payments, after.payments)
        assertEquals(before.settings, after.settings)
        assertEquals(before.teamMembers, after.teamMembers)
    }

    @Test
    fun `restore into an empty database works`() = runBlocking {
        val empty = BackupData()
        manager.restore(empty)
        val snapshot = manager.snapshot()
        assertEquals(0, snapshot.parties.size)
        assertEquals(0, snapshot.settings.size)
    }

    // ---- JSON round trip through the manager --------------------------------------

    @Test
    fun `encode then decode round trip preserves data and schema version`() = runBlocking {
        seedSmallDatabase()
        val snapshot = manager.snapshot()

        val json = manager.encodeJson(snapshot)
        val decoded = manager.decodeJson(json)

        assertEquals(snapshot.parties, decoded.data.parties)
        assertEquals(snapshot.debts, decoded.data.debts)
        assertEquals(snapshot.payments, decoded.data.payments)
        assertEquals(snapshot.expenses, decoded.data.expenses)
        assertEquals(snapshot.categories, decoded.data.categories)
        assertEquals(snapshot.settings, decoded.data.settings)
        assertEquals(snapshot.teamMembers, decoded.data.teamMembers)
        assertTrue(json.contains("\"schemaVersion\":3"))
        assertTrue(json.contains("\"createdAtUtc\":\"2023-11-14"))
    }

    @Test
    fun `decode rejects a file from a different schema version`() = runBlocking {
        seedSmallDatabase()
        val json = manager.encodeJson(manager.snapshot())
        try {
            BackupJsonCodecShim.decodeWithDifferentSchema(json)
            fail("expected SCHEMA_NEWER")
        } catch (e: BackupException) {
            assertEquals(BackupError.SCHEMA_NEWER, e.error)
        }
    }

    @Test
    fun `pin values never appear in the encoded json`() = runBlocking {
        seedSmallDatabase()
        val json = manager.encodeJson(manager.snapshot())
        assertFalse(json.contains("pin_code"))
        assertFalse(json.contains("1234"))
    }

    @Test
    fun `database name constant matches the value used by the backup format`() {
        assertEquals("diwaniDB", com.example.data.AppDatabase.DATABASE_NAME)
        val json = manager.encodeJson(BackupData())
        assertTrue(json.contains("\"databaseName\":\"diwaniDB\""))
    }

    @Test
    fun `thousands of records survive snapshot, json and restore intact`() = runBlocking {
        val dao = db.backupDao()
        val parties = (1..2_000).map { Party(id = it, name = "شخص $it") }
        val debts = (1..3_000).map {
            Debt(id = it, partyId = ((it - 1) % 2_000) + 1, type = "credit",
                amount = it.toDouble(), currency = "USD")
        }
        val payments = (1..2_000).map {
            Payment(id = it, debtId = ((it - 1) % 3_000) + 1, amount = 1.25)
        }
        val expenses = (1..1_000).map { Expense(id = it, amount = 2.5) }
        val categories = (1..50).map { Category(id = it, name = "تصنيف $it") }
        val settings = (1..100).map { AppSetting("k$it", "v$it") }
        val members = (1..20).map { TeamMember(id = it, name = "عضو $it") }

        dao.insertParties(parties)
        dao.insertDebts(debts)
        dao.insertPayments(payments)
        dao.insertExpenses(expenses)
        dao.insertCategories(categories)
        dao.insertSettings(settings)
        dao.insertTeamMembers(members)

        val snapshot = manager.snapshot()
        assertEquals(2_000, snapshot.parties.size)
        assertEquals(3_000, snapshot.debts.size)

        // JSON round trip of the big snapshot.
        val decoded = manager.decodeJson(manager.encodeJson(snapshot))
        assertEquals(snapshot.parties, decoded.data.parties)
        assertEquals(snapshot.debts, decoded.data.debts)
        assertEquals(snapshot.payments, decoded.data.payments)

        // Replace the database with its own snapshot: everything must match.
        manager.restore(snapshot)
        val after = manager.snapshot()
        assertEquals(parties, after.parties)
        assertEquals(debts, after.debts)
        assertEquals(payments, after.payments)
        assertEquals(expenses, after.expenses)
        assertEquals(categories, after.categories)
        assertEquals(settings, after.settings)
        assertEquals(members, after.teamMembers)
    }

    // ---- embedded attachments ------------------------------------------------------

    @Test
    fun `snapshot passes data to the attachment collector and keeps its result`() = runBlocking {
        seedSmallDatabase()
        val seen = mutableListOf<BackupData>()
        val collecting = BackupManager(
            db = db,
            appVersionName = "1.098",
            appVersionCode = 1098,
            nowProvider = { 1_700_000_700_000L },
            attachmentCollector = { data ->
                seen.add(data)
                mapOf("a1.jpg" to "Zg==")
            }
        )

        val snapshot = collecting.snapshot()

        assertEquals(mapOf("a1.jpg" to "Zg=="), snapshot.attachments)
        assertEquals(1, seen.size)
        assertEquals(1, seen[0].debts.size) // collector sees the snapshot rows
    }

    @Test
    fun `snapshot embeds nothing without a collector`() = runBlocking {
        seedSmallDatabase()
        val snapshot = manager.snapshot()
        assertTrue(snapshot.attachments.isEmpty())
    }

    @Test
    fun `restore hands decoded attachments to the writer`() = runBlocking {
        seedSmallDatabase()
        var written: Map<String, ByteArray>? = null
        val restoring = BackupManager(
            db = db,
            appVersionName = "1.098",
            appVersionCode = 1098,
            nowProvider = { 1_700_000_700_000L },
            attachmentWriter = { written = it }
        )
        val payload = Base64Codec.encode(byteArrayOf(1, 2, 3, 4))
        val snapshot = manager.snapshot().copy(attachments = mapOf("a1.jpg" to payload))

        restoring.restore(snapshot)

        assertArrayEquals(byteArrayOf(1, 2, 3, 4), written?.get("a1.jpg"))
        // The tables were restored too — attachments never break the restore.
        assertEquals(2, db.backupDao().countParties())
    }

    @Test
    fun `restore without attachments never calls the writer`() = runBlocking {
        seedSmallDatabase()
        var called = false
        val restoring = BackupManager(
            db = db,
            appVersionName = "1.098",
            appVersionCode = 1098,
            nowProvider = { 1_700_000_700_000L },
            attachmentWriter = { called = true }
        )

        restoring.restore(manager.snapshot())

        assertFalse(called)
    }

    /** Helper: decode against schema version 2 while the file declares 3. */
    private object BackupJsonCodecShim {
        fun decodeWithDifferentSchema(json: String) =
            com.example.backup.BackupJsonCodec.decode(json, expectedSchemaVersion = 2)
    }
}
