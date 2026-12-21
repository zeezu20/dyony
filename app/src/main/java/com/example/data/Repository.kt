package com.example.data

import androidx.room.withTransaction
import com.example.utils.PhoneUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.util.Locale
import java.util.UUID

class DebtRepository(private val db: AppDatabase) {
    val parties: Flow<List<Party>> = db.partyDao().getAllParties()
    val deletedParties: Flow<List<Party>> = db.partyDao().getDeletedParties()
    val debts: Flow<List<Debt>> = db.debtDao().getAllDebts()
    val deletedDebts: Flow<List<Debt>> = db.debtDao().getDeletedDebts()
    val payments: Flow<List<Payment>> = db.paymentDao().getAllPayments()
    val expenses: Flow<List<Expense>> = db.expenseDao().getAllExpenses()
    val categories: Flow<List<Category>> = db.categoryDao().getAllCategories()
    val settings: Flow<List<AppSetting>> = db.settingDao().getAllSettings()
    val teamMembers: Flow<List<TeamMember>> = db.teamMemberDao().getAllMembers()

    fun getDebtsForParty(partyId: Int): Flow<List<Debt>> = db.debtDao().getDebtsForParty(partyId)
    fun getPaymentsForDebt(debtId: Int): Flow<List<Payment>> = db.paymentDao().getPaymentsForDebt(debtId)

    suspend fun getPartyById(id: Int): Party? = db.partyDao().getPartyById(id)
    suspend fun getDebtById(id: Int): Debt? = db.debtDao().getDebtById(id)

    /** All debts of a party including soft-deleted ones (used for permanent deletion cleanup). */
    suspend fun getAllDebtsForParty(partyId: Int): List<Debt> = db.debtDao().getDebtsForPartyList(partyId)

    private fun generateShareCode(): String =
        UUID.randomUUID().toString().replace("-", "").take(8).uppercase()

    suspend fun insertParty(party: Party): Long {
        val prepared = party.copy(
            phone = PhoneUtils.toStoredPhone(party.phone),
            partyType = normalizePartyType(party.partyType),
            shareCode = party.shareCode.ifBlank { generateShareCode() }
        )
        return db.partyDao().insertParty(prepared)
    }

    suspend fun updateParty(party: Party) {
        val prepared = party.copy(
            phone = PhoneUtils.toStoredPhone(party.phone),
            partyType = normalizePartyType(party.partyType),
            shareCode = party.shareCode.ifBlank { generateShareCode() }
        )
        db.partyDao().updateParty(prepared)
    }

    suspend fun softDeleteParty(party: Party): List<Int> = db.withTransaction {
        val now = System.currentTimeMillis()
        val activeDebtIds = db.debtDao().getDebtsForPartyList(party.id)
            .filter { !it.isDeleted }
            .map { it.id }
        db.debtDao().softDeleteDebtsByPartyId(party.id, now)
        db.partyDao().softDeleteParty(party.id, now)
        activeDebtIds
    }

    suspend fun restoreParty(party: Party) = db.withTransaction {
        db.partyDao().restoreParty(party.id)
        db.debtDao().restoreDebtsByPartyId(party.id)
    }

    suspend fun deletePartyWithData(party: Party): List<Int> = db.withTransaction {
        val partyDebts = db.debtDao().getDebtsForPartyList(party.id)
        val debtIds = partyDebts.map { it.id }
        for (debtId in debtIds) {
            db.paymentDao().deletePaymentsByDebtId(debtId)
        }
        db.debtDao().deleteDebtsByPartyId(party.id)
        db.partyDao().deleteParty(party)
        debtIds
    }

    suspend fun insertDebt(debt: Debt): Long = db.debtDao().insertDebt(debt)
    suspend fun updateDebt(debt: Debt) = db.debtDao().updateDebt(debt)

    suspend fun softDeleteDebt(debt: Debt) {
        db.debtDao().softDeleteDebt(debt.id, System.currentTimeMillis())
    }

    suspend fun restoreDebt(debt: Debt) = db.withTransaction {
        val parent = db.partyDao().getPartyById(debt.partyId)
        if (parent != null && parent.isDeleted) {
            db.partyDao().restoreParty(parent.id)
        }
        db.debtDao().restoreDebt(debt.id)
    }

    suspend fun deleteDebtWithPayments(debt: Debt) = db.withTransaction {
        db.paymentDao().deletePaymentsByDebtId(debt.id)
        db.debtDao().deleteDebt(debt)
    }

    suspend fun restoreAllTrash() = db.withTransaction {
        db.partyDao().restoreAllParties()
        db.debtDao().restoreAllDebts()
    }

    suspend fun emptyTrash(): List<Int> = db.withTransaction {
        val deletedDebtList = db.debtDao().getDeletedDebtsList()
        val deletedPartyList = db.partyDao().getDeletedPartiesList()
        val removedDebtIds = mutableSetOf<Int>()

        for (d in deletedDebtList) {
            db.paymentDao().deletePaymentsByDebtId(d.id)
            db.debtDao().deleteDebt(d)
            removedDebtIds.add(d.id)
        }
        for (p in deletedPartyList) {
            val pDebts = db.debtDao().getDebtsForPartyList(p.id)
            for (d in pDebts) {
                db.paymentDao().deletePaymentsByDebtId(d.id)
                removedDebtIds.add(d.id)
            }
            db.debtDao().deleteDebtsByPartyId(p.id)
            db.partyDao().deleteParty(p)
        }
        removedDebtIds.toList()
    }

    suspend fun insertPayment(payment: Payment): Long = db.paymentDao().insertPayment(payment)
    suspend fun deletePayment(payment: Payment) = db.paymentDao().deletePayment(payment)

    suspend fun insertExpense(expense: Expense): Long = db.expenseDao().insertExpense(expense)
    suspend fun deleteExpense(expense: Expense) = db.expenseDao().deleteExpense(expense)

    suspend fun insertCategory(category: Category): Long = db.categoryDao().insertCategory(category)
    suspend fun deleteCategory(category: Category) = db.categoryDao().deleteCategory(category)

    suspend fun insertTeamMember(member: TeamMember): Long = db.teamMemberDao().insertMember(member)
    suspend fun updateTeamMember(member: TeamMember) = db.teamMemberDao().updateMember(member)
    suspend fun deleteTeamMember(member: TeamMember) = db.teamMemberDao().deleteMember(member)
    suspend fun setActiveTeamMember(memberId: Int?) = db.withTransaction {
        if (memberId == null) {
            db.teamMemberDao().clearActiveMember()
        } else {
            db.teamMemberDao().setActiveMember(memberId)
        }
    }

    suspend fun insertSetting(key: String, value: String) {
        db.settingDao().insertSetting(AppSetting(key, value))
    }

    suspend fun getSettingValue(key: String): String? = db.settingDao().getSettingValue(key)
}

internal fun normalizePartyType(raw: String?): String {
    val t = raw?.trim()?.lowercase(Locale.ROOT) ?: ""
    return if (t == "supplier" || t == "vendor" || t == "مورد" || t.contains("مورد")) "supplier" else "customer"
}

