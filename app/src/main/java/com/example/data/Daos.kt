package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface PartyDao {
    @Query("SELECT * FROM parties WHERE isDeleted = 0 ORDER BY name ASC")
    fun getAllParties(): Flow<List<Party>>

    @Query("SELECT * FROM parties WHERE isDeleted = 1 ORDER BY deletedAt DESC")
    fun getDeletedParties(): Flow<List<Party>>

    @Query("SELECT * FROM parties WHERE isDeleted = 1 ORDER BY deletedAt DESC")
    suspend fun getDeletedPartiesList(): List<Party>

    @Query("SELECT * FROM parties WHERE isDeleted = 0 ORDER BY name ASC")
    suspend fun getAllPartiesList(): List<Party>

    @Query("SELECT * FROM parties ORDER BY name ASC")
    suspend fun getAllPartiesIncludingDeletedList(): List<Party>

    @Query("SELECT * FROM parties WHERE id = :id")
    suspend fun getPartyById(id: Int): Party?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertParty(party: Party): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertParties(parties: List<Party>)

    @Update
    suspend fun updateParty(party: Party)

    @Query("UPDATE parties SET isDeleted = 1, deletedAt = :deletedAt WHERE id = :id")
    suspend fun softDeleteParty(id: Int, deletedAt: Long)

    @Query("UPDATE parties SET isDeleted = 0, deletedAt = NULL WHERE id = :id")
    suspend fun restoreParty(id: Int)

    @Query("UPDATE parties SET isDeleted = 0, deletedAt = NULL WHERE isDeleted = 1")
    suspend fun restoreAllParties()

    @Delete
    suspend fun deleteParty(party: Party)

    @Query("DELETE FROM parties WHERE id = :id")
    suspend fun deletePartyById(id: Int)

    @Query("DELETE FROM parties")
    suspend fun deleteAll()
}

@Dao
interface DebtDao {
    @Query("SELECT * FROM debts WHERE isDeleted = 0 ORDER BY date DESC")
    fun getAllDebts(): Flow<List<Debt>>

    @Query("SELECT * FROM debts WHERE isDeleted = 1 ORDER BY deletedAt DESC")
    fun getDeletedDebts(): Flow<List<Debt>>

    @Query("SELECT * FROM debts WHERE isDeleted = 1 ORDER BY deletedAt DESC")
    suspend fun getDeletedDebtsList(): List<Debt>

    @Query("SELECT * FROM debts ORDER BY date DESC")
    suspend fun getAllDebtsIncludingDeletedList(): List<Debt>

    @Query("SELECT * FROM debts WHERE partyId = :partyId AND isDeleted = 0 ORDER BY date DESC")
    fun getDebtsForParty(partyId: Int): Flow<List<Debt>>

    @Query("SELECT * FROM debts WHERE partyId = :partyId")
    suspend fun getDebtsForPartyList(partyId: Int): List<Debt>

    @Query("SELECT * FROM debts WHERE id = :id")
    suspend fun getDebtById(id: Int): Debt?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebt(debt: Debt): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebts(debts: List<Debt>)

    @Update
    suspend fun updateDebt(debt: Debt)

    @Query("UPDATE debts SET isDeleted = 1, deletedAt = :deletedAt WHERE id = :id")
    suspend fun softDeleteDebt(id: Int, deletedAt: Long)

    @Query("UPDATE debts SET isDeleted = 1, deletedAt = :deletedAt WHERE partyId = :partyId AND isDeleted = 0")
    suspend fun softDeleteDebtsByPartyId(partyId: Int, deletedAt: Long)

    @Query("UPDATE debts SET isDeleted = 0, deletedAt = NULL WHERE id = :id")
    suspend fun restoreDebt(id: Int)

    @Query("UPDATE debts SET isDeleted = 0, deletedAt = NULL WHERE partyId = :partyId")
    suspend fun restoreDebtsByPartyId(partyId: Int)

    @Query("UPDATE debts SET isDeleted = 0, deletedAt = NULL WHERE isDeleted = 1")
    suspend fun restoreAllDebts()

    @Delete
    suspend fun deleteDebt(debt: Debt)

    @Query("DELETE FROM debts WHERE id = :id")
    suspend fun deleteDebtById(id: Int)

    @Query("DELETE FROM debts WHERE partyId = :partyId")
    suspend fun deleteDebtsByPartyId(partyId: Int)

    @Query("DELETE FROM debts")
    suspend fun deleteAll()
}

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payments ORDER BY date DESC")
    fun getAllPayments(): Flow<List<Payment>>

    @Query("SELECT * FROM payments ORDER BY date DESC")
    suspend fun getAllPaymentsList(): List<Payment>

    @Query("SELECT * FROM payments WHERE debtId = :debtId ORDER BY date DESC")
    fun getPaymentsForDebt(debtId: Int): Flow<List<Payment>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: Payment): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayments(payments: List<Payment>)

    @Delete
    suspend fun deletePayment(payment: Payment)

    @Query("DELETE FROM payments WHERE id = :id")
    suspend fun deletePaymentById(id: Int)

    @Query("DELETE FROM payments WHERE debtId = :debtId")
    suspend fun deletePaymentsByDebtId(debtId: Int)

    @Query("DELETE FROM payments")
    suspend fun deleteAll()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY date DESC")
    fun getAllExpenses(): Flow<List<Expense>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: Expense): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenses(expenses: List<Expense>)

    @Delete
    suspend fun deleteExpense(expense: Expense)

    @Query("DELETE FROM expenses")
    suspend fun deleteAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY name ASC")
    fun getAllCategories(): Flow<List<Category>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: Category): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(categories: List<Category>)

    @Delete
    suspend fun deleteCategory(category: Category)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface SettingDao {
    @Query("SELECT * FROM settings")
    fun getAllSettings(): Flow<List<AppSetting>>

    @Query("SELECT value FROM settings WHERE `key` = :key")
    suspend fun getSettingValue(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSetting(setting: AppSetting)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSettings(settings: List<AppSetting>)

    @Query("DELETE FROM settings WHERE `key` = :key")
    suspend fun deleteSettingByKey(key: String)

    @Query("DELETE FROM settings")
    suspend fun deleteAll()
}

@Dao
interface TeamMemberDao {
    @Query("SELECT * FROM team_members ORDER BY CASE WHEN role = 'admin' THEN 0 ELSE 1 END, name ASC")
    fun getAllMembers(): Flow<List<TeamMember>>

    @Query("SELECT * FROM team_members ORDER BY name ASC")
    suspend fun getAllMembersList(): List<TeamMember>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMember(member: TeamMember): Long

    @Update
    suspend fun updateMember(member: TeamMember)

    @Delete
    suspend fun deleteMember(member: TeamMember)

    @Query("UPDATE team_members SET isActive = 0")
    suspend fun clearActiveMember()

    @Query("UPDATE team_members SET isActive = CASE WHEN id = :id THEN 1 ELSE 0 END")
    suspend fun setActiveMember(id: Int)

    @Query("DELETE FROM team_members")
    suspend fun deleteAll()
}
