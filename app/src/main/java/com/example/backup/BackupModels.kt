package com.example.backup

import com.example.data.AppSetting
import com.example.data.Category
import com.example.data.Debt
import com.example.data.Expense
import com.example.data.Party
import com.example.data.Payment
import com.example.data.TeamMember

/**
 * User-facing failure categories for the backup/restore subsystem. The UI maps
 * these to localized messages; internals never surface raw exception text.
 */
enum class BackupError {
    // Files
    UNSUPPORTED_FILE,
    UNSUPPORTED_AZM_VERSION,
    UNSUPPORTED_KDF,
    UNSUPPORTED_AEAD,
    UNSAFE_KDF_PARAMS,
    INVALID_HEADER,
    FILE_TOO_LARGE,
    WRONG_PASSWORD_OR_CORRUPTED,
    WRONG_MAGIC_JSON,
    UNSUPPORTED_SCHEMA,
    SCHEMA_NEWER,
    SCHEMA_OLDER,
    WRONG_DATABASE_NAME,
    UNKNOWN_TABLE,
    MISSING_TABLE,
    COUNT_MISMATCH,
    PRIMARY_KEY_CONFLICT,
    INVALID_ID,
    INVALID_JSON,
    IO_ERROR,
    SAF_PERMISSION,

    // Database
    DATABASE_BUSY,
    RESTORE_FAILED,

    // Attachments
    ATTACHMENT_MISSING,
    INVALID_ATTACHMENT,
}

/** Thrown by the backup subsystem; carries a [BackupError], never a raw message. */
class BackupException(val error: BackupError, cause: Throwable? = null) :
    Exception(error.name, cause)

/** Non-fatal findings reported alongside a successful restore. */
enum class BackupWarning {
    ORPHAN_RELATIONS,
    ATTACHMENT_MISSING,
}

/** All rows captured from (or destined for) the seven Room tables. */
data class BackupData(
    val parties: List<Party> = emptyList(),
    val debts: List<Debt> = emptyList(),
    val payments: List<Payment> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val categories: List<Category> = emptyList(),
    val settings: List<AppSetting> = emptyList(),
    val teamMembers: List<TeamMember> = emptyList(),
    /**
     * Compressed receipt images embedded in the backup:
     * file name → Base64 (JPEG bytes). Optional — files created before this
     * feature simply have an empty map. Not part of [recordCounts]: it is an
     * optional side-channel, not one of the seven tables.
     */
    val attachments: Map<String, String> = emptyMap()
) {
    fun recordCounts(): Map<String, Int> = linkedMapOf(
        "parties" to parties.size,
        "debts" to debts.size,
        "payments" to payments.size,
        "expenses" to expenses.size,
        "categories" to categories.size,
        "settings" to settings.size,
        "teamMembers" to teamMembers.size
    )
}

/** Result of decoding a JSON backup: the data plus header metadata. */
data class DecodedBackup(
    val data: BackupData,
    val warnings: Set<BackupWarning> = emptySet(),
    val createdAtUtc: String = "",
    val appVersion: String = ""
)
