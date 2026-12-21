package com.example.backup

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.AppSetting
import com.example.data.Category
import com.example.data.Debt
import com.example.data.Expense
import com.example.data.Party
import com.example.data.Payment
import com.example.data.TeamMember

/**
 * Self-contained DAO for the backup subsystem: every read and write needed to
 * snapshot and restore the seven tables, without touching the app's own DAOs.
 * All calls must run inside a single `db.withTransaction { ... }`.
 */
@Dao
interface BackupDao {

    // ---- snapshot reads ----------------------------------------------------------

    @Query("SELECT * FROM parties")
    suspend fun getAllParties(): List<Party>

    @Query("SELECT * FROM debts")
    suspend fun getAllDebts(): List<Debt>

    @Query("SELECT * FROM payments")
    suspend fun getAllPayments(): List<Payment>

    @Query("SELECT * FROM expenses")
    suspend fun getAllExpenses(): List<Expense>

    @Query("SELECT * FROM categories")
    suspend fun getAllCategories(): List<Category>

    @Query("SELECT * FROM settings")
    suspend fun getAllSettings(): List<AppSetting>

    @Query("SELECT * FROM team_members")
    suspend fun getAllTeamMembers(): List<TeamMember>

    // ---- restore: clear ----------------------------------------------------------

    @Query("DELETE FROM parties")
    suspend fun clearParties()

    @Query("DELETE FROM debts")
    suspend fun clearDebts()

    @Query("DELETE FROM payments")
    suspend fun clearPayments()

    @Query("DELETE FROM expenses")
    suspend fun clearExpenses()

    @Query("DELETE FROM categories")
    suspend fun clearCategories()

    @Query("DELETE FROM settings")
    suspend fun clearSettings()

    /** Clears all settings except the given keys (the local PIN survives). */
    @Query("DELETE FROM settings WHERE `key` NOT IN (:keys)")
    suspend fun clearSettingsExcept(keys: List<String>)

    @Query("DELETE FROM team_members")
    suspend fun clearTeamMembers()

    // ---- restore: insert ---------------------------------------------------------

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertParties(parties: List<Party>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertDebts(debts: List<Debt>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPayments(payments: List<Payment>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExpenses(expenses: List<Expense>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCategories(categories: List<Category>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSettings(settings: List<AppSetting>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTeamMembers(members: List<TeamMember>)

    // ---- restore: verification counts (inside the same transaction) ---------------

    @Query("SELECT COUNT(*) FROM parties")
    suspend fun countParties(): Int

    @Query("SELECT COUNT(*) FROM debts")
    suspend fun countDebts(): Int

    @Query("SELECT COUNT(*) FROM payments")
    suspend fun countPayments(): Int

    @Query("SELECT COUNT(*) FROM expenses")
    suspend fun countExpenses(): Int

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun countCategories(): Int

    @Query("SELECT COUNT(*) FROM settings")
    suspend fun countSettings(): Int

    @Query("SELECT COUNT(*) FROM team_members")
    suspend fun countTeamMembers(): Int
}
