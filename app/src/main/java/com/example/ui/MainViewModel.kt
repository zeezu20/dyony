package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import com.example.utils.BackupStorage
import com.example.utils.InvoiceData
import com.example.utils.InvoiceOcrEngine
import com.example.utils.InvoiceScannerHelper
import com.example.utils.NotificationHelper
import com.example.utils.PdfExportHelper
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Calendar
import java.util.Locale

enum class Screen {
    DASHBOARD,
    EXPENSES,
    REMINDERS,
    PARTY_DETAILS,
    CUSTOMER_PREVIEW,
    TRASH,
    TEAM,
    ZAKAT,
    BACKUP_RESTORE,
    SETTINGS
}

/**
 * Controller layer (MVC).
 *
 * Model: Room entities, DAOs and [DebtRepository].
 * View: the Compose screens under `ui/screens`.
 * Controller: this class — it owns screen state, validates input, talks to the
 * repository and exposes immutable [StateFlow]s that the View observes.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getDatabase(application)
    val repository = DebtRepository(db)

    private val _currentScreen = MutableStateFlow(Screen.DASHBOARD)
    val currentScreen: StateFlow<Screen> = _currentScreen.asStateFlow()

    private val _selectedPartyId = MutableStateFlow<Int?>(null)
    val selectedPartyId: StateFlow<Int?> = _selectedPartyId.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _settingsMap = MutableStateFlow<Map<String, String>>(emptyMap())
    val settingsMap: StateFlow<Map<String, String>> = _settingsMap.asStateFlow()

    private val _importProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val importProgress: StateFlow<Pair<Int, Int>?> = _importProgress.asStateFlow()

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()
    private var hasCheckedInitialLock = false

    val activeTeamMember: StateFlow<TeamMember?> = repository.teamMembers
        .map { list -> list.firstOrNull { it.isActive } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch {
            repository.settings.collect { settingsList ->
                val map = settingsList.associate { it.key to it.value }
                _settingsMap.value = map

                if (!hasCheckedInitialLock) {
                    hasCheckedInitialLock = true
                    if (map["pin_enabled"] == "true") {
                        _isLocked.value = true
                    }
                }
            }
        }

        // Seed default expense categories if empty
        viewModelScope.launch {
            repository.categories.first().let { list ->
                if (list.isEmpty()) {
                    repository.insertCategory(Category(name = "أخرى"))
                    repository.insertCategory(Category(name = "سفر"))
                    repository.insertCategory(Category(name = "منزل"))
                    repository.insertCategory(Category(name = "تجارة"))
                }
            }
        }
    }

    fun currentRecorderName(): String = activeTeamMember.value?.name?.takeIf { it.isNotBlank() } ?: "المالك"

    // Navigation helpers
    fun navigateTo(screen: Screen, partyId: Int? = null) {
        _currentScreen.value = screen
        if (partyId != null) {
            _selectedPartyId.value = partyId
        }
    }

    fun goBack() {
        when (_currentScreen.value) {
            Screen.CUSTOMER_PREVIEW -> {
                _currentScreen.value = if (_selectedPartyId.value != null) Screen.PARTY_DETAILS else Screen.DASHBOARD
            }
            Screen.PARTY_DETAILS -> {
                _currentScreen.value = Screen.DASHBOARD
                _selectedPartyId.value = null
            }
            else -> {
                _currentScreen.value = Screen.DASHBOARD
            }
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun unlockApp() {
        _isLocked.value = false
    }

    fun lockApp() {
        _isLocked.value = true
    }

    // Party CRUD
    fun addParty(name: String, phone: String, preferredCurrency: String, partyType: String = "customer") {
        viewModelScope.launch {
            repository.insertParty(
                Party(
                    name = name.trim(),
                    phone = phone.trim(),
                    preferredCurrency = preferredCurrency,
                    partyType = partyType
                )
            )
        }
    }

    fun updateParty(party: Party) {
        viewModelScope.launch {
            repository.updateParty(party.copy(name = party.name.trim(), phone = party.phone.trim()))
        }
    }

    fun importContacts(contacts: List<com.example.utils.DeviceContact>, onDone: (Int) -> Unit) {
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) {
                val existing = repository.parties.first().map { it.phone }
                val parsed = com.example.utils.ContactImporter.normalizeContacts(
                    contacts.map { it.name to it.phone }
                )
                val fresh = com.example.utils.ContactImporter.filterNewContacts(parsed, existing.toSet())
                for (c in fresh) {
                    repository.insertParty(
                        Party(name = c.name, phone = c.phone, partyType = "customer")
                    )
                }
                fresh.size
            }
            onDone(added)
        }
    }

    fun addPartyWithInitialDebt(
        name: String,
        phone: String,
        preferredCurrency: String,
        initialDebtAmount: Double,
        type: String,
        note: String?,
        collateral: String?,
        collateralType: String?,
        originalExchangeRate: Double?,
        customDate: Long? = null,
        partyType: String = "customer",
        attachmentPath: String? = null
    ) {
        viewModelScope.launch {
            val partyId = repository.insertParty(
                Party(
                    name = name.trim(),
                    phone = phone.trim(),
                    preferredCurrency = preferredCurrency,
                    partyType = partyType
                )
            ).toInt()

            if (initialDebtAmount > 0) {
                repository.insertDebt(
                    Debt(
                        partyId = partyId,
                        type = type,
                        amount = initialDebtAmount,
                        currency = preferredCurrency,
                        date = customDate ?: System.currentTimeMillis(),
                        note = note,
                        collateral = collateral,
                        collateralType = collateralType,
                        originalExchangeRate = originalExchangeRate ?: defaultExchangeRate(),
                        recordedBy = currentRecorderName(),
                        attachmentPath = attachmentPath
                    )
                )
            }
        }
    }

    // Soft-delete party -> moves party & its debts to Recycle Bin
    fun softDeleteParty(party: Party) {
        viewModelScope.launch {
            val debtIds = repository.softDeleteParty(party)
            for (debtId in debtIds) {
                NotificationHelper.cancelDebtReminder(getApplication(), debtId)
            }
        }
    }

    fun deleteParty(party: Party) {
        viewModelScope.launch(Dispatchers.IO) {
            // Permanent deletion runs from the recycle bin, so include soft-deleted debts too.
            val partyDebts = runCatching { repository.getAllDebtsForParty(party.id) }.getOrDefault(emptyList())
            for (d in partyDebts) {
                runCatching { deleteDebtAttachmentFiles(d) }
            }

            val deletedDebtIds = runCatching { repository.deletePartyWithData(party) }
                .getOrElse {
                    // Fallback: ensure the person row is removed even if attachment/cleanup path fails.
                    runCatching {
                        val ids = repository.getAllDebtsForParty(party.id).map { it.id }
                        repository.deletePartyWithData(party)
                        ids
                    }.getOrDefault(emptyList())
                }

            for (debtId in deletedDebtIds) {
                runCatching { NotificationHelper.cancelDebtReminder(getApplication(), debtId) }
            }
        }
    }

    // Debt CRUD
    fun addDebt(
        partyId: Int,
        type: String,
        amount: Double,
        currency: String,
        note: String?,
        collateral: String?,
        collateralType: String?,
        originalExchangeRate: Double?,
        reminderDate: Long? = null,
        customDate: Long? = null,
        partyName: String,
        attachmentPath: String? = null
    ) {
        if (amount <= 0) return
        viewModelScope.launch {
            val adjustedReminder = reminderDate?.let { adjustReminderForFriday(it) }
            val debtId = repository.insertDebt(
                Debt(
                    partyId = partyId,
                    type = type,
                    amount = amount,
                    currency = currency,
                    date = customDate ?: System.currentTimeMillis(),
                    note = note,
                    collateral = collateral,
                    collateralType = collateralType,
                    originalExchangeRate = originalExchangeRate ?: defaultExchangeRate(),
                    reminderDate = adjustedReminder,
                    recordedBy = currentRecorderName(),
                    attachmentPath = attachmentPath
                )
            ).toInt()

            if (adjustedReminder != null && adjustedReminder > System.currentTimeMillis()) {
                NotificationHelper.scheduleDebtReminder(
                    context = getApplication(),
                    debtId = debtId,
                    partyName = partyName,
                    amount = amount,
                    currency = currency,
                    note = note ?: "مستحق اليوم",
                    triggerTimeMs = adjustedReminder
                )
            }
        }
    }

    fun updateDebt(debt: Debt, partyName: String) {
        if (debt.amount <= 0) return
        viewModelScope.launch {
            repository.updateDebt(debt)
            val rem = debt.reminderDate
            if (rem != null && rem > System.currentTimeMillis()) {
                NotificationHelper.scheduleDebtReminder(
                    context = getApplication(),
                    debtId = debt.id,
                    partyName = partyName,
                    amount = debt.amount,
                    currency = debt.currency,
                    note = debt.note ?: "مستحق اليوم",
                    triggerTimeMs = adjustReminderForFriday(rem)
                )
            }
        }
    }

    fun softDeleteDebt(debt: Debt) {
        viewModelScope.launch {
            repository.softDeleteDebt(debt)
            NotificationHelper.cancelDebtReminder(getApplication(), debt.id)
        }
    }

    fun deleteDebt(debt: Debt) {
        viewModelScope.launch {
            deleteDebtAttachmentFiles(debt)
            repository.deleteDebtWithPayments(debt)
            NotificationHelper.cancelDebtReminder(getApplication(), debt.id)
        }
    }

    // Recycle Bin actions
    fun restoreParty(party: Party) {
        viewModelScope.launch {
            repository.restoreParty(party)
        }
    }

    fun restoreDebt(debt: Debt) {
        viewModelScope.launch {
            repository.restoreDebt(debt)
        }
    }

    fun restoreAllTrash() {
        viewModelScope.launch {
            repository.restoreAllTrash()
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            // Permanent deletion from the recycle bin also removes attachment files.
            try {
                val trashedDebts = repository.deletedDebts.first()
                for (d in trashedDebts) deleteDebtAttachmentFiles(d)
                val trashedParties = repository.deletedParties.first()
                for (p in trashedParties) {
                    val partyDebts = repository.getAllDebtsForParty(p.id)
                    for (d in partyDebts) deleteDebtAttachmentFiles(d)
                }
            } catch (_: Exception) {
                // Never let attachment cleanup block emptying the recycle bin.
            }
            val removedIds = repository.emptyTrash()
            for (debtId in removedIds) {
                NotificationHelper.cancelDebtReminder(getApplication(), debtId)
            }
        }
    }

    // Team management actions
    fun addTeamMember(name: String, email: String, role: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.insertTeamMember(
                TeamMember(
                    name = clean,
                    email = email.trim(),
                    role = role,
                    isActive = false
                )
            )
        }
    }

    fun updateTeamMember(member: TeamMember) {
        viewModelScope.launch {
            repository.updateTeamMember(member.copy(name = member.name.trim(), email = member.email.trim()))
        }
    }

    fun deleteTeamMember(member: TeamMember) {
        viewModelScope.launch {
            repository.deleteTeamMember(member)
        }
    }

    fun setActiveTeamMember(memberId: Int?) {
        viewModelScope.launch {
            repository.setActiveTeamMember(memberId)
        }
    }

    fun removeAttachment(path: String?) {
        if (path.isNullOrBlank()) return
        com.example.utils.AttachmentStore.delete(getApplication(), path)
    }

    private suspend fun deleteDebtAttachmentFiles(debt: Debt) {
        val payments = repository.getPaymentsForDebt(debt.id).first()
        for (p in payments) removeAttachment(p.attachmentPath)
        removeAttachment(debt.attachmentPath)
    }

    // Payment CRUD
    fun recordPayment(
        debtId: Int,
        amount: Double,
        exchangeRate: Double?,
        debt: Debt,
        partyName: String,
        attachmentPath: String? = null
    ) {
        if (amount <= 0) return
        viewModelScope.launch {
            repository.insertPayment(
                Payment(
                    debtId = debtId,
                    amount = amount,
                    exchangeRate = exchangeRate ?: defaultExchangeRate(),
                    recordedBy = currentRecorderName(),
                    attachmentPath = attachmentPath
                )
            )

            val currentPayments = repository.getPaymentsForDebt(debtId).first()
            val totalPaid = currentPayments.sumOf { it.amount }
            if (totalPaid >= debt.amount) {
                NotificationHelper.cancelDebtReminder(getApplication(), debtId)
            }
        }
    }

    fun deletePayment(payment: Payment) {
        viewModelScope.launch {
            removeAttachment(payment.attachmentPath)
            repository.deletePayment(payment)
        }
    }

    fun returnCollateral(debt: Debt) {
        viewModelScope.launch {
            repository.updateDebt(
                debt.copy(collateralReturnedAt = System.currentTimeMillis())
            )
        }
    }

    // Expense & Category CRUD
    fun addExpense(amount: Double, categoryId: Int?, note: String?, date: Long = System.currentTimeMillis()) {
        if (amount <= 0) return
        viewModelScope.launch {
            repository.insertExpense(
                Expense(
                    amount = amount,
                    date = date,
                    categoryId = categoryId,
                    note = note?.trim()?.takeIf { it.isNotEmpty() }
                )
            )
        }
    }

    fun deleteExpense(expense: Expense) {
        viewModelScope.launch {
            repository.deleteExpense(expense)
        }
    }

    fun addCategory(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.insertCategory(Category(name = clean))
        }
    }

    // Settings helpers
    fun saveSetting(key: String, value: String) {
        val updatedMap = _settingsMap.value.toMutableMap()
        updatedMap[key] = value
        _settingsMap.value = updatedMap
        viewModelScope.launch {
            repository.insertSetting(key, value)
        }
    }

    fun defaultExchangeRate(): Double {
        return _settingsMap.value["default_exchange_rate"]?.toDoubleOrNull()?.takeIf { it > 0 } ?: 1500.0
    }

    fun isFridayBlocked(): Boolean {
        if (_settingsMap.value["no_friday_reminders"] != "true") return false
        return Calendar.getInstance().get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
    }

    fun adjustReminderForFriday(triggerTimeMs: Long): Long {
        if (_settingsMap.value["no_friday_reminders"] != "true") return triggerTimeMs
        val cal = Calendar.getInstance().apply { timeInMillis = triggerTimeMs }
        if (cal.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
            cal.set(Calendar.HOUR_OF_DAY, 9)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
        }
        return cal.timeInMillis
    }

    // PDF Exports
    fun exportAllDebtsPdf(context: Context, onReady: (File?) -> Unit) {
        viewModelScope.launch {
            val partiesList = repository.parties.first()
            val debtsList = repository.debts.first()
            val paymentsList = repository.payments.first()
            onReady(PdfExportHelper.exportAllDebtsPdf(context, partiesList, debtsList, paymentsList))
        }
    }

    fun exportPartyStatementPdf(context: Context, party: Party, onReady: (File?) -> Unit) {
        viewModelScope.launch {
            val partyDebts = repository.getDebtsForParty(party.id).first()
            val paymentsList = repository.payments.first()
            onReady(PdfExportHelper.exportPartyStatementPdf(context, party, partyDebts, paymentsList))
        }
    }

    // Voice Parser for Arabic Voice command
    fun parseVoiceText(transcript: String): ParsedVoiceResult {
        var party: String? = null
        var amount: Double? = null
        var currency = "USD"
        var type = "credit"

        val normalized = normalizeArabicDigits(transcript).lowercase(Locale.getDefault())

        val numbers = "\\d+(?:\\.\\d+)?".toRegex().findAll(normalized).mapNotNull { it.value.toDoubleOrNull() }.toList()
        if (numbers.isNotEmpty()) {
            amount = numbers[0]
            if (normalized.contains("ألف") || normalized.contains("الف")) {
                if (amount < 1000) amount *= 1000
            } else if (normalized.contains("مليون")) {
                if (amount < 1000000) amount *= 1000000
            }
        } else {
            amount = when {
                normalized.contains("نصف مليون") || normalized.contains("نص مليون") -> 500000.0
                normalized.contains("مليون") -> 1000000.0
                normalized.contains("مائة ألف") || normalized.contains("مية الف") -> 100000.0
                normalized.contains("خمسون ألف") || normalized.contains("خمسين الف") -> 50000.0
                normalized.contains("خمس وعشرون ألف") || normalized.contains("خمسة وعشرين الف") -> 25000.0
                normalized.contains("عشرة آلاف") || normalized.contains("عشرة الف") -> 10000.0
                normalized.contains("خمسة آلاف") || normalized.contains("خمسة الف") -> 5000.0
                normalized.contains("ألفين") || normalized.contains("الفين") -> 2000.0
                normalized.contains("مية دولار") || normalized.contains("مائة دولار") -> 100.0
                normalized.contains("خمسين دولار") -> 50.0
                else -> null
            }
        }

        if (normalized.contains("دينار") || normalized.contains("د.ع") || normalized.contains("عراقي")) {
            currency = "IQD"
        } else if (normalized.contains("دولار") || normalized.contains("ورقة") || normalized.contains("$")) {
            currency = "USD"
        }

        if (normalized.contains("عليّ") || normalized.contains("استلفت") || normalized.contains("أخذت") || normalized.contains("اقترضت")) {
            type = "debit"
        } else if (normalized.contains("أعطيت") || normalized.contains("أقرضت") || normalized.contains("دينت")) {
            type = "credit"
        }

        val words = normalized.split(Regex("\\s+")).filter { it.isNotBlank() }
        val keywords = listOf("أقرضت", "أعطيت", "استلفت", "اقترضت", "من", "لصديقي", "لـ")
        val stopWords = setOf("ألف", "الف", "آلاف", "مليون", "دولار", "دينار", "ورقة", "د.ع")
        for (keyword in keywords) {
            val idx = words.indexOf(keyword)
            if (idx != -1 && idx + 1 < words.size) {
                val candidate = words[idx + 1]
                if (candidate !in stopWords && !candidate.first().isDigit()) {
                    party = candidate
                    if (idx + 2 < words.size && words[idx + 2] !in stopWords && !words[idx + 2].first().isDigit()) {
                        party = "$party ${words[idx + 2]}"
                    }
                    break
                }
            }
        }

        return ParsedVoiceResult(
            partyName = party,
            amount = amount,
            currency = currency,
            type = type
        )
    }

    private fun normalizeArabicDigits(input: String): String {
        val arabicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
        var result = input
        for (i in arabicDigits.indices) {
            result = result.replace(arabicDigits[i], ('0'.code + i).toChar())
        }
        return result
    }

    data class ParsedVoiceResult(
        val partyName: String?,
        val amount: Double?,
        val currency: String,
        val type: String
    )

    // Profit and Loss calculations on IQD fluctuations
    fun calculateExchangeGainLoss(debt: Debt, payments: List<Payment>): Double {
        if (debt.currency != "IQD") return 0.0
        val originalRate = debt.originalExchangeRate?.takeIf { it > 0.0 } ?: return 0.0

        var totalUsdDifference = 0.0
        for (p in payments) {
            val rateAtPayment = p.exchangeRate?.takeIf { it > 0.0 } ?: originalRate
            val usdAtOriginal = p.amount / originalRate
            val usdAtPayment = p.amount / rateAtPayment
            totalUsdDifference += (usdAtOriginal - usdAtPayment)
        }
        return totalUsdDifference
    }

    // 1.098: backups are saved locally on the device (Downloads/ديوني) — CSV, JSON and full ZIP with attachments.
    private fun backupStamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    fun saveBackupCsvToDevice(context: Context, onResult: (BackupStorage.SavedBackup?) -> Unit) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                val csv = repository.exportBackupCsv()
                BackupStorage.saveToDevice(
                    context,
                    "diwani_backup_${backupStamp()}.csv",
                    "text/csv",
                    csv.toByteArray(Charsets.UTF_8)
                )
            }
            onResult(saved)
        }
    }

    fun saveBackupJsonToDevice(context: Context, onResult: (BackupStorage.SavedBackup?) -> Unit) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                val json = repository.exportBackupJson()
                BackupStorage.saveToDevice(
                    context,
                    "diwani_backup_${backupStamp()}.json",
                    "application/json",
                    json.toByteArray(Charsets.UTF_8)
                )
            }
            onResult(saved)
        }
    }

    fun saveBackupZipToDevice(context: Context, onResult: (BackupStorage.SavedBackup?) -> Unit) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                val zip = repository.exportBackupZipBytes(context) ?: return@withContext null
                BackupStorage.saveToDevice(
                    context,
                    "diwani_backup_${backupStamp()}.zip",
                    "application/zip",
                    zip
                )
            }
            onResult(saved)
        }
    }

    fun previewBackup(jsonStr: String, onPreviewReady: (BackupPreview?) -> Unit) {
        viewModelScope.launch {
            val preview = try {
                withContext(Dispatchers.IO) { repository.parseBackupJsonPreview(jsonStr) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                null
            }
            onPreviewReady(preview)
        }
    }

    fun previewBackupZip(zipBytes: ByteArray, onPreviewReady: (BackupPreview?) -> Unit) {
        viewModelScope.launch {
            val preview = try {
                withContext(Dispatchers.IO) { repository.parseBackupZipPreview(zipBytes) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                null
            }
            onPreviewReady(preview)
        }
    }

    fun executeImport(jsonStr: String, mode: String, context: Context?, onFinished: (Boolean) -> Unit) {
        viewModelScope.launch {
            _importProgress.value = Pair(0, 100)
            val success = try {
                withContext(Dispatchers.IO) {
                    repository.importBackupJson(jsonStr, mode, context) { done, total ->
                        _importProgress.value = Pair(done, total)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _importProgress.value = null
                throw e
            } catch (_: Exception) {
                false
            } catch (_: OutOfMemoryError) {
                false
            }
            _importProgress.value = null
            onFinished(success)
        }
    }

    fun executeImportZip(
        context: Context,
        zipBytes: ByteArray,
        mode: String,
        onFinished: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _importProgress.value = Pair(0, 100)
            val success = try {
                withContext(Dispatchers.IO) {
                    repository.importBackupZip(context, zipBytes, mode) { done, total ->
                        _importProgress.value = Pair(done, total)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _importProgress.value = null
                throw e
            } catch (_: Exception) {
                false
            } catch (_: OutOfMemoryError) {
                false
            }
            _importProgress.value = null
            onFinished(success)
        }
    }

    // Invoice Scanner states & methods
    private val _isScanningInvoice = MutableStateFlow(false)
    val isScanningInvoice: StateFlow<Boolean> = _isScanningInvoice.asStateFlow()

    private val _scannedInvoiceData = MutableStateFlow<InvoiceData?>(null)
    val scannedInvoiceData: StateFlow<InvoiceData?> = _scannedInvoiceData.asStateFlow()

    private val _scanErrorMessage = MutableStateFlow<String?>(null)
    val scanErrorMessage: StateFlow<String?> = _scanErrorMessage.asStateFlow()

    private val _scanProgress = MutableStateFlow<InvoiceOcrEngine.Progress?>(null)
    val scanProgress: StateFlow<InvoiceOcrEngine.Progress?> = _scanProgress.asStateFlow()

    fun scanInvoice(context: Context, imageUri: Uri, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            _isScanningInvoice.value = true
            _scanErrorMessage.value = null
            _scannedInvoiceData.value = null
            _scanProgress.value = InvoiceOcrEngine.Progress(0f, "تجهيز القراءة...")

            val result = InvoiceScannerHelper.scanInvoiceImage(context, imageUri) { progress ->
                _scanProgress.value = progress
            }
            _isScanningInvoice.value = false

            result.onSuccess { data ->
                _scannedInvoiceData.value = data
                _scanProgress.value = null
                onResult(true)
            }.onFailure { error ->
                _scanErrorMessage.value = error.message ?: "حدث خطأ أثناء قراءة الفاتورة."
                _scanProgress.value = null
                onResult(false)
            }
        }
    }

    fun clearScannedInvoice() {
        _scannedInvoiceData.value = null
        _scanErrorMessage.value = null
        _scanProgress.value = null
    }
}

/**
 * Compatibility alias: older code/tests referred to the controller as
 * `MainController`. New code should use [MainViewModel].
 */
typealias MainController = MainViewModel
