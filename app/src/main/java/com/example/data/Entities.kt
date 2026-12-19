package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "parties")
data class Party(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val phone: String = "",
    val partyType: String = "customer", // "customer" (عميل / لنا) or "supplier" (مورد / علينا)
    val createdAt: Long = System.currentTimeMillis(),
    val preferredCurrency: String = "USD",
    val shareCode: String = "",
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null
)

@Entity(tableName = "debts")
data class Debt(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val partyId: Int,
    val type: String, // "credit" (لنا / إعطاء الدين) or "debit" (علينا / تسديد الدين)
    val amount: Double,
    val currency: String, // "USD" or "IQD"
    val date: Long = System.currentTimeMillis(),
    val dueDate: Long? = null,
    val note: String? = null,
    // Collateral tracking fields
    val collateral: String? = null,
    val collateralType: String? = null, // "device" | "document" | "jewelry" | "key" | "other"
    val collateralReturnedAt: Long? = null,
    // Exchange rate tracking fields
    val originalExchangeRate: Double? = null,
    val reminderDate: Long? = null,
    val attachmentPath: String? = null, // file name inside filesDir/attachments
    // Team & Recycle bin fields
    val recordedBy: String? = null,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null
)

@Entity(tableName = "payments")
data class Payment(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val debtId: Int,
    val amount: Double,
    val date: Long = System.currentTimeMillis(),
    val exchangeRate: Double? = null,
    val recordedBy: String? = null,
    val attachmentPath: String? = null // file name inside filesDir/attachments
)

@Entity(tableName = "expenses")
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val amount: Double,
    val date: Long = System.currentTimeMillis(),
    val categoryId: Int? = null,
    val note: String? = null
)

@Entity(tableName = "categories")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String
)

@Entity(tableName = "settings")
data class AppSetting(
    @PrimaryKey val key: String,
    val value: String
)

@Entity(tableName = "team_members")
data class TeamMember(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val email: String = "",
    val role: String = "member", // "admin" (مدير) or "member" (عضو)
    val isActive: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
