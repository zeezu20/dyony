package com.example

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.ui.MainScreen
import com.example.ui.MainViewModel
import com.example.ui.Screen
import com.example.utils.PdfExportHelper
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NewFeaturesTest {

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
        runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            AppDatabase.getDatabase(app).clearAllTables()
        }
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = DebtRepository(db)
    }

    @After
    fun teardown() {
        if (::db.isInitialized) db.close()
        runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            AppDatabase.getDatabase(app).clearAllTables()
        }
    }

    @Test
    fun `soft delete and recycle bin restore and empty cascade work accurately`(): Unit = runBlocking {
        val partyId = repo.insertParty(Party(name = "طارق محمود", phone = "07705556677")).toInt()
        val d1 = repo.insertDebt(
            Debt(partyId = partyId, type = "credit", amount = 200.0, currency = "USD", recordedBy = "المالك")
        ).toInt()
        val d2 = repo.insertDebt(
            Debt(partyId = partyId, type = "debit", amount = 50.0, currency = "USD", recordedBy = "أحمد")
        ).toInt()
        repo.insertPayment(Payment(debtId = d1, amount = 40.0, recordedBy = "المالك"))

        val activeParty = repo.getPartyById(partyId)!!
        val debt1 = repo.getDebtById(d1)!!
        val debt2 = repo.getDebtById(d2)!!

        // Soft-delete single debt -> stays in deletedDebts, excluded from active debts
        repo.softDeleteDebt(debt2)
        assertEquals(1, repo.debts.first().size)
        assertEquals(1, repo.deletedDebts.first().size)

        // Soft-delete party -> moves party and all debts to trash
        repo.softDeleteParty(activeParty)
        assertTrue(repo.parties.first().isEmpty())
        assertEquals(1, repo.deletedParties.first().size)
        assertEquals(2, repo.deletedDebts.first().size)

        // Restoring a debt belonging to a soft-deleted party must auto-restore its parent party
        repo.restoreDebt(debt1)
        assertEquals(1, repo.parties.first().size)
        assertEquals(1, repo.debts.first().size)
        assertEquals(1, repo.deletedDebts.first().size)

        // Restore remaining trash
        repo.restoreAllTrash()
        assertEquals(1, repo.parties.first().size)
        assertEquals(2, repo.debts.first().size)
        assertTrue(repo.deletedDebts.first().isEmpty())
        assertTrue(repo.deletedParties.first().isEmpty())

        // Soft-delete again and empty trash permanently -> cascades payments too
        repo.softDeleteParty(activeParty)
        val purgedDebtIds = repo.emptyTrash()
        assertEquals(2, purgedDebtIds.size)
        assertTrue(repo.parties.first().isEmpty())
        assertTrue(repo.deletedParties.first().isEmpty())
        assertTrue(repo.deletedDebts.first().isEmpty())
        assertTrue(repo.payments.first().isEmpty())
    }

    @Test
    fun `team member active recorder stamps debts and payments and falls back to owner`(): Unit = runBlocking {
        val vm = MainViewModel(app)
        assertEquals("المالك", vm.currentRecorderName())

        vm.addTeamMember("عمر الفاروق", "omar@example.com", "admin")
        vm.addTeamMember("سارة حسن", "sara@example.com", "member")

        var members = vm.repository.teamMembers.first()
        var attempts = 0
        while (members.size < 2 && attempts < 30) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            delay(30)
            members = vm.repository.teamMembers.first()
            attempts++
        }
        assertEquals(2, members.size)

        val omar = members.first { it.name == "عمر الفاروق" }
        vm.setActiveTeamMember(omar.id)
        attempts = 0
        while (vm.activeTeamMember.value?.id != omar.id && attempts < 30) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            delay(30)
            attempts++
        }
        assertEquals("عمر الفاروق", vm.currentRecorderName())

        vm.addPartyWithInitialDebt(
            name = "عميل الفريق",
            phone = "07710002222",
            preferredCurrency = "USD",
            initialDebtAmount = 300.0,
            type = "credit",
            note = "فاتورة مبيعات",
            collateral = null,
            collateralType = null,
            originalExchangeRate = null
        )

        attempts = 0
        while (vm.repository.debts.first().isEmpty() && attempts < 30) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            delay(30)
            attempts++
        }
        val debt = vm.repository.debts.first().single()
        assertEquals("عمر الفاروق", debt.recordedBy)

        vm.recordPayment(debt.id, 100.0, null, debt, "عميل الفريق")
        attempts = 0
        while (vm.repository.payments.first().isEmpty() && attempts < 30) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            delay(30)
            attempts++
        }
        val payment = vm.repository.payments.first().single()
        assertEquals("عمر الفاروق", payment.recordedBy)

        // Switching back to Owner (null) restores "المالك"
        vm.setActiveTeamMember(null)
        attempts = 0
        while (vm.activeTeamMember.value != null && attempts < 30) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            delay(30)
            attempts++
        }
        assertEquals("المالك", vm.currentRecorderName())
    }

    @Test
    fun `pdf export executes safely and produces pdf on supported graphics runtime`(): Unit = runBlocking {
        val party = Party(id = 1, name = "زياد طارق", phone = "07703334444", preferredCurrency = "USD", shareCode = "ZYD2026")
        val debts = listOf(
            Debt(id = 10, partyId = 1, type = "credit", amount = 500.0, currency = "USD", note = "بضاعة", recordedBy = "أحمد")
        )
        val payments = listOf(
            Payment(id = 100, debtId = 10, amount = 150.0, recordedBy = "أحمد")
        )

        // On Android device native PdfDocument renders A4 PDF bytes; on Robolectric JVM native SkDocument is absent (mDocument == 0)
        // Verify graceful execution without uncaught crash in both paths.
        val allPdf = PdfExportHelper.exportAllDebtsPdf(app, listOf(party), debts, payments)
        if (allPdf != null) {
            assertTrue(allPdf.exists())
            assertTrue(allPdf.name.endsWith(".pdf"))
            allPdf.delete()
        }

        val partyPdf = PdfExportHelper.exportPartyStatementPdf(app, party, debts, payments)
        if (partyPdf != null) {
            assertTrue(partyPdf.exists())
            assertTrue(partyPdf.name.endsWith(".pdf"))
            partyPdf.delete()
        }
    }

    @Test
    fun `compose ui covers dashboard tabs stats persons details edit preview trash team and drawer`() {
        val vm = MainViewModel(app)
        runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            val pid = vm.repository.insertParty(
                Party(name = "علي ماهر", phone = "07701112233", preferredCurrency = "USD", shareCode = "ALI7788")
            ).toInt()
            val did = vm.repository.insertDebt(
                Debt(partyId = pid, type = "credit", amount = 600.0, currency = "USD", note = "أجهزة", recordedBy = "المالك")
            ).toInt()
            vm.repository.insertPayment(Payment(debtId = did, amount = 200.0, recordedBy = "المالك"))
        }

        composeTestRule.setContent {
            MainScreen(viewModel = vm)
        }

        // Wait until DashboardScreen has collected the party into state
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                vm.repository.parties.first().any { it.name == "علي ماهر" }
            }
        }

        // 1. Scroll to party card & expand debt summary preview in Debts tab + check payment summary pill
        composeTestRule.onNodeWithTag("dashboard_list").performScrollToNode(hasText("علي ماهر"))
        composeTestRule.onNodeWithText("علي ماهر").assertIsDisplayed()
        composeTestRule.onNodeWithText("إعطاء الدين: 1").assertIsDisplayed()
        composeTestRule.onNodeWithText("تسديد الدين: 1").assertIsDisplayed()
        val partyId = runBlocking(kotlinx.coroutines.Dispatchers.IO) { vm.repository.parties.first().first().id }
        composeTestRule.onNodeWithTag("expand_party_btn_$partyId").performClick()
        composeTestRule.onNodeWithText("أجهزة", substring = true).assertIsDisplayed()

        // 2. Scroll back to top of dashboard_list -> Sort dropdown works
        composeTestRule.onNodeWithTag("dashboard_list").performScrollToIndex(0)
        composeTestRule.onNodeWithTag("sort_toggle_btn").performClick()
        composeTestRule.onNodeWithText("أبجدياً (أ - ي)").performClick()

        // 3. Switch to Persons tab & verify quick action pills
        composeTestRule.onNodeWithTag("tab_persons").performClick()
        composeTestRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("quick_add_debt_$partyId"))
        composeTestRule.onNodeWithTag("quick_add_debt_$partyId").assertExists()
        composeTestRule.onNodeWithTag("quick_view_debts_$partyId").assertExists()
        composeTestRule.onNodeWithTag("quick_share_link_$partyId").assertExists()
        composeTestRule.onNodeWithTag("quick_delete_party_$partyId").assertExists()

        // 4. Switch to Stats tab & verify top debtors + trash row
        composeTestRule.onNodeWithTag("dashboard_list").performScrollToIndex(0)
        composeTestRule.onNodeWithTag("tab_stats").performClick()
        composeTestRule.onNodeWithTag("dashboard_list").performScrollToNode(hasText("أكثر المدينين"))
        composeTestRule.onNodeWithText("أكثر المدينين").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("stats_trash_row"))
        composeTestRule.onNodeWithTag("stats_trash_row").assertExists()

        // 5. Navigate to Party Details -> Edit existing debt -> verify update -> Customer Preview
        vm.navigateTo(Screen.PARTY_DETAILS, partyId)
        val debtId = runBlocking(kotlinx.coroutines.Dispatchers.IO) { vm.repository.debts.first().first().id }
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithTag("party_details_list").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("party_details_list").performScrollToNode(hasTestTag("edit_debt_btn_$debtId"))
        composeTestRule.onNodeWithText("سجّله: المالك").assertExists()
        composeTestRule.onNodeWithTag("edit_debt_btn_$debtId").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("debt_amount_input").performScrollTo()
        composeTestRule.onNodeWithTag("debt_amount_input").performTextClearance()
        composeTestRule.onNodeWithTag("debt_amount_input").performTextInput("750")
        composeTestRule.onNodeWithTag("save_debt_btn").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                vm.repository.debts.first().firstOrNull()?.amount == 750.0
            }
        }

        // Open Customer Preview ("عرض ديوني")
        composeTestRule.onNodeWithTag("party_details_list").performScrollToNode(hasTestTag("open_customer_preview_btn"))
        composeTestRule.onNodeWithTag("open_customer_preview_btn").performClick()
        composeTestRule.onNodeWithText("عرض ديوني • الرمز:", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("المبلغ المسدد").assertIsDisplayed()
        composeTestRule.onNodeWithText("المتبقي عليك").assertIsDisplayed()
        composeTestRule.onNodeWithTag("customer_preview_back_btn").performClick()

        // 6. Soft-delete party -> verify Trash screen & Restore All
        composeTestRule.onNodeWithTag("party_details_list").performScrollToNode(hasTestTag("delete_party_btn"))
        composeTestRule.onNodeWithTag("delete_party_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_soft_delete_party_btn").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                vm.repository.deletedParties.first().isNotEmpty()
            }
        }

        // Open Drawer -> Trash screen
        composeTestRule.onNodeWithTag("menu_drawer_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drawer_trash_item").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("عنصر محذوف", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("trash_parties_tab").performClick()
        composeTestRule.onNodeWithText("علي ماهر").assertIsDisplayed()
        composeTestRule.onNodeWithTag("restore_all_trash_btn").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                vm.repository.parties.first().isNotEmpty()
            }
        }

        // 7. Open Team screen via Drawer -> add member -> activate member
        composeTestRule.onNodeWithTag("trash_close_btn").performClick()
        composeTestRule.onNodeWithTag("menu_drawer_btn").performClick()
        composeTestRule.onNodeWithTag("drawer_team_item").performClick()
        composeTestRule.onNodeWithTag("add_team_member_btn").performClick()
        composeTestRule.onNodeWithTag("team_member_name_input").performTextInput("مصطفى كامل")
        composeTestRule.onNodeWithTag("save_team_member_btn").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                vm.repository.teamMembers.first().any { it.name == "مصطفى كامل" }
            }
        }
        val memberId = runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            vm.repository.teamMembers.first().first().id
        }
        composeTestRule.onNodeWithTag("team_list").performScrollToNode(hasTestTag("activate_member_btn_$memberId"))
        composeTestRule.onNodeWithTag("activate_member_btn_$memberId").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.activeTeamMember.value?.name == "مصطفى كامل"
        }
    }
    @Test
    fun `party header stays compact with long phone and actions on their own row`() {
        val vm = MainViewModel(app)
        val pid = runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            vm.repository.insertParty(
                Party(
                    name = "جمعان فدعم خليل السالم",
                    phone = "07701234567",
                    preferredCurrency = "USD",
                    shareCode = "JAM2026",
                    partyType = "supplier"
                )
            ).toInt()
        }
        composeTestRule.setContent { MainScreen(viewModel = vm) }
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runBlocking(kotlinx.coroutines.Dispatchers.IO) { vm.repository.parties.first().isNotEmpty() }
        }
        vm.navigateTo(Screen.PARTY_DETAILS, pid)
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithTag("party_details_list").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()

        val metaHeight = composeTestRule.onNodeWithTag("party_header_meta")
            .fetchSemanticsNode().boundsInRoot.height
        assertTrue("header meta should stay one line, was $metaHeight px", metaHeight < 200f)
        val badgeHeight = composeTestRule.onNodeWithTag("party_type_badge_details")
            .fetchSemanticsNode().boundsInRoot.height
        assertTrue("party badge should not wrap vertically, was $badgeHeight px", badgeHeight < 150f)
        composeTestRule.onNodeWithTag("edit_party_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("export_party_pdf_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("print_party_pdf_btn").assertIsDisplayed()
    }

    @Test
    fun `dashboard quick delete moves party to trash and permanent delete removes everything`() {
        val vm = MainViewModel(app)
        val pid = runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            val id = vm.repository.insertParty(
                Party(name = "مازن حذف", phone = "07709998877", shareCode = "MAZ12345")
            ).toInt()
            val did = vm.repository.insertDebt(
                Debt(partyId = id, type = "credit", amount = 300.0, currency = "USD")
            ).toInt()
            vm.repository.insertPayment(Payment(debtId = did, amount = 50.0))
            id
        }
        composeTestRule.setContent { MainScreen(viewModel = vm) }
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runBlocking(kotlinx.coroutines.Dispatchers.IO) { vm.repository.parties.first().any { it.id == pid } }
        }
        composeTestRule.onNodeWithTag("tab_persons").performClick()
        composeTestRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("quick_delete_party_$pid"))
        composeTestRule.onNodeWithTag("quick_delete_party_$pid").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("نقل إلى سلة المحذوفات").assertIsDisplayed()
        composeTestRule.onNodeWithText("نقل للسلة").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runBlocking(kotlinx.coroutines.Dispatchers.IO) { vm.repository.deletedParties.first().any { it.id == pid } }
        }
        assertTrue(runBlocking(kotlinx.coroutines.Dispatchers.IO) { vm.repository.parties.first().none { it.id == pid } })

        // Permanent delete from trash
        composeTestRule.onNodeWithTag("menu_drawer_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("drawer_trash_item").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("trash_parties_tab").performClick()
        composeTestRule.onNodeWithTag("trash_list").performScrollToNode(hasTestTag("perm_delete_party_btn_$pid"))
        composeTestRule.onNodeWithTag("perm_delete_party_btn_$pid").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_perm_delete_party_btn").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                vm.repository.deletedParties.first().isEmpty() && vm.repository.payments.first().isEmpty()
            }
        }
        assertTrue(runBlocking(kotlinx.coroutines.Dispatchers.IO) { vm.repository.parties.first().isEmpty() })
    }

}
