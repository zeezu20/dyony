package com.example.backup

import androidx.room.withTransaction
import com.example.BuildConfig
import com.example.data.AppDatabase
import kotlinx.coroutines.CancellationException

/**
 * Snapshot/restore orchestration for the seven Room tables.
 *
 * - `snapshot()` reads every row inside one transaction (a consistent view).
 * - `restore()` clears and re-inserts inside one transaction; if any step
 *   fails — including the post-insert count verification — the whole
 *   transaction rolls back and the original data stays untouched.
 * - The local PIN (`pin_code` / `pin_enabled`) is never exported and is
 *   never overwritten by an incoming file: those rows survive a restore.
 */
class BackupManager(
    private val db: AppDatabase,
    private val appVersionName: String = BuildConfig.VERSION_NAME,
    private val appVersionCode: Int = BuildConfig.VERSION_CODE,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    /**
     * Reads the images referenced by a snapshot as file name → Base64.
     * Injected so the manager stays free of `android.*` (JVM tests pass
     * a fake or use the default, which embeds nothing).
     */
    private val attachmentCollector: (BackupData) -> Map<String, String> = { emptyMap() },
    /** Writes restored images back to storage. Must not throw. */
    private val attachmentWriter: (Map<String, ByteArray>) -> Unit = {}
) {

    companion object {
        const val MIN_PASSWORD_LENGTH = 8
    }

    /** The live Room schema version, read from the database itself. */
    val schemaVersion: Int
        get() = db.openHelper.readableDatabase.version

    /** Reads all rows of all 7 Room entities in one consistent transaction. */
    suspend fun snapshot(): BackupData = try {
        val data = db.withTransaction {
            val dao = db.backupDao()
            val snapshot = BackupData(
                parties = dao.getAllParties(),
                debts = dao.getAllDebts(),
                payments = dao.getAllPayments(),
                expenses = dao.getAllExpenses(),
                categories = dao.getAllCategories(),
                settings = dao.getAllSettings(),
                teamMembers = dao.getAllTeamMembers()
            )
            // The PIN never leaves the device.
            snapshot.copy(
                settings = snapshot.settings.filter { it.key !in BackupJsonCodec.EXCLUDED_SETTING_KEYS }
            )
        }
        // Images are read outside the transaction so file IO never holds the
        // DB lock. The collector is best-effort and must not throw.
        data.copy(attachments = attachmentCollector(data))
    } catch (e: CancellationException) {
        throw e
    } catch (e: BackupException) {
        throw e
    } catch (e: Exception) {
        throw BackupException(BackupError.DATABASE_BUSY, e)
    }

    /**
     * Replaces the contents of the seven tables with [data] atomically.
     * Local PIN rows are preserved. Any failure rolls the transaction back.
     */
    suspend fun restore(data: BackupData) {
        // The PIN never comes back from a file either.
        val sanitized = data.copy(
            settings = data.settings.filter { it.key !in BackupJsonCodec.EXCLUDED_SETTING_KEYS }
        )
        try {
            // Images first (best-effort, non-throwing), then the tables in one
            // transaction — so a rollback leaves the database untouched.
            if (sanitized.attachments.isNotEmpty()) {
                val files = sanitized.attachments.mapNotNull { (name, base64) ->
                    Base64Codec.decode(base64)?.takeIf { it.isNotEmpty() }?.let { name to it }
                }.toMap()
                if (files.isNotEmpty()) attachmentWriter(files)
            }
            db.withTransaction {
                val dao = db.backupDao()

                // PIN rows that exist locally must survive the replace.
                val localPins = dao.getAllSettings()
                    .filter { it.key in BackupJsonCodec.EXCLUDED_SETTING_KEYS }

                // Clear children before parents (payments → debts → parties,
                // expenses → categories), then insert parents before children.
                dao.clearPayments()
                dao.clearDebts()
                dao.clearExpenses()
                dao.clearCategories()
                dao.clearTeamMembers()
                dao.clearParties()
                dao.clearSettingsExcept(BackupJsonCodec.EXCLUDED_SETTING_KEYS.toList())

                dao.insertParties(sanitized.parties)
                dao.insertCategories(sanitized.categories)
                dao.insertTeamMembers(sanitized.teamMembers)
                dao.insertDebts(sanitized.debts)
                dao.insertPayments(sanitized.payments)
                dao.insertExpenses(sanitized.expenses)
                dao.insertSettings(sanitized.settings)

                // Verify the actual row counts before committing.
                val expected = sanitized.recordCounts()
                val actual = linkedMapOf(
                    "parties" to dao.countParties(),
                    "debts" to dao.countDebts(),
                    "payments" to dao.countPayments(),
                    "expenses" to dao.countExpenses(),
                    "categories" to dao.countCategories(),
                    "settings" to dao.countSettings() - localPins.size,
                    "teamMembers" to dao.countTeamMembers()
                )
                if (expected != actual) throw BackupException(BackupError.COUNT_MISMATCH)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw BackupException(BackupError.RESTORE_FAILED, e)
        }
    }

    /** Serializes a snapshot to the canonical JSON backup document. */
    fun encodeJson(data: BackupData): String = BackupJsonCodec.encode(
        data = data,
        schemaVersion = schemaVersion,
        appVersion = appVersionName,
        createdAtUtc = BackupJsonCodec.formatUtc(nowProvider())
    )

    /** Parses and fully validates a JSON backup document against this schema. */
    fun decodeJson(json: String): DecodedBackup = BackupJsonCodec.decode(json, schemaVersion)
}
