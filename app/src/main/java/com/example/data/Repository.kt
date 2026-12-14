package com.example.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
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

    private fun generateShareCode(): String =
        UUID.randomUUID().toString().replace("-", "").take(8).uppercase()

    suspend fun insertParty(party: Party): Long {
        val withCode = if (party.shareCode.isBlank()) {
            party.copy(shareCode = generateShareCode())
        } else {
            party
        }
        return db.partyDao().insertParty(withCode)
    }

    suspend fun updateParty(party: Party) {
        val withCode = if (party.shareCode.isBlank()) {
            party.copy(shareCode = generateShareCode())
        } else {
            party
        }
        db.partyDao().updateParty(withCode)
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

    // CSV / Excel Export (returns CSV text)
    suspend fun exportBackupCsv(): String = withContext(Dispatchers.IO) {
        val partiesList = parties.first()
        val debtsList = debts.first()
        val paymentsList = payments.first()
        val partyMap = partiesList.associateBy { it.id }
        val paymentsByDebt = paymentsList.groupBy { it.debtId }
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        val sb = StringBuilder()
        // UTF-8 BOM so Excel displays Arabic properly
        sb.append("\uFEFF")
        sb.append("اسم الشخص,رقم الهاتف,نوع الدين,المبلغ,العملة,تاريخ الدين,المدفوع,المتبقي,البيان / الملاحظات,الرهن / الضمان\n")

        for (d in debtsList) {
            val party = partyMap[d.partyId]
            val partyName = escapeCsvCell(party?.name ?: "غير معروف")
            val partyPhone = escapeCsvCell(party?.phone ?: "")
            val typeStr = if (d.type == "credit") "مستحق لنا (قرض)" else "مستحق علينا (دين)"
            val paid = (paymentsByDebt[d.id] ?: emptyList()).sumOf { it.amount }
            val remaining = (d.amount - paid).coerceAtLeast(0.0)
            val dateStr = dateFormat.format(Date(d.date))
            val noteStr = escapeCsvCell(d.note ?: "")
            val collateralStr = escapeCsvCell(d.collateral ?: "")

            sb.append("\"$partyName\",\"$partyPhone\",\"$typeStr\",${d.amount},\"${d.currency}\",\"$dateStr\",$paid,$remaining,\"$noteStr\",\"$collateralStr\"\n")
        }
        sb.toString()
    }

    suspend fun exportBackupCsvFile(context: Context): File? = withContext(Dispatchers.IO) {
        try {
            val csv = exportBackupCsv()
            val fileName = "diwani_backup_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.csv"
            val file = File(context.cacheDir, fileName)
            file.writeText(csv, Charsets.UTF_8)
            file
        } catch (e: Exception) {
            null
        }
    }

    suspend fun exportBackupJsonFile(context: Context): File? = withContext(Dispatchers.IO) {
        try {
            val json = exportBackupJson()
            val fileName = "diwani_backup_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.json"
            val file = File(context.cacheDir, fileName)
            file.writeText(json, Charsets.UTF_8)
            file
        } catch (e: Exception) {
            null
        }
    }

    // Export SQLite .db3 database file (with WAL checkpoint so all committed data is inside the single file)
    suspend fun exportBackupDb3File(context: Context): File? = withContext(Dispatchers.IO) {
        try {
            val writableDb = db.openHelper.writableDatabase
            try {
                writableDb.query("PRAGMA wal_checkpoint(FULL)").use { cursor ->
                    cursor.moveToFirst()
                }
            } catch (_: Exception) {
                // Non-WAL / journal modes may not support wal_checkpoint; continue safely
            }
            val candidates = listOfNotNull(
                writableDb.path?.takeIf { it.isNotBlank() && it != ":memory:" }?.let { File(it) },
                context.getDatabasePath(AppDatabase.DATABASE_NAME)
            )
            val dbFile = candidates.firstOrNull { it.exists() && it.length() > 0 }
            if (dbFile != null) {
                context.cacheDir.mkdirs()
                val tempExport = File(
                    context.cacheDir,
                    "diwani_backup_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.db3"
                )
                dbFile.copyTo(tempExport, overwrite = true)
                tempExport
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    // JSON Backup Export
    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val partiesList = db.partyDao().getAllPartiesIncludingDeletedList()
        val debtsList = db.debtDao().getAllDebtsIncludingDeletedList()
        val paymentsList = db.paymentDao().getAllPaymentsList()
        val expensesList = expenses.first()
        val categoriesList = categories.first()
        val settingsList = settings.first()
        val teamList = db.teamMemberDao().getAllMembersList()

        val backupObj = JSONObject()
        backupObj.put("magic", "diwani-backup-v1")
        backupObj.put("exportedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).format(Date()))
        backupObj.put("appVersion", "2.0.0")
        backupObj.put("schemaVersion", 4)

        val countsObj = JSONObject()
        countsObj.put("parties", partiesList.size)
        countsObj.put("debts", debtsList.size)
        countsObj.put("payments", paymentsList.size)
        countsObj.put("expenses", expensesList.size)
        countsObj.put("categories", categoriesList.size)
        countsObj.put("settings", settingsList.size)
        countsObj.put("teamMembers", teamList.size)
        backupObj.put("counts", countsObj)

        val dataObj = JSONObject()

        val partiesArray = JSONArray()
        for (p in partiesList) {
            partiesArray.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("phone", p.phone)
                put("createdAt", p.createdAt)
                put("preferredCurrency", p.preferredCurrency)
                put("shareCode", p.shareCode)
                put("isDeleted", p.isDeleted)
                put("deletedAt", p.deletedAt ?: JSONObject.NULL)
            })
        }
        dataObj.put("parties", partiesArray)

        val debtsArray = JSONArray()
        for (d in debtsList) {
            debtsArray.put(JSONObject().apply {
                put("id", d.id)
                put("partyId", d.partyId)
                put("type", d.type)
                put("amount", d.amount)
                put("currency", d.currency)
                put("date", d.date)
                put("dueDate", d.dueDate ?: JSONObject.NULL)
                put("note", d.note ?: JSONObject.NULL)
                put("collateral", d.collateral ?: JSONObject.NULL)
                put("collateralType", d.collateralType ?: JSONObject.NULL)
                put("collateralReturnedAt", d.collateralReturnedAt ?: JSONObject.NULL)
                put("originalExchangeRate", d.originalExchangeRate ?: JSONObject.NULL)
                put("reminderDate", d.reminderDate ?: JSONObject.NULL)
                put("recordedBy", d.recordedBy ?: JSONObject.NULL)
                put("isDeleted", d.isDeleted)
                put("deletedAt", d.deletedAt ?: JSONObject.NULL)
            })
        }
        dataObj.put("debts", debtsArray)

        val paymentsArray = JSONArray()
        for (p in paymentsList) {
            paymentsArray.put(JSONObject().apply {
                put("id", p.id)
                put("debtId", p.debtId)
                put("amount", p.amount)
                put("date", p.date)
                put("exchangeRate", p.exchangeRate ?: JSONObject.NULL)
                put("recordedBy", p.recordedBy ?: JSONObject.NULL)
            })
        }
        dataObj.put("payments", paymentsArray)

        val expensesArray = JSONArray()
        for (e in expensesList) {
            expensesArray.put(JSONObject().apply {
                put("id", e.id)
                put("amount", e.amount)
                put("date", e.date)
                put("categoryId", e.categoryId ?: JSONObject.NULL)
                put("note", e.note ?: JSONObject.NULL)
            })
        }
        dataObj.put("expenses", expensesArray)

        val categoriesArray = JSONArray()
        for (c in categoriesList) {
            categoriesArray.put(JSONObject().apply {
                put("id", c.id)
                put("name", c.name)
            })
        }
        dataObj.put("categories", categoriesArray)

        val settingsArray = JSONArray()
        for (s in settingsList) {
            settingsArray.put(JSONObject().apply {
                put("key", s.key)
                put("value", s.value)
            })
        }
        dataObj.put("settings", settingsArray)

        val teamArray = JSONArray()
        for (m in teamList) {
            teamArray.put(JSONObject().apply {
                put("id", m.id)
                put("name", m.name)
                put("email", m.email)
                put("role", m.role)
                put("isActive", m.isActive)
                put("createdAt", m.createdAt)
            })
        }
        dataObj.put("teamMembers", teamArray)

        backupObj.put("data", dataObj)
        backupObj.toString(2)
    }

    // JSON / CSV Backup Parse / Preview (tolerant parser)
    fun parseBackupJsonPreview(jsonStr: String): BackupPreview? {
        return try {
            val jsonClean = jsonStr.trim().removePrefix("\uFEFF")
            if (jsonClean.isEmpty()) return null

            if (jsonClean.startsWith("[")) {
                val array = JSONArray(jsonClean)
                if (array.length() == 0) return null
                val distinctNames = mutableSetOf<String>()
                var debtsCount = 0
                var paymentsCount = 0
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val name = item.optFirstString("name", "party_name", "partyName", "person_name", "person", "client_name")
                    if (!name.isNullOrBlank()) distinctNames.add(name.trim().lowercase())
                    val nestedDebts = item.optFirstArray("debts", "loans", "transactions", "records")
                    if (nestedDebts != null) {
                        debtsCount += nestedDebts.length()
                        for (j in 0 until nestedDebts.length()) {
                            val nd = nestedDebts.optJSONObject(j) ?: continue
                            paymentsCount += nd.optFirstArray("payments", "repayments", "settlements")?.length() ?: 0
                        }
                    } else if (item.optFirstDouble("amount", "total_amount", "val", "sum", default = 0.0) > 0) {
                        debtsCount++
                    }
                }
                return BackupPreview(
                    exportedAt = "ملف JSON (قائمة معاملات)",
                    partiesCount = if (distinctNames.isNotEmpty()) distinctNames.size else array.length(),
                    debtsCount = debtsCount,
                    paymentsCount = paymentsCount,
                    expensesCount = 0,
                    categoriesCount = 0,
                    settingsCount = 0
                )
            }

            if (!jsonClean.startsWith("{")) {
                return parseCsvPreview(jsonClean)
            }

            val obj = JSONObject(jsonClean)
            val dataObj = if (obj.has("data") && obj.optJSONObject("data") != null) obj.getJSONObject("data") else obj

            val partiesArray = dataObj.optFirstArray("parties", "persons", "contacts", "clients", "customers")
            val debtsArray = dataObj.optFirstArray("debts", "loans", "transactions", "records")
            val paymentsArray = dataObj.optFirstArray("payments", "repayments", "settlements")
            val expensesArray = dataObj.optFirstArray("expenses", "costs")
            val categoriesArray = dataObj.optFirstArray("categories")
            val settingsArray = dataObj.optFirstArray("settings")

            val partiesCount = partiesArray?.length() ?: 0
            val debtsCount = debtsArray?.length() ?: 0
            val paymentsCount = paymentsArray?.length() ?: 0
            val expensesCount = expensesArray?.length() ?: 0
            val categoriesCount = categoriesArray?.length() ?: 0
            val settingsCount = settingsArray?.length() ?: 0

            val exportedAt = obj.optString("exportedAt").ifEmpty { "ملف نسخة احتياطية JSON" }

            val total = partiesCount + debtsCount + paymentsCount + expensesCount + categoriesCount + settingsCount
            if (total == 0) {
                return null
            }

            BackupPreview(
                exportedAt = exportedAt,
                partiesCount = partiesCount,
                debtsCount = debtsCount,
                paymentsCount = paymentsCount,
                expensesCount = expensesCount,
                categoriesCount = categoriesCount,
                settingsCount = settingsCount
            )
        } catch (e: Exception) {
            parseCsvPreview(jsonStr)
        }
    }

    // CSV / Excel Parse Preview
    fun parseCsvPreview(csvStr: String): BackupPreview? {
        return try {
            val lines = csvStr.trim().removePrefix("\uFEFF").lines().filter { it.isNotBlank() }
            if (lines.isEmpty()) return null
            val delimiter = detectCsvDelimiter(lines.first())
            val firstRowCols = parseCsvLine(lines.first(), delimiter)
            val hasHeader = firstRowCols.firstOrNull()?.let {
                it.contains("اسم") || it.contains("Name", ignoreCase = true) || it.contains("person", ignoreCase = true)
            } == true
            val dataRows = if (hasHeader) lines.drop(1) else lines
            if (dataRows.isEmpty()) return null

            var validRows = 0
            var paidRows = 0
            val partiesNames = mutableSetOf<String>()
            for (row in dataRows) {
                val cols = parseCsvLine(row, delimiter)
                val name = cols.getOrNull(0)?.trim()
                if (!name.isNullOrEmpty()) {
                    partiesNames.add(name.lowercase())
                    validRows++
                    val paid = cols.getOrNull(6)?.trim()?.toDoubleOrNull() ?: 0.0
                    if (paid > 0) paidRows++
                }
            }
            if (validRows == 0) return null

            BackupPreview(
                exportedAt = "ملف إكسل / CSV",
                partiesCount = partiesNames.size,
                debtsCount = validRows,
                paymentsCount = paidRows,
                expensesCount = 0,
                categoriesCount = 0,
                settingsCount = 0
            )
        } catch (e: Exception) {
            null
        }
    }

    // JSON Backup Import
    suspend fun importBackupJson(jsonStr: String, mode: String, onProgress: (Int, Int) -> Unit): Boolean = withContext(Dispatchers.IO) {
        try {
            val jsonClean = jsonStr.trim().removePrefix("\uFEFF")
            if (jsonClean.isEmpty()) return@withContext false

            if (!jsonClean.startsWith("{") && !jsonClean.startsWith("[")) {
                return@withContext importBackupCsv(jsonClean, mode, onProgress)
            }

            db.withTransaction {
                if (mode == "replace") {
                    db.paymentDao().deleteAll()
                    db.debtDao().deleteAll()
                    db.partyDao().deleteAll()
                    db.expenseDao().deleteAll()
                    db.categoryDao().deleteAll()
                    db.settingDao().deleteAll()
                    db.teamMemberDao().deleteAll()
                }

                val partyIdMap = mutableMapOf<String, Int>()
                val partyNameMap = mutableMapOf<String, Int>()
                val debtIdMap = mutableMapOf<String, Int>()
                val categoryIdMap = mutableMapOf<String, Int>()

                val existing = db.partyDao().getAllPartiesList()
                for (p in existing) {
                    partyNameMap[p.name.trim().lowercase()] = p.id
                }

                if (jsonClean.startsWith("[")) {
                    val array = JSONArray(jsonClean)
                    val totalItems = array.length()
                    if (totalItems == 0) return@withTransaction false

                    for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        val name = (item.optFirstString("name", "party_name", "partyName", "person_name", "person", "client_name")
                            ?: "غير معروف").trim()
                        val phone = item.optFirstString("phone", "mobile", "phone_number") ?: ""
                        val preferredCurrency = item.optFirstString("preferredCurrency", "preferred_currency", "currency", "curr") ?: "USD"
                        val createdAt = item.optFlexibleDateMillis("createdAt", "created_at", "date")

                        var partyId = partyNameMap[name.lowercase()]
                        if (partyId == null) {
                            partyId = db.partyDao().insertParty(
                                Party(
                                    name = name,
                                    phone = phone,
                                    createdAt = createdAt,
                                    preferredCurrency = preferredCurrency
                                )
                            ).toInt()
                            partyNameMap[name.lowercase()] = partyId
                        }

                        val nestedDebts = item.optFirstArray("debts", "loans", "transactions", "records")
                        if (nestedDebts != null) {
                            for (j in 0 until nestedDebts.length()) {
                                val dObj = nestedDebts.optJSONObject(j) ?: continue
                                val dAmount = dObj.optFirstDouble("amount", "total_amount", "val", "sum", default = 0.0)
                                if (dAmount <= 0) continue
                                val dCurrency = dObj.optFirstString("currency", "curr", "unit") ?: preferredCurrency
                                val dType = normalizeDebtType(dObj.optFirstString("type", "debt_type", "kind") ?: "credit")
                                val dNote = dObj.optFirstString("note", "details", "description", "memo")?.ifEmpty { null }
                                val dCollateral = dObj.optFirstString("collateral", "guarantee", "pawn")?.ifEmpty { null }
                                val dCollateralType = dObj.optFirstString("collateralType", "collateral_type", "guarantee_type")?.ifEmpty { null }
                                val dDate = dObj.optFlexibleDateMillis("date", "created_at", "createdAt")
                                val dRate = dObj.optFirstDouble("originalExchangeRate", "original_exchange_rate", "exchange_rate", "rate", default = 1500.0)
                                val insertedDebtId = db.debtDao().insertDebt(
                                    Debt(
                                        partyId = partyId,
                                        type = dType,
                                        amount = dAmount,
                                        currency = dCurrency,
                                        date = dDate,
                                        note = dNote,
                                        collateral = dCollateral,
                                        collateralType = dCollateralType,
                                        originalExchangeRate = dRate
                                    )
                                ).toInt()

                                val nestedPayments = dObj.optFirstArray("payments", "repayments", "settlements")
                                if (nestedPayments != null) {
                                    for (k in 0 until nestedPayments.length()) {
                                        val pObj = nestedPayments.optJSONObject(k) ?: continue
                                        val pAmount = pObj.optFirstDouble("amount", "paid", "val", default = 0.0)
                                        if (pAmount > 0) {
                                            val pDate = pObj.optFlexibleDateMillis("date", "created_at", "paid_at")
                                            val pRate = pObj.optFirstDouble("exchangeRate", "exchange_rate", "rate", default = 1500.0)
                                            db.paymentDao().insertPayment(
                                                Payment(
                                                    debtId = insertedDebtId,
                                                    amount = pAmount,
                                                    date = pDate,
                                                    exchangeRate = pRate
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            val amount = item.optFirstDouble("amount", "total_amount", "val", "sum", default = 0.0)
                            if (amount > 0) {
                                val typeStr = normalizeDebtType(item.optFirstString("type", "debt_type", "kind") ?: "credit")
                                val note = item.optFirstString("note", "details", "description")?.ifEmpty { null }
                                val collateral = item.optFirstString("collateral", "guarantee")?.ifEmpty { null }
                                val date = item.optFlexibleDateMillis("date", "created_at", "createdAt")
                                db.debtDao().insertDebt(
                                    Debt(
                                        partyId = partyId,
                                        type = typeStr,
                                        amount = amount,
                                        currency = preferredCurrency,
                                        date = date,
                                        note = note,
                                        collateral = collateral
                                    )
                                )
                            }
                        }
                        onProgress(i + 1, totalItems)
                    }
                    return@withTransaction true
                }

                val obj = JSONObject(jsonClean)
                val dataObj = if (obj.has("data") && obj.optJSONObject("data") != null) obj.getJSONObject("data") else obj

                val partiesArray = dataObj.optFirstArray("parties", "persons", "contacts", "clients", "customers") ?: JSONArray()
                val debtsArray = dataObj.optFirstArray("debts", "loans", "transactions", "records") ?: JSONArray()
                val paymentsArray = dataObj.optFirstArray("payments", "repayments", "settlements") ?: JSONArray()
                val expensesArray = dataObj.optFirstArray("expenses", "costs") ?: JSONArray()
                val categoriesArray = dataObj.optFirstArray("categories") ?: JSONArray()
                val settingsArray = dataObj.optFirstArray("settings") ?: JSONArray()
                val teamArray = dataObj.optFirstArray("teamMembers", "team_members") ?: JSONArray()

                val totalItems = partiesArray.length() + debtsArray.length() + paymentsArray.length() +
                    expensesArray.length() + categoriesArray.length() + settingsArray.length() + teamArray.length()
                if (totalItems == 0) return@withTransaction false
                var processedItems = 0

                // 1. Import Parties
                for (i in 0 until partiesArray.length()) {
                    val pObj = partiesArray.optJSONObject(i) ?: continue
                    val oldIdKey = pObj.optFirstIdString("id", "_id", "party_id", "person_id", "contact_id", "client_id")
                    val name = (pObj.optFirstString("name", "party_name", "person_name", "full_name", "title") ?: "غير معروف").trim()
                    val phone = pObj.optFirstString("phone", "mobile", "phone_number", "tel") ?: ""
                    val createdAt = pObj.optFlexibleDateMillis("createdAt", "created_at", "date")
                    val preferredCurrency = pObj.optFirstString("preferredCurrency", "preferred_currency", "currency") ?: "USD"
                    val shareCode = pObj.optFirstString("shareCode", "share_code") ?: generateShareCode()
                    val isDeleted = pObj.optBoolean("isDeleted", false)
                    val deletedAt = pObj.optFlexibleNullableDateMillis("deletedAt", "deleted_at")

                    var partyId = partyNameMap[name.lowercase()]
                    if (partyId == null) {
                        partyId = db.partyDao().insertParty(
                            Party(
                                name = name,
                                phone = phone,
                                createdAt = createdAt,
                                preferredCurrency = preferredCurrency,
                                shareCode = shareCode,
                                isDeleted = isDeleted,
                                deletedAt = deletedAt
                            )
                        ).toInt()
                        partyNameMap[name.lowercase()] = partyId
                    }

                    if (oldIdKey != null) {
                        partyIdMap[oldIdKey] = partyId
                    }

                    processedItems++
                    onProgress(processedItems, totalItems)
                }

                // 2. Import Categories
                for (i in 0 until categoriesArray.length()) {
                    val cObj = categoriesArray.optJSONObject(i) ?: continue
                    val oldIdKey = cObj.optFirstIdString("id", "_id", "category_id")
                    val name = cObj.optFirstString("name", "category_name", "title") ?: "عام"
                    val catId = db.categoryDao().insertCategory(Category(name = name)).toInt()
                    if (oldIdKey != null) categoryIdMap[oldIdKey] = catId

                    processedItems++
                    onProgress(processedItems, totalItems)
                }

                // 3. Import Debts
                for (i in 0 until debtsArray.length()) {
                    val dObj = debtsArray.optJSONObject(i) ?: continue
                    val oldIdKey = dObj.optFirstIdString("id", "_id", "debt_id", "loan_id", "transaction_id")
                    val oldPartyIdKey = dObj.optFirstIdString("partyId", "party_id", "person_id", "contact_id", "client_id", "customer_id")
                    val partyNameInDebt = (dObj.optFirstString("partyName", "party_name", "person_name", "person", "client_name", "name") ?: "").trim()

                    var targetPartyId = (if (oldPartyIdKey != null) partyIdMap[oldPartyIdKey] else null)
                        ?: (if (partyNameInDebt.isNotEmpty()) partyNameMap[partyNameInDebt.lowercase()] else null)

                    if (targetPartyId == null && partyNameInDebt.isNotEmpty()) {
                        targetPartyId = db.partyDao().insertParty(Party(name = partyNameInDebt)).toInt()
                        partyNameMap[partyNameInDebt.lowercase()] = targetPartyId
                    }

                    if (targetPartyId == null) {
                        targetPartyId = partyNameMap.values.firstOrNull()
                            ?: db.partyDao().insertParty(Party(name = "عميل مستورد")).toInt().also {
                                partyNameMap["عميل مستورد"] = it
                            }
                    }

                    val typeStr = normalizeDebtType(dObj.optFirstString("type", "debt_type", "kind") ?: "credit")
                    val amount = dObj.optFirstDouble("amount", "total_amount", "val", "sum", default = 0.0)
                    val currency = dObj.optFirstString("currency", "curr", "unit") ?: "USD"
                    val date = dObj.optFlexibleDateMillis("date", "created_at", "date_created")
                    val dueDateVal = dObj.optFlexibleNullableDateMillis("dueDate", "due_date")
                    val note = dObj.optFirstString("note", "details", "description", "memo")?.ifEmpty { null }
                    val collateral = dObj.optFirstString("collateral", "guarantee", "pawn")?.ifEmpty { null }
                    val collateralType = dObj.optFirstString("collateralType", "collateral_type", "guarantee_type")?.ifEmpty { null }
                    val colRet = dObj.optFlexibleNullableDateMillis("collateralReturnedAt", "collateral_returned_at")
                    val origRate = if (dObj.isNull("originalExchangeRate") && dObj.isNull("original_exchange_rate")) {
                        1500.0
                    } else {
                        dObj.optFirstDouble("originalExchangeRate", "original_exchange_rate", default = 1500.0)
                    }
                    val reminder = dObj.optFlexibleNullableDateMillis("reminderDate", "reminder_date")
                    val recordedBy = dObj.optFirstString("recordedBy", "recorded_by")?.ifEmpty { null }
                    val isDeleted = dObj.optBoolean("isDeleted", false)
                    val deletedAt = dObj.optFlexibleNullableDateMillis("deletedAt", "deleted_at")

                    val newDebtId = db.debtDao().insertDebt(
                        Debt(
                            partyId = targetPartyId,
                            type = typeStr,
                            amount = amount,
                            currency = currency,
                            date = date,
                            dueDate = dueDateVal,
                            note = note,
                            collateral = collateral,
                            collateralType = collateralType,
                            collateralReturnedAt = colRet,
                            originalExchangeRate = origRate,
                            reminderDate = reminder,
                            recordedBy = recordedBy,
                            isDeleted = isDeleted,
                            deletedAt = deletedAt
                        )
                    ).toInt()

                    if (oldIdKey != null) {
                        debtIdMap[oldIdKey] = newDebtId
                    }

                    processedItems++
                    onProgress(processedItems, totalItems)
                }

                // 4. Import Payments
                for (i in 0 until paymentsArray.length()) {
                    val pObj = paymentsArray.optJSONObject(i) ?: continue
                    val oldDebtIdKey = pObj.optFirstIdString("debtId", "debt_id", "loan_id", "transaction_id")
                    val targetDebtId = (if (oldDebtIdKey != null) debtIdMap[oldDebtIdKey] else null)
                        ?: oldDebtIdKey?.toIntOrNull()

                    if (targetDebtId != null && targetDebtId > 0) {
                        val amount = pObj.optFirstDouble("amount", "paid_amount", "val", default = 0.0)
                        val date = pObj.optFlexibleDateMillis("date", "created_at", "payment_date")
                        val exRate = if (pObj.isNull("exchangeRate") && pObj.isNull("exchange_rate")) {
                            null
                        } else {
                            pObj.optFirstDouble("exchangeRate", "exchange_rate", default = 0.0).takeIf { it > 0 }
                        }
                        val recordedBy = pObj.optFirstString("recordedBy", "recorded_by")?.ifEmpty { null }

                        if (amount > 0) {
                            db.paymentDao().insertPayment(
                                Payment(
                                    debtId = targetDebtId,
                                    amount = amount,
                                    date = date,
                                    exchangeRate = exRate,
                                    recordedBy = recordedBy
                                )
                            )
                        }
                    }

                    processedItems++
                    onProgress(processedItems, totalItems)
                }

                // 5. Import Expenses
                for (i in 0 until expensesArray.length()) {
                    val eObj = expensesArray.optJSONObject(i) ?: continue
                    val oldCatIdKey = eObj.optFirstIdString("categoryId", "category_id")
                    val targetCatId = if (oldCatIdKey != null) {
                        categoryIdMap[oldCatIdKey] ?: oldCatIdKey.toIntOrNull()
                    } else null
                    val amount = eObj.optFirstDouble("amount", "val", default = 0.0)
                    val date = eObj.optFlexibleDateMillis("date", "created_at")
                    val note = eObj.optFirstString("note", "details", "description")?.ifEmpty { null }

                    if (amount > 0) {
                        db.expenseDao().insertExpense(
                            Expense(
                                amount = amount,
                                date = date,
                                categoryId = targetCatId,
                                note = note
                            )
                        )
                    }

                    processedItems++
                    onProgress(processedItems, totalItems)
                }

                // 6. Import Settings
                for (i in 0 until settingsArray.length()) {
                    val sObj = settingsArray.optJSONObject(i) ?: continue
                    val key = sObj.optString("key")
                    val value = sObj.optString("value")
                    if (key.isNotEmpty()) {
                        db.settingDao().insertSetting(AppSetting(key = key, value = value))
                    }
                    processedItems++
                    onProgress(processedItems, totalItems)
                }

                // 7. Import Team Members
                for (i in 0 until teamArray.length()) {
                    val mObj = teamArray.optJSONObject(i) ?: continue
                    val mName = mObj.optFirstString("name")?.trim() ?: continue
                    if (mName.isNotEmpty()) {
                        db.teamMemberDao().insertMember(
                            TeamMember(
                                name = mName,
                                email = mObj.optFirstString("email") ?: "",
                                role = mObj.optFirstString("role") ?: "member",
                                isActive = mObj.optBoolean("isActive", false),
                                createdAt = mObj.optFlexibleDateMillis("createdAt", "created_at")
                            )
                        )
                    }
                    processedItems++
                    onProgress(processedItems, totalItems)
                }

                true
            }
        } catch (e: Exception) {
            importBackupCsv(jsonStr, mode, onProgress)
        }
    }

    // Import Backup from CSV / Excel text
    suspend fun importBackupCsv(csvStr: String, mode: String, onProgress: (Int, Int) -> Unit): Boolean = withContext(Dispatchers.IO) {
        try {
            val lines = csvStr.trim().removePrefix("\uFEFF").lines().filter { it.isNotBlank() }
            if (lines.isEmpty()) return@withContext false
            val delimiter = detectCsvDelimiter(lines.first())
            val firstCols = parseCsvLine(lines.first(), delimiter)
            val hasHeader = firstCols.firstOrNull()?.let {
                it.contains("اسم") || it.contains("Name", ignoreCase = true) || it.contains("person", ignoreCase = true)
            } == true
            val dataRows = if (hasHeader) lines.drop(1) else lines
            if (dataRows.isEmpty()) return@withContext false
            val totalItems = dataRows.size
            var processed = 0

            db.withTransaction {
                if (mode == "replace") {
                    db.paymentDao().deleteAll()
                    db.debtDao().deleteAll()
                    db.partyDao().deleteAll()
                }

                val partyCache = mutableMapOf<String, Int>()
                val existingParties = db.partyDao().getAllPartiesList()
                for (p in existingParties) {
                    partyCache[p.name.trim().lowercase()] = p.id
                }

                for (row in dataRows) {
                    val cols = parseCsvLine(row, delimiter)
                    if (cols.isNotEmpty()) {
                        val name = cols.getOrNull(0)?.trim() ?: ""
                        if (name.isEmpty() || name == "اسم الشخص") {
                            processed++
                            onProgress(processed, totalItems)
                            continue
                        }
                        val phone = cols.getOrNull(1)?.trim() ?: ""
                        val typeStrRaw = cols.getOrNull(2)?.trim() ?: ""
                        val type = normalizeDebtType(typeStrRaw)
                        val amount = cols.getOrNull(3)?.trim()?.toDoubleOrNull() ?: 0.0
                        val currency = cols.getOrNull(4)?.trim()?.ifEmpty { "USD" } ?: "USD"
                        val dateStr = cols.getOrNull(5)?.trim()
                        val paidAmount = cols.getOrNull(6)?.trim()?.toDoubleOrNull() ?: 0.0
                        val note = cols.getOrNull(8)?.trim()
                        val collateral = cols.getOrNull(9)?.trim()

                        val parsedDate = parseDateStringToMillis(dateStr)

                        var partyId = partyCache[name.lowercase()]
                        if (partyId == null) {
                            partyId = db.partyDao().insertParty(Party(name = name, phone = phone)).toInt()
                            partyCache[name.lowercase()] = partyId
                        }

                        if (amount > 0) {
                            val newDebtId = db.debtDao().insertDebt(
                                Debt(
                                    partyId = partyId,
                                    type = type,
                                    amount = amount,
                                    currency = currency,
                                    date = parsedDate,
                                    note = note.takeIf { !it.isNullOrEmpty() },
                                    collateral = collateral.takeIf { !it.isNullOrEmpty() }
                                )
                            ).toInt()

                            if (paidAmount > 0) {
                                db.paymentDao().insertPayment(
                                    Payment(
                                        debtId = newDebtId,
                                        amount = paidAmount,
                                        date = parsedDate
                                    )
                                )
                            }
                        }
                    }
                    processed++
                    onProgress(processed, totalItems)
                }
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    // SQLite .db3 Preview
    suspend fun parseDb3Preview(context: Context, uri: Uri): BackupPreview? = withContext(Dispatchers.IO) {
        val tempFile = copyUriToTempFile(context, uri) ?: return@withContext null
        var sqLiteDb: SQLiteDatabase? = null
        try {
            sqLiteDb = openTempSqliteDatabase(tempFile) ?: return@withContext null
            val tableNames = readUserTableNames(sqLiteDb)
            val resolved = resolveTableNames(tableNames)

            val partiesCount = resolved.partiesTable?.let { queryRowCount(sqLiteDb, it) } ?: 0
            val debtsCount = resolved.debtsTable?.let { queryRowCount(sqLiteDb, it) } ?: 0
            val paymentsCount = resolved.paymentsTable?.let { queryRowCount(sqLiteDb, it) } ?: 0
            val expensesCount = resolved.expensesTable?.let { queryRowCount(sqLiteDb, it) } ?: 0
            val categoriesCount = resolved.categoriesTable?.let { queryRowCount(sqLiteDb, it) } ?: 0
            val settingsCount = resolved.settingsTable?.let { queryRowCount(sqLiteDb, it) } ?: 0
            val teamCount = resolved.teamTable?.let { queryRowCount(sqLiteDb, it) } ?: 0

            val total = partiesCount + debtsCount + paymentsCount + expensesCount + categoriesCount + settingsCount + teamCount
            if (total == 0) return@withContext null

            BackupPreview(
                exportedAt = "قاعدة بيانات SQLite (.db3)",
                partiesCount = partiesCount,
                debtsCount = debtsCount,
                paymentsCount = paymentsCount,
                expensesCount = expensesCount,
                categoriesCount = categoriesCount,
                settingsCount = settingsCount
            )
        } catch (e: Exception) {
            null
        } finally {
            sqLiteDb?.close()
            tempFile.delete()
        }
    }

    // SQLite .db3 Import
    suspend fun importBackupDb3(context: Context, uri: Uri, mode: String, onProgress: (Int, Int) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val tempFile = copyUriToTempFile(context, uri) ?: return@withContext false
        var sqLiteDb: SQLiteDatabase? = null
        try {
            sqLiteDb = openTempSqliteDatabase(tempFile) ?: return@withContext false
            val tableNames = readUserTableNames(sqLiteDb)
            val resolved = resolveTableNames(tableNames)

            val partiesCount = resolved.partiesTable?.let { queryRowCount(sqLiteDb, it) } ?: 0
            val debtsCount = resolved.debtsTable?.let { queryRowCount(sqLiteDb, it) } ?: 0
            val paymentsCount = resolved.paymentsTable?.let { queryRowCount(sqLiteDb, it) } ?: 0
            val expensesCount = resolved.expensesTable?.let { queryRowCount(sqLiteDb, it) } ?: 0
            val categoriesCount = resolved.categoriesTable?.let { queryRowCount(sqLiteDb, it) } ?: 0
            val settingsCount = resolved.settingsTable?.let { queryRowCount(sqLiteDb, it) } ?: 0
            val teamCount = resolved.teamTable?.let { queryRowCount(sqLiteDb, it) } ?: 0

            val totalItems = partiesCount + debtsCount + paymentsCount + expensesCount + categoriesCount + settingsCount + teamCount
            if (totalItems == 0) return@withContext false
            var processedItems = 0

            db.withTransaction {
                if (mode == "replace") {
                    db.paymentDao().deleteAll()
                    db.debtDao().deleteAll()
                    db.partyDao().deleteAll()
                    db.expenseDao().deleteAll()
                    db.categoryDao().deleteAll()
                    db.settingDao().deleteAll()
                    db.teamMemberDao().deleteAll()
                }

                val partyIdMap = mutableMapOf<String, Int>()
                val partyNameMap = mutableMapOf<String, Int>()
                val debtIdMap = mutableMapOf<String, Int>()
                val categoryIdMap = mutableMapOf<String, Int>()

                val existing = db.partyDao().getAllPartiesIncludingDeletedList()
                for (p in existing) {
                    partyNameMap[p.name.trim().lowercase()] = p.id
                }

                // 1. Import Parties
                if (resolved.partiesTable != null) {
                    sqLiteDb.rawQuery("SELECT * FROM `${resolved.partiesTable}`", null).use { cur ->
                        while (cur.moveToNext()) {
                            val oldIdKey = cur.getIdStringByCandidates("id", "_id", "party_id", "person_id", "contact_id", "client_id", "customer_id")
                            val name = (cur.getStringByCandidates("name", "party_name", "person_name", "full_name", "title", "contact_name", "client_name")
                                ?: "شخص مستورد").trim()
                            val phone = cur.getStringByCandidates("phone", "mobile", "phone_number", "tel", "mobile_number") ?: ""
                            val createdAt = cur.getFlexibleDateMillisByCandidates("createdAt", "created_at", "date", "created_date")
                            val preferredCurrency = cur.getStringByCandidates("preferredCurrency", "preferred_currency", "currency") ?: "USD"
                            val shareCode = cur.getStringByCandidates("shareCode", "share_code") ?: generateShareCode()
                            val isDeletedInt = cur.getDoubleByCandidates("isDeleted", "is_deleted", default = 0.0).toInt()
                            val deletedAt = cur.getFlexibleNullableDateMillisByCandidates("deletedAt", "deleted_at")

                            var partyId = partyNameMap[name.lowercase()]
                            if (partyId == null) {
                                partyId = db.partyDao().insertParty(
                                    Party(
                                        name = name,
                                        phone = phone,
                                        createdAt = createdAt,
                                        preferredCurrency = preferredCurrency,
                                        shareCode = shareCode,
                                        isDeleted = isDeletedInt == 1,
                                        deletedAt = deletedAt
                                    )
                                ).toInt()
                                partyNameMap[name.lowercase()] = partyId
                            }

                            if (oldIdKey != null) {
                                partyIdMap[oldIdKey] = partyId
                            }

                            processedItems++
                            onProgress(processedItems, totalItems)
                        }
                    }
                }

                // 2. Import Categories
                if (resolved.categoriesTable != null) {
                    sqLiteDb.rawQuery("SELECT * FROM `${resolved.categoriesTable}`", null).use { cur ->
                        while (cur.moveToNext()) {
                            val oldIdKey = cur.getIdStringByCandidates("id", "_id", "category_id")
                            val name = cur.getStringByCandidates("name", "category_name", "title") ?: "عام"

                            val newId = db.categoryDao().insertCategory(Category(name = name)).toInt()
                            if (oldIdKey != null) categoryIdMap[oldIdKey] = newId

                            processedItems++
                            onProgress(processedItems, totalItems)
                        }
                    }
                }

                // 3. Import Debts
                if (resolved.debtsTable != null) {
                    sqLiteDb.rawQuery("SELECT * FROM `${resolved.debtsTable}`", null).use { cur ->
                        while (cur.moveToNext()) {
                            val oldIdKey = cur.getIdStringByCandidates("id", "_id", "debt_id", "loan_id", "transaction_id")
                            val oldPartyIdKey = cur.getIdStringByCandidates("partyId", "party_id", "person_id", "contact_id", "customer_id", "client_id")
                            val partyNameInDebt = cur.getStringByCandidates("partyName", "party_name", "person_name", "person", "client_name", "name")?.trim()

                            var targetPartyId = (if (oldPartyIdKey != null) partyIdMap[oldPartyIdKey] else null)
                                ?: (if (!partyNameInDebt.isNullOrEmpty()) partyNameMap[partyNameInDebt.lowercase()] else null)

                            if (targetPartyId == null && !partyNameInDebt.isNullOrEmpty()) {
                                targetPartyId = db.partyDao().insertParty(Party(name = partyNameInDebt, shareCode = generateShareCode())).toInt()
                                partyNameMap[partyNameInDebt.lowercase()] = targetPartyId
                            }

                            if (targetPartyId == null) {
                                targetPartyId = partyNameMap.values.firstOrNull()
                                    ?: db.partyDao().insertParty(Party(name = "عميل مستورد", shareCode = generateShareCode())).toInt().also {
                                        partyNameMap["عميل مستورد"] = it
                                    }
                            }

                            val rawType = cur.getStringByCandidates("type", "debt_type", "type_name", "kind") ?: "credit"
                            val typeStr = normalizeDebtType(rawType)
                            val amount = cur.getDoubleByCandidates("amount", "total_amount", "val", "sum", "price")
                            val currency = cur.getStringByCandidates("currency", "curr", "unit") ?: "USD"
                            val date = cur.getFlexibleDateMillisByCandidates("date", "created_at", "date_created", "time")
                            val dueDate = cur.getFlexibleNullableDateMillisByCandidates("dueDate", "due_date")
                            val note = cur.getStringByCandidates("note", "details", "description", "memo")
                            val collateral = cur.getStringByCandidates("collateral", "guarantee", "pawn")
                            val collateralType = cur.getStringByCandidates("collateralType", "collateral_type", "guarantee_type", "pawn_type")
                            val collateralReturnedAt = cur.getFlexibleNullableDateMillisByCandidates("collateralReturnedAt", "collateral_returned_at")
                            val origExRateVal = cur.getDoubleByCandidates("originalExchangeRate", "original_exchange_rate", "exchange_rate")
                            val originalExchangeRate = if (origExRateVal > 0) origExRateVal else 1500.0
                            val reminderDate = cur.getFlexibleNullableDateMillisByCandidates("reminderDate", "reminder_date")
                            val recordedBy = cur.getStringByCandidates("recordedBy", "recorded_by")
                            val isDeletedInt = cur.getDoubleByCandidates("isDeleted", "is_deleted", default = 0.0).toInt()
                            val deletedAt = cur.getFlexibleNullableDateMillisByCandidates("deletedAt", "deleted_at")

                            val newDebtId = db.debtDao().insertDebt(
                                Debt(
                                    partyId = targetPartyId,
                                    type = typeStr,
                                    amount = amount,
                                    currency = currency,
                                    date = date,
                                    dueDate = dueDate,
                                    note = note,
                                    collateral = collateral,
                                    collateralType = collateralType,
                                    collateralReturnedAt = collateralReturnedAt,
                                    originalExchangeRate = originalExchangeRate,
                                    reminderDate = reminderDate,
                                    recordedBy = recordedBy,
                                    isDeleted = isDeletedInt == 1,
                                    deletedAt = deletedAt
                                )
                            ).toInt()

                            if (oldIdKey != null) {
                                debtIdMap[oldIdKey] = newDebtId
                            }

                            processedItems++
                            onProgress(processedItems, totalItems)
                        }
                    }
                }

                // 4. Import Payments
                if (resolved.paymentsTable != null) {
                    sqLiteDb.rawQuery("SELECT * FROM `${resolved.paymentsTable}`", null).use { cur ->
                        while (cur.moveToNext()) {
                            val oldDebtIdKey = cur.getIdStringByCandidates("debtId", "debt_id", "loan_id", "transaction_id")
                            val mappedDebtId = (if (oldDebtIdKey != null) debtIdMap[oldDebtIdKey] else null)
                                ?: oldDebtIdKey?.toIntOrNull()

                            if (mappedDebtId != null && mappedDebtId > 0) {
                                val amount = cur.getDoubleByCandidates("amount", "paid_amount", "val")
                                val date = cur.getFlexibleDateMillisByCandidates("date", "created_at", "payment_date")
                                val exRateVal = cur.getDoubleByCandidates("exchangeRate", "exchange_rate")
                                val exchangeRate = if (exRateVal > 0) exRateVal else null
                                val recordedBy = cur.getStringByCandidates("recordedBy", "recorded_by")

                                if (amount > 0) {
                                    db.paymentDao().insertPayment(
                                        Payment(
                                            debtId = mappedDebtId,
                                            amount = amount,
                                            date = date,
                                            exchangeRate = exchangeRate,
                                            recordedBy = recordedBy
                                        )
                                    )
                                }
                            }

                            processedItems++
                            onProgress(processedItems, totalItems)
                        }
                    }
                }

                // 5. Import Expenses
                if (resolved.expensesTable != null) {
                    sqLiteDb.rawQuery("SELECT * FROM `${resolved.expensesTable}`", null).use { cur ->
                        while (cur.moveToNext()) {
                            val oldCatIdKey = cur.getIdStringByCandidates("categoryId", "category_id")
                            val mappedCatId = if (oldCatIdKey != null) {
                                categoryIdMap[oldCatIdKey] ?: oldCatIdKey.toIntOrNull()
                            } else null

                            val amount = cur.getDoubleByCandidates("amount", "val", "price")
                            val date = cur.getFlexibleDateMillisByCandidates("date", "created_at")
                            val note = cur.getStringByCandidates("note", "details", "description")

                            if (amount > 0) {
                                db.expenseDao().insertExpense(
                                    Expense(
                                        amount = amount,
                                        date = date,
                                        categoryId = mappedCatId,
                                        note = note
                                    )
                                )
                            }

                            processedItems++
                            onProgress(processedItems, totalItems)
                        }
                    }
                }

                // 6. Import Settings
                if (resolved.settingsTable != null) {
                    sqLiteDb.rawQuery("SELECT * FROM `${resolved.settingsTable}`", null).use { cur ->
                        while (cur.moveToNext()) {
                            val key = cur.getStringByCandidates("key", "setting_key", "name")
                            val value = cur.getStringByCandidates("value", "setting_value", "val")
                            if (!key.isNullOrEmpty() && value != null) {
                                db.settingDao().insertSetting(AppSetting(key, value))
                            }
                            processedItems++
                            onProgress(processedItems, totalItems)
                        }
                    }
                }

                // 7. Import Team Members
                if (resolved.teamTable != null) {
                    sqLiteDb.rawQuery("SELECT * FROM `${resolved.teamTable}`", null).use { cur ->
                        while (cur.moveToNext()) {
                            val mName = cur.getStringByCandidates("name")?.trim()
                            if (!mName.isNullOrEmpty()) {
                                val email = cur.getStringByCandidates("email") ?: ""
                                val role = cur.getStringByCandidates("role") ?: "member"
                                val isActiveInt = cur.getDoubleByCandidates("isActive", "is_active", default = 0.0).toInt()
                                val createdAt = cur.getFlexibleDateMillisByCandidates("createdAt", "created_at")
                                db.teamMemberDao().insertMember(
                                    TeamMember(
                                        name = mName,
                                        email = email,
                                        role = role,
                                        isActive = isActiveInt == 1,
                                        createdAt = createdAt
                                    )
                                )
                            }
                            processedItems++
                            onProgress(processedItems, totalItems)
                        }
                    }
                }
            }
            true
        } catch (e: Exception) {
            false
        } finally {
            sqLiteDb?.close()
            tempFile.delete()
        }
    }

    private data class ResolvedTables(
        val partiesTable: String?,
        val debtsTable: String?,
        val paymentsTable: String?,
        val expensesTable: String?,
        val categoriesTable: String?,
        val settingsTable: String?,
        val teamTable: String?
    )

    private fun openTempSqliteDatabase(tempFile: File): SQLiteDatabase? {
        return try {
            SQLiteDatabase.openDatabase(
                tempFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            )
        } catch (e: Exception) {
            try {
                SQLiteDatabase.openDatabase(
                    tempFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
                )
            } catch (e2: Exception) {
                null
            }
        }
    }

    private fun readUserTableNames(sqLiteDb: SQLiteDatabase): List<String> {
        val tableNames = mutableListOf<String>()
        sqLiteDb.rawQuery(
            "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'android_%' AND name NOT LIKE 'room_%'",
            null
        ).use { c ->
            while (c.moveToNext()) {
                tableNames.add(c.getString(0))
            }
        }
        return tableNames
    }

    private fun resolveTableNames(tableNames: List<String>): ResolvedTables {
        val partiesTable = tableNames.firstOrNull { t ->
            val l = t.lowercase().replace("_", "")
            l in listOf("parties", "party", "persons", "person", "contacts", "contact", "clients", "customer", "customers") ||
                l.contains("party") || l.contains("person") || l.contains("contact") || l.contains("client") || l.contains("customer")
        }
        val debtsTable = tableNames.firstOrNull { t ->
            val l = t.lowercase().replace("_", "")
            l in listOf("debts", "debt", "loans", "loan", "transactions", "records", "items") ||
                l.contains("debt") || l.contains("loan") || l.contains("transaction") || l.contains("record")
        }
        val paymentsTable = tableNames.firstOrNull { t ->
            val l = t.lowercase().replace("_", "")
            l in listOf("payments", "payment", "repayments", "settlements", "pays") ||
                l.contains("pay") || l.contains("repay") || l.contains("settle")
        }
        val expensesTable = tableNames.firstOrNull { t ->
            val l = t.lowercase().replace("_", "")
            l in listOf("expenses", "expense", "costs") || l.contains("expense") || l.contains("cost")
        }
        val categoriesTable = tableNames.firstOrNull { t ->
            val l = t.lowercase().replace("_", "")
            l in listOf("categories", "category") || l.contains("category")
        }
        val settingsTable = tableNames.firstOrNull { t ->
            val l = t.lowercase().replace("_", "")
            l in listOf("settings", "setting", "appsettings", "config") || l.contains("setting") || l.contains("config")
        }
        val teamTable = tableNames.firstOrNull { t ->
            val l = t.lowercase().replace("_", "")
            l in listOf("teammembers", "team", "staff") || l.contains("teammember")
        }
        return ResolvedTables(partiesTable, debtsTable, paymentsTable, expensesTable, categoriesTable, settingsTable, teamTable)
    }

    private fun queryRowCount(sqLiteDb: SQLiteDatabase, table: String): Int {
        return sqLiteDb.compileStatement("SELECT COUNT(*) FROM `$table`").simpleQueryForLong().toInt()
    }
}

private fun escapeCsvCell(value: String): String {
    return value.replace("\r", " ").replace("\n", " ").replace("\"", "\"\"")
}

private fun detectCsvDelimiter(headerLine: String): Char {
    val commas = headerLine.count { it == ',' }
    val semicolons = headerLine.count { it == ';' }
    return if (semicolons > commas) ';' else ','
}

private fun normalizeDebtType(raw: String): String {
    val t = raw.trim().lowercase(Locale.ROOT)
    return when {
        t == "2" || t == "debit" || t == "out" || t.contains("علينا") || t.contains("عليه") || t.contains("اقترض") -> "debit"
        t == "1" || t == "credit" || t == "in" || t.contains("لنا") || t.contains("له") || t.contains("قرض") -> "credit"
        else -> "credit"
    }
}

private fun copyUriToTempFile(context: Context, uri: Uri): File? {
    return try {
        val tempFile = File(context.cacheDir, "temp_import_${System.currentTimeMillis()}.db3")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output)
            }
        }
        if (tempFile.exists() && tempFile.length() > 0) tempFile else null
    } catch (e: Exception) {
        try {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
            val tempFile = File(context.cacheDir, "temp_import_${System.currentTimeMillis()}.db3")
            java.io.FileInputStream(pfd.fileDescriptor).use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            }
            pfd.close()
            if (tempFile.exists() && tempFile.length() > 0) tempFile else null
        } catch (e2: Exception) {
            null
        }
    }
}

private fun parseCsvLine(line: String, delimiter: Char = ','): List<String> {
    val tokens = mutableListOf<String>()
    var sb = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
        val ch = line[i]
        if (ch == '"') {
            if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                sb.append('"')
                i++
            } else {
                inQuotes = !inQuotes
            }
        } else if (ch == delimiter && !inQuotes) {
            tokens.add(sb.toString())
            sb = StringBuilder()
        } else {
            sb.append(ch)
        }
        i++
    }
    tokens.add(sb.toString())
    return tokens
}

private fun parseDateStringToMillis(dateStr: String?): Long {
    if (dateStr.isNullOrBlank()) return System.currentTimeMillis()
    val trimmed = dateStr.trim()
    val numeric = trimmed.toLongOrNull()
    if (numeric != null) {
        return if (numeric in 1L..9_999_999_999L) numeric * 1000L else numeric
    }
    val formats = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd",
        "yyyy/MM/dd",
        "dd/MM/yyyy",
        "dd-MM-yyyy"
    )
    for (pattern in formats) {
        try {
            val parsed = SimpleDateFormat(pattern, Locale.US).parse(trimmed)
            if (parsed != null) return parsed.time
        } catch (_: Exception) {}
    }
    return System.currentTimeMillis()
}

private fun JSONObject.optFirstArray(vararg keys: String): JSONArray? {
    for (key in keys) {
        val arr = optJSONArray(key)
        if (arr != null) return arr
    }
    return null
}

private fun JSONObject.optFirstString(vararg keys: String): String? {
    for (key in keys) {
        if (has(key) && !isNull(key)) {
            val v = optString(key, "")
            if (v.isNotEmpty() && v != "null") return v
        }
    }
    return null
}

private fun JSONObject.optFirstIdString(vararg keys: String): String? {
    for (key in keys) {
        if (has(key) && !isNull(key)) {
            val raw = opt(key)?.toString()?.trim()
            if (!raw.isNullOrEmpty() && raw != "0" && raw != "null") return raw
        }
    }
    return null
}

private fun JSONObject.optFirstDouble(vararg keys: String, default: Double = 0.0): Double {
    for (key in keys) {
        if (has(key) && !isNull(key)) {
            val v = optDouble(key, Double.NaN)
            if (!v.isNaN()) return v
            val strVal = optString(key, "").toDoubleOrNull()
            if (strVal != null) return strVal
        }
    }
    return default
}

private fun JSONObject.optFlexibleDateMillis(vararg keys: String): Long {
    for (key in keys) {
        if (has(key) && !isNull(key)) {
            val raw = opt(key)
            when (raw) {
                is Number -> {
                    val v = raw.toLong()
                    if (v > 0) return if (v < 10_000_000_000L) v * 1000L else v
                }
                is String -> {
                    if (raw.isNotBlank()) return parseDateStringToMillis(raw)
                }
            }
        }
    }
    return System.currentTimeMillis()
}

private fun JSONObject.optFlexibleNullableDateMillis(vararg keys: String): Long? {
    for (key in keys) {
        if (has(key) && !isNull(key)) {
            val raw = opt(key)
            when (raw) {
                is Number -> {
                    val v = raw.toLong()
                    if (v > 0) return if (v < 10_000_000_000L) v * 1000L else v
                }
                is String -> {
                    if (raw.isNotBlank() && raw != "null") return parseDateStringToMillis(raw)
                }
            }
        }
    }
    return null
}

private fun Cursor.findColumnIndex(vararg candidates: String): Int {
    val cols = columnNames
    for (cand in candidates) {
        val candClean = cand.replace("_", "").lowercase()
        for (i in cols.indices) {
            val c = cols[i]
            if (c.equals(cand, ignoreCase = true) || c.replace("_", "").lowercase() == candClean) {
                return i
            }
        }
    }
    return -1
}

private fun Cursor.getStringByCandidates(vararg candidates: String): String? {
    val idx = findColumnIndex(*candidates)
    if (idx >= 0 && !isNull(idx)) {
        val valStr = getString(idx)
        if (!valStr.isNullOrEmpty()) return valStr
    }
    return null
}

private fun Cursor.getIdStringByCandidates(vararg candidates: String): String? {
    val idx = findColumnIndex(*candidates)
    if (idx >= 0 && !isNull(idx)) {
        val valStr = when (getType(idx)) {
            Cursor.FIELD_TYPE_INTEGER -> getLong(idx).toString()
            Cursor.FIELD_TYPE_STRING -> getString(idx)
            else -> getString(idx)
        }?.trim()
        if (!valStr.isNullOrEmpty() && valStr != "0") return valStr
    }
    return null
}

private fun Cursor.getFlexibleDateMillisByCandidates(vararg candidates: String, default: Long = System.currentTimeMillis()): Long {
    val idx = findColumnIndex(*candidates)
    if (idx >= 0 && !isNull(idx)) {
        return when (getType(idx)) {
            Cursor.FIELD_TYPE_INTEGER -> {
                val v = getLong(idx)
                if (v <= 0) default else if (v < 10_000_000_000L) v * 1000L else v
            }
            Cursor.FIELD_TYPE_FLOAT -> {
                val v = getDouble(idx).toLong()
                if (v <= 0) default else if (v < 10_000_000_000L) v * 1000L else v
            }
            Cursor.FIELD_TYPE_STRING -> parseDateStringToMillis(getString(idx))
            else -> default
        }
    }
    return default
}

private fun Cursor.getFlexibleNullableDateMillisByCandidates(vararg candidates: String): Long? {
    val idx = findColumnIndex(*candidates)
    if (idx >= 0 && !isNull(idx)) {
        return when (getType(idx)) {
            Cursor.FIELD_TYPE_INTEGER -> {
                val v = getLong(idx)
                if (v <= 0) null else if (v < 10_000_000_000L) v * 1000L else v
            }
            Cursor.FIELD_TYPE_FLOAT -> {
                val v = getDouble(idx).toLong()
                if (v <= 0) null else if (v < 10_000_000_000L) v * 1000L else v
            }
            Cursor.FIELD_TYPE_STRING -> {
                val s = getString(idx)
                if (s.isNullOrBlank() || s == "null") null else parseDateStringToMillis(s)
            }
            else -> null
        }
    }
    return null
}

private fun Cursor.getDoubleByCandidates(vararg candidates: String, default: Double = 0.0): Double {
    val idx = findColumnIndex(*candidates)
    if (idx >= 0 && !isNull(idx)) {
        return try {
            getDouble(idx)
        } catch (e: Exception) {
            getString(idx)?.toDoubleOrNull() ?: default
        }
    }
    return default
}

data class BackupPreview(
    val exportedAt: String,
    val partiesCount: Int,
    val debtsCount: Int,
    val paymentsCount: Int,
    val expensesCount: Int,
    val categoriesCount: Int,
    val settingsCount: Int
)
