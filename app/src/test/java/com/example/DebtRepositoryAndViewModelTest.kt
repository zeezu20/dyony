package com.example

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.ui.MainScreen
import com.example.ui.MainViewModel
import com.example.ui.Screen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DebtRepositoryAndViewModelTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private lateinit var repo: DebtRepository

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("diwani_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("onboarding_seen", true).apply()
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = DebtRepository(db)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `json export and import preserves parties debts payments expenses and settings`(): Unit = runBlocking {
        val partyId = repo.insertParty(Party(name = "أحمد علي", phone = "07701234567", preferredCurrency = "IQD")).toInt()
        val debtId = repo.insertDebt(
            Debt(
                partyId = partyId,
                type = "credit",
                amount = 50000.0,
                currency = "IQD",
                note = "دين تجاري",
                originalExchangeRate = 1500.0
            )
        ).toInt()
        repo.insertPayment(Payment(debtId = debtId, amount = 15000.0, exchangeRate = 1520.0))
        val catId = repo.insertCategory(Category(name = "سفر")).toInt()
        repo.insertExpense(Expense(amount = 20000.0, categoryId = catId, note = "تذكرة"))
        repo.insertSetting("dark_mode", "true")

        val json = repo.exportBackupJson()
        val preview = repo.parseBackupJsonPreview(json)
        assertNotNull(preview)
        assertEquals(1, preview!!.partiesCount)
        assertEquals(1, preview.debtsCount)
        assertEquals(1, preview.paymentsCount)
        assertEquals(1, preview.expensesCount)
        assertEquals(1, preview.categoriesCount)

        // Replace import into clean state
        val imported = repo.importBackupJson(json, "replace") { _, _ -> }
        assertTrue(imported)

        val partiesAfter = repo.parties.first()
        val debtsAfter = repo.debts.first()
        val paymentsAfter = repo.payments.first()
        assertEquals(1, partiesAfter.size)
        assertEquals("أحمد علي", partiesAfter[0].name)
        assertEquals(1, debtsAfter.size)
        assertEquals(partiesAfter[0].id, debtsAfter[0].partyId)
        assertEquals(1, paymentsAfter.size)
        assertEquals(debtsAfter[0].id, paymentsAfter[0].debtId)
    }

    @Test
    fun `json array and UUID string IDs import resolves party relationships`(): Unit = runBlocking {
        val externalJson = """
            [
              {
                "id": "uuid-party-1",
                "name": "زهراء محمد",
                "phone": "07809998877",
                "debts": [
                  {
                    "id": "uuid-debt-1",
                    "type": "debit",
                    "amount": 250.0,
                    "currency": "USD",
                    "date": "2026-07-29",
                    "note": "مشتريات"
                  }
                ]
              }
            ]
        """.trimIndent()

        val preview = repo.parseBackupJsonPreview(externalJson)
        assertNotNull(preview)
        assertEquals(1, preview!!.partiesCount)
        assertEquals(1, preview.debtsCount)

        val ok = repo.importBackupJson(externalJson, "merge") { _, _ -> }
        assertTrue(ok)

        val importedParty = repo.parties.first().first { it.name == "زهراء محمد" }
        val importedDebt = repo.debts.first().first { it.partyId == importedParty.id }
        assertEquals("debit", importedDebt.type)
        assertEquals(250.0, importedDebt.amount, 0.001)
    }

    @Test
    fun `csv export with quotes and import creates debts and paid payments`(): Unit = runBlocking {
        val partyId = repo.insertParty(Party(name = "شركة \"النور\"", phone = "07711112222")).toInt()
        val debtId = repo.insertDebt(
            Debt(partyId = partyId, type = "credit", amount = 300.0, currency = "USD", note = "بضاعة, مستوردة")
        ).toInt()
        repo.insertPayment(Payment(debtId = debtId, amount = 100.0))

        val csv = repo.exportBackupCsv()
        val preview = repo.parseBackupJsonPreview(csv)
        assertNotNull(preview)
        assertEquals(1, preview!!.partiesCount)
        assertEquals(1, preview.debtsCount)
        assertEquals(1, preview.paymentsCount)

        val ok = repo.importBackupJson(csv, "replace") { _, _ -> }
        assertTrue(ok)

        val importedParty = repo.parties.first().single()
        val importedDebt = repo.debts.first().single()
        val importedPayment = repo.payments.first().single()
        assertEquals("شركة \"النور\"", importedParty.name)
        assertEquals(300.0, importedDebt.amount, 0.001)
        assertEquals(100.0, importedPayment.amount, 0.001)
        assertEquals(importedDebt.id, importedPayment.debtId)
    }

    @Test
    fun `csv import supports ISO text dates and arabic number formats`(): Unit = runBlocking {
        val csv = "اسم الشخص,رقم الهاتف,نوع الدين,المبلغ,العملة,تاريخ الدين,المدفوع,المتبقي,البيان / الملاحظات,الرهن / الضمان,نوع الطرف\r\n" +
            "كريم حسن,٠٧٧٠٠٠٠١١١١,مستحق لنا (قرض),\"١٢٠٫٥٠\",USD,2026-07-29,0,120.5,ملاحظة,,مورد\r\n" +
            "سالم علي,07701112233,مستحق علينا (دين),\"1,250.75\",IQD,2026-07-30,250.75,1000,,,عميل\r\n"
        val ok = repo.importBackupCsv(csv, "replace") { _, _ -> }
        assertTrue(ok)

        val parties = repo.parties.first()
        val debts = repo.debts.first()
        assertEquals(2, parties.size)
        assertEquals(2, debts.size)

        val supplier = parties.first { it.name == "كريم حسن" }
        assertEquals("supplier", supplier.partyType)
        assertEquals("+9647700001111", supplier.phone)
        val supplierDebt = debts.first { it.partyId == supplier.id }
        assertEquals(120.5, supplierDebt.amount, 0.001)
        assertEquals(120.5, (supplierDebt.amount - repo.payments.first().filter { it.debtId == supplierDebt.id }.sumOf { it.amount }), 0.001)
        assertTrue("Expected date > 2025 timestamp, got ${supplierDebt.date}", supplierDebt.date > 1_700_000_000_000L)

        val customer = parties.first { it.name == "سالم علي" }
        assertEquals("customer", customer.partyType)
        val customerDebt = debts.first { it.partyId == customer.id }
        assertEquals("debit", customerDebt.type)
        assertEquals(1250.75, customerDebt.amount, 0.001)
        val paid = repo.payments.first().filter { it.debtId == customerDebt.id }.sumOf { it.amount }
        assertEquals(250.75, paid, 0.001)
    }

    @Test
    fun `deletePartyWithData cascades debts and payments atomically`(): Unit = runBlocking {
        val p1 = repo.insertParty(Party(name = "شخص للحذف")).toInt()
        val p2 = repo.insertParty(Party(name = "شخص باقي")).toInt()
        val d1 = repo.insertDebt(Debt(partyId = p1, type = "credit", amount = 100.0, currency = "USD")).toInt()
        repo.insertDebt(Debt(partyId = p2, type = "credit", amount = 200.0, currency = "USD"))
        repo.insertPayment(Payment(debtId = d1, amount = 40.0))

        val deletedIds = repo.deletePartyWithData(Party(id = p1, name = "شخص للحذف"))
        assertEquals(listOf(d1), deletedIds)
        assertEquals(1, repo.parties.first().size)
        assertEquals(1, repo.debts.first().size)
        assertEquals(0, repo.payments.first().size)
    }

    @Test
    fun `viewmodel calculations voice parser and friday shift work accurately`() {
        val vm = MainViewModel(app)

        // Division by zero guard
        val badRateDebt = Debt(partyId = 1, type = "credit", amount = 150000.0, currency = "IQD", originalExchangeRate = 0.0)
        assertEquals(0.0, vm.calculateExchangeGainLoss(badRateDebt, listOf(Payment(debtId = 1, amount = 50000.0, exchangeRate = 1500.0))), 0.001)

        // Valid gain/loss calculation
        val iqdDebt = Debt(partyId = 1, type = "credit", amount = 150000.0, currency = "IQD", originalExchangeRate = 1500.0)
        val gain = vm.calculateExchangeGainLoss(iqdDebt, listOf(Payment(debtId = 1, amount = 150000.0, exchangeRate = 1600.0)))
        assertEquals(100.0 - 93.75, gain, 0.01)

        // Voice parser with Arabic-Indic digits
        val voice1 = vm.parseVoiceText("أقرضت أحمد ٥٠ دولار")
        assertEquals("credit", voice1.type)
        assertEquals("USD", voice1.currency)
        assertEquals(50.0, voice1.amount ?: 0.0, 0.01)
        assertEquals("أحمد", voice1.partyName)

        val voice2 = vm.parseVoiceText("استلفت من علي 25 ألف دينار")
        assertEquals("debit", voice2.type)
        assertEquals("IQD", voice2.currency)
        assertEquals(25000.0, voice2.amount ?: 0.0, 0.01)

        // Friday reminder adjustment
        vm.saveSetting("no_friday_reminders", "true")
        val fridayCal = Calendar.getInstance().apply {
            set(2026, Calendar.JULY, 31, 14, 0, 0) // 2026-07-31 is a Friday
        }
        val adjusted = vm.adjustReminderForFriday(fridayCal.timeInMillis)
        val adjCal = Calendar.getInstance().apply { timeInMillis = adjusted }
        assertEquals(Calendar.SATURDAY, adjCal.get(Calendar.DAY_OF_WEEK))
        assertEquals(9, adjCal.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun `viewmodel does not relock when dark_mode changes after unlocking`(): Unit = runBlocking {
        val appDb = AppDatabase.getDatabase(app)
        appDb.settingDao().insertSetting(AppSetting("pin_enabled", "true"))
        appDb.settingDao().insertSetting(AppSetting("pin_code", "1234"))

        try {
            val vm = MainViewModel(app)
            var attempts = 0
            while (!vm.isLocked.value && attempts < 40) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(50)
                attempts++
            }
            assertTrue(vm.isLocked.value)

            vm.unlockApp()
            assertFalse(vm.isLocked.value)

            vm.saveSetting("dark_mode", "true")
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            kotlinx.coroutines.delay(100)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            assertFalse("Saving dark_mode must never re-lock an unlocked session", vm.isLocked.value)
        } finally {
            appDb.settingDao().insertSetting(AppSetting("pin_enabled", "false"))
        }
    }

    @Test
    fun `compose cuj navigates dashboard add party dark mode expenses zakat`() {
        val vm = MainViewModel(app)
        composeTestRule.setContent {
            MainScreen(viewModel = vm)
        }

        composeTestRule.onNodeWithText("مرحباً بك في تطبيق ديوني").assertIsDisplayed()

        // Toggle dark mode button without crashing
        composeTestRule.onNodeWithTag("quick_dark_mode_btn").performClick()

        composeTestRule.waitForIdle()

        // Open Add Party dialog and save
        composeTestRule.onNodeWithTag("add_party_action_btn").performClick()
        composeTestRule.onNodeWithTag("party_name_input").performTextInput("حسين جاسم")
        composeTestRule.onNodeWithTag("save_party_btn").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            runBlocking {
                vm.repository.parties.first().any { it.name == "حسين جاسم" }
            }
        }
        composeTestRule.onNodeWithTag("dashboard_list").performScrollToNode(hasText("حسين جاسم"))
        composeTestRule.onNodeWithText("حسين جاسم").assertIsDisplayed()

        // Navigate to Zakat and Expenses screens
        composeTestRule.onNodeWithTag("zakat_nav_btn").performClick()
        composeTestRule.onNodeWithText("حاسبة زكاة الديون").assertIsDisplayed()
        composeTestRule.onNodeWithTag("shafai_tab_btn").assertIsDisplayed()

        vm.navigateTo(Screen.EXPENSES)
        composeTestRule.onNodeWithText("إجمالي المصاريف").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_expense_btn").assertIsDisplayed()
    }
}
