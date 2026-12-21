package com.example.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.backup.BackupScreen
import com.example.utils.ContactImporter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
import com.example.utils.AppLanguage
import com.example.utils.LocalAppLanguage
import com.example.utils.tr
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.Debt
import com.example.ui.components.AddDebtDialog
import com.example.ui.components.AddPartyDialog
import com.example.ui.screens.*
import com.example.ui.theme.DiwaniRed
import com.example.ui.theme.DiwaniSizes
import com.example.ui.theme.DiwaniSpacing
import com.example.ui.theme.MyApplicationTheme
import com.example.utils.ApkDownloader
import com.example.utils.ChangelogEntry
import com.example.utils.ChangelogRepository
import com.example.utils.PdfActions
import com.example.utils.UpdateInfo
import com.example.utils.WhatsAppHelper
import com.example.utils.isNewer
import com.example.utils.prefs
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val parties by viewModel.repository.parties.collectAsStateWithLifecycle(initialValue = emptyList())
    val deletedParties by viewModel.repository.deletedParties.collectAsStateWithLifecycle(initialValue = emptyList())
    val debts by viewModel.repository.debts.collectAsStateWithLifecycle(initialValue = emptyList())
    val deletedDebts by viewModel.repository.deletedDebts.collectAsStateWithLifecycle(initialValue = emptyList())
    val payments by viewModel.repository.payments.collectAsStateWithLifecycle(initialValue = emptyList())
    val expenses by viewModel.repository.expenses.collectAsStateWithLifecycle(initialValue = emptyList())
    val categories by viewModel.repository.categories.collectAsStateWithLifecycle(initialValue = emptyList())
    val teamMembers by viewModel.repository.teamMembers.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeTeamMember by viewModel.activeTeamMember.collectAsStateWithLifecycle()
    val settingsMap by viewModel.settingsMap.collectAsStateWithLifecycle()
    val selectedPartyId by viewModel.selectedPartyId.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isLocked by viewModel.isLocked.collectAsStateWithLifecycle()
    val isScanningInvoice by viewModel.isScanningInvoice.collectAsStateWithLifecycle()
    val scannedInvoiceData by viewModel.scannedInvoiceData.collectAsStateWithLifecycle()
    val scanErrorMessage by viewModel.scanErrorMessage.collectAsStateWithLifecycle()
    val scanProgress by viewModel.scanProgress.collectAsStateWithLifecycle()

    // 1.097: default dark — only an explicit "false" keeps light.
    val isDarkTheme = settingsMap["dark_mode"] != "false"
    val showPaymentSummary = settingsMap["show_payment_summary"] != "false"
    val pinEnabled = settingsMap["pin_enabled"] == "true"
    val storedPin = settingsMap["pin_code"] ?: "1234"
    val noFridayReminders = settingsMap["no_friday_reminders"] == "true"
    val whatsappStoreName = settingsMap["store_name"]?.takeIf { it.isNotBlank() } ?: WhatsAppHelper.DEFAULT_STORE_NAME
    val whatsappTemplate = settingsMap["whatsapp_template"]?.takeIf { it.isNotBlank() } ?: WhatsAppHelper.DEFAULT_TEMPLATE
    val defaultGoldPrice = settingsMap["default_gold_price"]?.toDoubleOrNull()?.takeIf { it > 0 } ?: 85.0
    val defaultExchangeRate = settingsMap["default_exchange_rate"]?.toDoubleOrNull()?.takeIf { it > 0 } ?: 1500.0

    val trashCount = deletedParties.size + deletedDebts.size
    val activeRecorderName = activeTeamMember?.name?.takeIf { it.isNotBlank() } ?: "المالك"

    var showAddPartyDialog by remember { mutableStateOf(false) }
    var showImportContactsDialog by remember { mutableStateOf(false) }
    var showOnboarding by remember { mutableStateOf(!context.prefs().getBoolean("onboarding_seen", false)) }
    var showAddDebtDialog by remember { mutableStateOf(false) }
    var editingDebt by remember { mutableStateOf<Debt?>(null) }
    var preselectedDebtPartyId by remember { mutableStateOf<Int?>(null) }
    var pendingVoiceResult by remember { mutableStateOf<MainViewModel.ParsedVoiceResult?>(null) }
    var showScanInvoiceDialog by remember { mutableStateOf(false) }
    var whatsNewEntry by remember { mutableStateOf<ChangelogEntry?>(null) }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }

    fun markVersionSeen() {
        context.getSharedPreferences("diwani_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("last_seen_version", BuildConfig.VERSION_NAME)
            .apply()
        whatsNewEntry = null
    }

    fun navigateFromDrawer(screen: Screen) {
        viewModel.navigateTo(screen)
        scope.launch { drawerState.close() }
    }

    fun triggerAllDebtsPdfExport() {
        viewModel.exportAllDebtsPdf(context) { file ->
            sharePdfFile(context, file, "مشاركة سجل الديون PDF")
        }
    }

    val appLanguage = AppLanguage.normalize(settingsMap[AppLanguage.KEY_LANGUAGE])
    val isArabic = appLanguage == AppLanguage.AR
    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showImportContactsDialog = true
        } else {
            Toast.makeText(
                context,
                if (isArabic) "يرجى منح إذن جهات الاتصال من إعدادات الهاتف للاستيراد" else "Please grant contacts permission from phone settings to import",
                Toast.LENGTH_LONG
            ).show()
        }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }
    CompositionLocalProvider(LocalAppLanguage provides appLanguage) {
    MyApplicationTheme(darkTheme = isDarkTheme, isRtl = AppLanguage.isRtl(appLanguage)) {
        if (isLocked) {
            PinLockScreen(
                correctPin = storedPin,
                onUnlocked = { viewModel.unlockApp() },
                biometricEnabled = settingsMap["biometric_enabled"] == "true" &&
                    com.example.utils.BiometricLock.isActive(context)
            )
            return@MyApplicationTheme
        }

        if (showOnboarding) {
            OnboardingScreen(
                onFinish = {
                    context.prefs().edit().putBoolean("onboarding_seen", true).apply()
                    showOnboarding = false
                }
            )
            return@MyApplicationTheme
        }

        // Surface a notification's pending update.
        // Contacts permission is requested only when the user taps "Import from contacts".
        LaunchedEffect(Unit) {
            val needsNotifications = android.os.Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

            if (needsNotifications) {
                try {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } catch (_: Exception) {
                    // Never crash the app if the permission prompt cannot be shown.
                }
            }
            val prefs = context.prefs()
            prefs.getString("pending_version", null)?.let { version ->
                updateInfo = UpdateInfo(
                    version = version,
                    notes = prefs.getString("pending_notes", "") ?: "",
                    apkUrl = prefs.getString("pending_url", "") ?: ""
                )
            }
        }

        // "ما الجديد": show once per version, never on a fresh install.
        LaunchedEffect(Unit) {
            val prefs = context.getSharedPreferences("diwani_prefs", Context.MODE_PRIVATE)
            val lastSeen = prefs.getString("last_seen_version", null)
            when {
                lastSeen == null -> markVersionSeen()
                isNewer(BuildConfig.VERSION_NAME, lastSeen) ->
                    whatsNewEntry = ChangelogRepository(context).forVersion(BuildConfig.VERSION_NAME)
                lastSeen != BuildConfig.VERSION_NAME -> markVersionSeen()
            }
        }

        val activeParty = remember(parties, selectedPartyId) {
            parties.find { it.id == selectedPartyId }
        }

        // If selected party was moved to Trash/deleted while viewing details or customer preview, gracefully go back
        LaunchedEffect(currentScreen, activeParty) {
            if ((currentScreen == Screen.PARTY_DETAILS || currentScreen == Screen.CUSTOMER_PREVIEW) && activeParty == null) {
                viewModel.navigateTo(Screen.DASHBOARD)
            }
            if (currentScreen == Screen.TRASH) {
                snackbarHostState.currentSnackbarData?.dismiss()
            }
        }

        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(
                    modifier = Modifier.width(300.dp),
                    drawerContainerColor = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = DiwaniSpacing.md)
                    ) {
                        // Drawer Header: Active Recorder / Team Profile (Screenshot 6)
                        Surface(
                            onClick = { navigateFromDrawer(Screen.TEAM) },
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = DiwaniSpacing.md, vertical = DiwaniSpacing.xs)
                        ) {
                            Row(
                                modifier = Modifier.padding(DiwaniSpacing.lg),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.size(DiwaniSizes.avatar)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activeRecorderName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (activeTeamMember == null) tr("مدير • اضغط لتبديل المسجّل", "Owner • tap to switch recorder")
                                        else tr(
                                            "${if (activeTeamMember?.role == "admin") "مدير" else "عضو"} • اضغط لإدارة الفريق",
                                            "${if (activeTeamMember?.role == "admin") "Admin" else "Member"} • tap to manage the team"
                                        ),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(DiwaniSpacing.sm))

                        NavigationDrawerItem(
                            selected = currentScreen == Screen.DASHBOARD,
                            onClick = { navigateFromDrawer(Screen.DASHBOARD) },
                            icon = { Icon(Icons.Default.People, contentDescription = null) },
                            label = { Text(tr("إدارة الأشخاص والديون", "People & debts")) },
                            modifier = Modifier
                                .padding(NavigationDrawerItemDefaults.ItemPadding)
                                .testTag("drawer_dashboard_item")
                        )

                        NavigationDrawerItem(
                            selected = currentScreen == Screen.TEAM,
                            onClick = { navigateFromDrawer(Screen.TEAM) },
                            icon = { Icon(Icons.Default.Groups, contentDescription = null) },
                            label = { Text(tr("الفريق", "Team")) },
                            badge = if (teamMembers.isNotEmpty()) {
                                { Text("${teamMembers.size}") }
                            } else null,
                            modifier = Modifier
                                .padding(NavigationDrawerItemDefaults.ItemPadding)
                                .testTag("drawer_team_item")
                        )

                        NavigationDrawerItem(
                            selected = currentScreen == Screen.TRASH,
                            onClick = { navigateFromDrawer(Screen.TRASH) },
                            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = DiwaniRed) },
                            label = { Text(tr("سلة المحذوفات", "Trash")) },
                            badge = if (trashCount > 0) {
                                { Badge { Text("$trashCount") } }
                            } else null,
                            modifier = Modifier
                                .padding(NavigationDrawerItemDefaults.ItemPadding)
                                .testTag("drawer_trash_item")
                        )

                        HorizontalDivider(modifier = Modifier.padding(horizontal = DiwaniSpacing.lg, vertical = DiwaniSpacing.sm))

                        NavigationDrawerItem(
                            selected = currentScreen == Screen.EXPENSES,
                            onClick = { navigateFromDrawer(Screen.EXPENSES) },
                            icon = { Icon(Icons.Default.AccountBalanceWallet, contentDescription = null) },
                            label = { Text(tr("المصاريف", "Expenses")) },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )

                        NavigationDrawerItem(
                            selected = currentScreen == Screen.REMINDERS,
                            onClick = { navigateFromDrawer(Screen.REMINDERS) },
                            icon = { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null) },
                            label = { Text(tr("تذكيرات واتساب", "WhatsApp reminders")) },
                            modifier = Modifier
                                .padding(NavigationDrawerItemDefaults.ItemPadding)
                                .testTag("drawer_reminders_item")
                        )

                        NavigationDrawerItem(
                            selected = currentScreen == Screen.ZAKAT,
                            onClick = { navigateFromDrawer(Screen.ZAKAT) },
                            icon = { Icon(Icons.Default.Calculate, contentDescription = null) },
                            label = { Text(tr("حاسبة الزكاة", "Zakat calculator")) },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )

                        NavigationDrawerItem(
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                triggerAllDebtsPdfExport()
                            },
                            icon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                            label = { Text(tr("تصدير كل الديون PDF", "Export all debts PDF")) },
                            modifier = Modifier
                                .padding(NavigationDrawerItemDefaults.ItemPadding)
                                .testTag("drawer_export_pdf_item")
                        )


                        HorizontalDivider(modifier = Modifier.padding(horizontal = DiwaniSpacing.lg, vertical = DiwaniSpacing.sm))

                        NavigationDrawerItem(
                            selected = currentScreen == Screen.SETTINGS,
                            onClick = { navigateFromDrawer(Screen.SETTINGS) },
                            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            label = { Text(tr("الإعدادات", "Settings")) },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                        )

                        NavigationDrawerItem(
                            selected = currentScreen == Screen.BACKUP,
                            onClick = { navigateFromDrawer(Screen.BACKUP) },
                            icon = { Icon(Icons.Default.Archive, contentDescription = null) },
                            label = { Text(tr("النسخ الاحتياطي", "Backup")) },
                            modifier = Modifier
                                .padding(NavigationDrawerItemDefaults.ItemPadding)
                                .testTag("drawer_backup_item")
                        )

                        // Quick Toggles in Drawer (Screenshot 6: ملخص التسديد + الوضع الليلي)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = DiwaniSpacing.xxl, vertical = DiwaniSpacing.sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Summarize,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = tr("ملخص التسديد", "Payment summary"),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Switch(
                                checked = showPaymentSummary,
                                onCheckedChange = { checked ->
                                    viewModel.saveSetting("show_payment_summary", if (checked) "true" else "false")
                                },
                                modifier = Modifier.testTag("drawer_payment_summary_switch")
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = DiwaniSpacing.xxl, vertical = DiwaniSpacing.xs),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
                            ) {
                                Icon(
                                    imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = tr("الوضع الليلي", "Dark mode"),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Switch(
                                checked = isDarkTheme,
                                onCheckedChange = { checked ->
                                    viewModel.saveSetting("dark_mode", if (checked) "true" else "false")
                                }
                            )
                        }

                        if (pinEnabled) {
                            Spacer(Modifier.height(DiwaniSpacing.sm))
                            NavigationDrawerItem(
                                selected = false,
                                onClick = {
                                    scope.launch { drawerState.close() }
                                    viewModel.lockApp()
                                },
                                icon = { Icon(Icons.Default.Lock, contentDescription = null, tint = DiwaniRed) },
                                label = { Text(tr("قفل التطبيق", "Lock app"), color = DiwaniRed) },
                                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                            )
                        }

                        Spacer(Modifier.height(DiwaniSpacing.md))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = DiwaniSpacing.md),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = tr(
                                    "ديوني • الإصدار ${BuildConfig.VERSION_NAME}",
                                    "Diwani • v${BuildConfig.VERSION_NAME}"
                                ),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = tr("بياناتك تبقى على جهازك", "Your data stays on your device"),
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWideScreen = maxWidth >= 600.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        if (currentScreen != Screen.TRASH) {
                            TopAppBar(
                                navigationIcon = {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier
                                            .size(DiwaniSizes.touchTarget)
                                            .testTag("menu_drawer_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Menu,
                                            contentDescription = "فتح القائمة الجانبية"
                                        )
                                    }
                                },
                                title = {
                                    Column {
                                        Text(
                                            text = when (currentScreen) {
                                                Screen.DASHBOARD -> "ديوني"
                                                Screen.EXPENSES -> "المصاريف"
                                                Screen.REMINDERS -> "تذكيرات واتساب"
                                                Screen.PARTY_DETAILS -> activeParty?.name ?: "تفاصيل الحساب"
                                                Screen.CUSTOMER_PREVIEW -> "عرض ديوني"
                                                Screen.TRASH -> "سلة المحذوفات"
                                                Screen.TEAM -> "الفريق"
                                                Screen.ZAKAT -> "حاسبة الزكاة"
                                                Screen.SETTINGS -> "الإعدادات"
                                                Screen.BACKUP -> "النسخ الاحتياطي"
                                            },
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 20.sp,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                        if (currentScreen == Screen.DASHBOARD) {
                                            Text(
                                                text = "سجلّ الديون الذكي",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                                    titleContentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                actions = {
                                    IconButton(
                                        onClick = { viewModel.navigateTo(Screen.TRASH) },
                                        modifier = Modifier
                                            .size(DiwaniSizes.touchTarget)
                                            .testTag("topbar_trash_btn")
                                    ) {
                                        BadgedBox(
                                            badge = {
                                                if (trashCount > 0) {
                                                    Badge { Text("$trashCount") }
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "سلة المحذوفات",
                                                tint = if (trashCount > 0) DiwaniRed else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { viewModel.navigateTo(Screen.ZAKAT) },
                                        modifier = Modifier
                                            .size(DiwaniSizes.touchTarget)
                                            .testTag("zakat_nav_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Calculate,
                                            contentDescription = "الزكاة",
                                            tint = if (currentScreen == Screen.ZAKAT) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.navigateTo(Screen.SETTINGS) },
                                        modifier = Modifier
                                            .size(DiwaniSizes.touchTarget)
                                            .testTag("settings_nav_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Settings,
                                            contentDescription = "الإعدادات",
                                            tint = if (currentScreen == Screen.SETTINGS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            )
                        }
                    },
                    bottomBar = {
                        if (!isWideScreen && currentScreen != Screen.TRASH) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                NavigationBarItem(
                                    selected = currentScreen == Screen.DASHBOARD ||
                                        currentScreen == Screen.PARTY_DETAILS ||
                                        currentScreen == Screen.CUSTOMER_PREVIEW,
                                    onClick = { viewModel.navigateTo(Screen.DASHBOARD) },
                                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                                    label = { Text("الرئيسية", fontSize = 11.sp) }
                                )
                                NavigationBarItem(
                                    selected = currentScreen == Screen.EXPENSES,
                                    onClick = { viewModel.navigateTo(Screen.EXPENSES) },
                                    icon = { Icon(Icons.Default.AccountBalanceWallet, contentDescription = null) },
                                    label = { Text("المصاريف", fontSize = 11.sp) },
                                    modifier = Modifier.testTag("expenses_nav_btn")
                                )
                                NavigationBarItem(
                                    selected = currentScreen == Screen.TEAM,
                                    onClick = { viewModel.navigateTo(Screen.TEAM) },
                                    icon = { Icon(Icons.Default.Groups, contentDescription = null) },
                                    label = { Text("الفريق", fontSize = 11.sp) },
                                    modifier = Modifier.testTag("team_nav_btn")
                                )
                                NavigationBarItem(
                                    selected = currentScreen == Screen.SETTINGS,
                                    onClick = { viewModel.navigateTo(Screen.SETTINGS) },
                                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                    label = { Text("الإعدادات", fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (isWideScreen && currentScreen != Screen.TRASH) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                NavigationRailItem(
                                    selected = currentScreen == Screen.DASHBOARD ||
                                        currentScreen == Screen.PARTY_DETAILS ||
                                        currentScreen == Screen.CUSTOMER_PREVIEW,
                                    onClick = { viewModel.navigateTo(Screen.DASHBOARD) },
                                    icon = { Icon(Icons.Default.Home, contentDescription = "الرئيسية") },
                                    label = { Text("الرئيسية", fontSize = 11.sp) }
                                )
                                NavigationRailItem(
                                    selected = currentScreen == Screen.EXPENSES,
                                    onClick = { viewModel.navigateTo(Screen.EXPENSES) },
                                    icon = { Icon(Icons.Default.AccountBalanceWallet, contentDescription = "المصاريف") },
                                    label = { Text("المصاريف", fontSize = 11.sp) },
                                    modifier = Modifier.testTag("expenses_nav_btn")
                                )
                                NavigationRailItem(
                                    selected = currentScreen == Screen.TEAM,
                                    onClick = { viewModel.navigateTo(Screen.TEAM) },
                                    icon = { Icon(Icons.Default.Groups, contentDescription = "الفريق") },
                                    label = { Text("الفريق", fontSize = 11.sp) },
                                    modifier = Modifier.testTag("team_nav_btn")
                                )
                                NavigationRailItem(
                                    selected = currentScreen == Screen.ZAKAT,
                                    onClick = { viewModel.navigateTo(Screen.ZAKAT) },
                                    icon = { Icon(Icons.Default.Calculate, contentDescription = "الزكاة") },
                                    label = { Text("الزكاة", fontSize = 11.sp) }
                                )
                                NavigationRailItem(
                                    selected = currentScreen == Screen.SETTINGS,
                                    onClick = { viewModel.navigateTo(Screen.SETTINGS) },
                                    icon = { Icon(Icons.Default.Settings, contentDescription = "الإعدادات") },
                                    label = { Text("الإعدادات", fontSize = 11.sp) }
                                )
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            when (currentScreen) {
                                Screen.DASHBOARD -> {
                                    DashboardScreen(
                                        parties = parties,
                                        debts = debts,
                                        payments = payments,
                                        trashCount = trashCount,
                                        showPaymentSummary = showPaymentSummary,
                                        activeRecorderName = activeRecorderName,
                                        searchQuery = searchQuery,
                                        isDarkTheme = isDarkTheme,
                                        hasPinEnabled = pinEnabled,
                                        onToggleDarkTheme = {
                                            viewModel.saveSetting("dark_mode", if (isDarkTheme) "false" else "true")
                                        },
                                        onLockApp = { viewModel.lockApp() },
                                        onSearchQueryChange = { viewModel.setSearchQuery(it) },
                                        onAddPartyClick = { showAddPartyDialog = true },
                                        onAddDebtClick = {
                                            editingDebt = null
                                            preselectedDebtPartyId = null
                                            pendingVoiceResult = null
                                            showAddDebtDialog = true
                                        },
                                        onAddDebtForParty = { pid ->
                                            editingDebt = null
                                            preselectedDebtPartyId = pid
                                            pendingVoiceResult = null
                                            showAddDebtDialog = true
                                        },
                                        onShareCustomerLink = { pid ->
                                            viewModel.navigateTo(Screen.CUSTOMER_PREVIEW, pid)
                                        },
                                        onSoftDeleteParty = { target ->
                                            viewModel.softDeleteParty(target)
                                            scope.launch {
                                                val res = snackbarHostState.showSnackbar(
                                                    message = "تم نقل (${target.name}) إلى سلة المحذوفات",
                                                    actionLabel = "تراجع",
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (res == SnackbarResult.ActionPerformed) {
                                                    viewModel.restoreParty(target)
                                                }
                                            }
                                        },
                                        onOpenTrash = { viewModel.navigateTo(Screen.TRASH) },
                                        onScanInvoiceClick = {
                                            viewModel.clearScannedInvoice()
                                            showScanInvoiceDialog = true
                                        },
                                        onVoiceCommandParsed = { parsed ->
                                            editingDebt = null
                                            preselectedDebtPartyId = null
                                            pendingVoiceResult = parsed
                                            showAddDebtDialog = true
                                        },
                                        onPartyClick = { id ->
                                            viewModel.navigateTo(Screen.PARTY_DETAILS, id)
                                        },
                                        parseVoiceText = { viewModel.parseVoiceText(it) }
                                    )
                                }

                                Screen.REMINDERS -> {
                                    RemindersScreen(
                                        parties = parties,
                                        debts = debts,
                                        payments = payments,
                                        storeName = whatsappStoreName,
                                        template = whatsappTemplate,
                                        onBack = { viewModel.goBack() }
                                    )
                                }

                                Screen.EXPENSES -> {
                                    ExpensesScreen(
                                        expenses = expenses,
                                        categories = categories,
                                        onAddExpense = { amount, catId, note, date ->
                                            viewModel.addExpense(amount, catId, note, date)
                                        },
                                        onDeleteExpense = { viewModel.deleteExpense(it) },
                                        onAddCategory = { viewModel.addCategory(it) },
                                        onBack = { viewModel.goBack() }
                                    )
                                }

                                Screen.PARTY_DETAILS -> {
                                    val party = activeParty
                                    if (party != null) {
                                        val partyDebts = remember(debts, party.id) {
                                            debts.filter { it.partyId == party.id }
                                        }
                                        PartyDetailsScreen(
                                            party = party,
                                            partyDebts = partyDebts,
                                            allPayments = payments,
                                            defaultExchangeRate = defaultExchangeRate,
                                            isFridayBlocked = viewModel.isFridayBlocked(),
                                            calculateExchangeGainLoss = { d, ps ->
                                                viewModel.calculateExchangeGainLoss(d, ps)
                                            },
                                            onBack = { viewModel.goBack() },
                                            onAddDebtForParty = {
                                                editingDebt = null
                                                preselectedDebtPartyId = party.id
                                                pendingVoiceResult = null
                                                showAddDebtDialog = true
                                            },
                                            onEditDebt = { debt ->
                                                editingDebt = debt
                                                preselectedDebtPartyId = party.id
                                                pendingVoiceResult = null
                                                showAddDebtDialog = true
                                            },
                                            onOpenCustomerPreview = {
                                                viewModel.navigateTo(Screen.CUSTOMER_PREVIEW, party.id)
                                            },
                                            onExportPartyPdf = {
                                                viewModel.exportPartyStatementPdf(context, party) { file ->
                                                    PdfActions.sharePdf(context, file, "مشاركة كشف حساب ${party.name}")
                                                }
                                            },
                                            onPrintPartyPdf = {
                                                viewModel.exportPartyStatementPdf(context, party) { file ->
                                                    PdfActions.printPdf(context, file, "كشف حساب ${party.name}")
                                                }
                                            },
                                            onUpdateParty = { viewModel.updateParty(it) },
                                            onDeleteParty = { target ->
                                                viewModel.softDeleteParty(target)
                                                viewModel.goBack()
                                                scope.launch {
                                                    val res = snackbarHostState.showSnackbar(
                                                        message = "تم نقل (${target.name}) إلى سلة المحذوفات",
                                                        actionLabel = "تراجع",
                                                        duration = SnackbarDuration.Short
                                                    )
                                                    if (res == SnackbarResult.ActionPerformed) {
                                                        viewModel.restoreParty(target)
                                                    }
                                                }
                                            },
                                            onDeleteDebt = { debt ->
                                                viewModel.softDeleteDebt(debt)
                                                scope.launch {
                                                    val res = snackbarHostState.showSnackbar(
                                                        message = "تم نقل الدين إلى سلة المحذوفات",
                                                        actionLabel = "تراجع",
                                                        duration = SnackbarDuration.Short
                                                    )
                                                    if (res == SnackbarResult.ActionPerformed) {
                                                        viewModel.restoreDebt(debt)
                                                    }
                                                }
                                            },
                                            onRecordPayment = { debtId, amount, rate, debt, attachmentPath ->
                                                viewModel.recordPayment(debtId, amount, rate, debt, party.name, attachmentPath)
                                            },
                                            onDeletePayment = { viewModel.deletePayment(it) },
                                            onReturnCollateral = { viewModel.returnCollateral(it) },
                                            storeName = whatsappStoreName,
                                            whatsappTemplate = whatsappTemplate
                                        )
                                    }
                                }

                                Screen.CUSTOMER_PREVIEW -> {
                                    val party = activeParty
                                    if (party != null) {
                                        val partyDebts = remember(debts, party.id) {
                                            debts.filter { it.partyId == party.id }
                                        }
                                        CustomerPreviewScreen(
                                            party = party,
                                            partyDebts = partyDebts,
                                            allPayments = payments,
                                            storeName = whatsappStoreName,
                                            whatsappTemplate = whatsappTemplate,
                                            onExportPdf = {
                                                viewModel.exportPartyStatementPdf(context, party) { file ->
                                                    PdfActions.sharePdf(context, file, "مشاركة كشف ${party.name} PDF")
                                                }
                                            },
                                            onPrintPdf = {
                                                viewModel.exportPartyStatementPdf(context, party) { file ->
                                                    PdfActions.printPdf(context, file, "كشف حساب ${party.name}")
                                                }
                                            },
                                            onBack = { viewModel.goBack() }
                                        )
                                    }
                                }

                                Screen.TRASH -> {
                                    TrashScreen(
                                        deletedDebts = deletedDebts,
                                        deletedParties = deletedParties,
                                        allPartiesIncludingDeleted = parties + deletedParties,
                                        onRestoreDebt = { viewModel.restoreDebt(it) },
                                        onPermanentDeleteDebt = { viewModel.deleteDebt(it) },
                                        onRestoreParty = { viewModel.restoreParty(it) },
                                        onPermanentDeleteParty = { viewModel.deleteParty(it) },
                                        onRestoreAll = { viewModel.restoreAllTrash() },
                                        onEmptyTrash = { viewModel.emptyTrash() },
                                        onBack = { viewModel.goBack() }
                                    )
                                }

                                Screen.TEAM -> {
                                    TeamScreen(
                                        teamMembers = teamMembers,
                                        activeTeamMember = activeTeamMember,
                                        onAddMember = { name, email, role ->
                                            viewModel.addTeamMember(name, email, role)
                                        },
                                        onUpdateMember = { viewModel.updateTeamMember(it) },
                                        onDeleteMember = { viewModel.deleteTeamMember(it) },
                                        onSetActiveMember = { viewModel.setActiveTeamMember(it) },
                                        onBack = { viewModel.goBack() }
                                    )
                                }

                                Screen.ZAKAT -> {
                                    ZakatScreen(
                                        debts = debts,
                                        payments = payments,
                                        defaultGoldPricePerGramUsd = defaultGoldPrice,
                                        defaultExchangeRate = defaultExchangeRate,
                                        onBack = { viewModel.goBack() }
                                    )
                                }

                                Screen.SETTINGS -> {
                                    SettingsScreen(
                                        settingsMap = settingsMap,
                                        onSaveSetting = { k, v -> viewModel.saveSetting(k, v) },
                                        onLockAppNow = { viewModel.lockApp() },
                                        onBack = { viewModel.goBack() },
                                        onReplayOnboarding = { showOnboarding = true }
                                    )
                                }

                                Screen.BACKUP -> {
                                    BackupScreen(onBack = { viewModel.goBack() })
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showAddPartyDialog) {
            AddPartyDialog(
                onImportContacts = {
                    showAddPartyDialog = false
                    if (ContactImporter.hasPermission(context)) {
                        showImportContactsDialog = true
                    } else {
                        try {
                            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                        } catch (_: Exception) {
                            Toast.makeText(
                                context,
                                if (isArabic) "تعذر طلب إذن جهات الاتصال" else "Could not request contacts permission",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                },
                onDismiss = { showAddPartyDialog = false },
                onConfirm = { name, phone, currency, partyType ->
                    viewModel.addParty(name, phone, currency, partyType)
                    showAddPartyDialog = false
                }
            )
        }

        if (showImportContactsDialog) {
            ImportContactsDialog(
                onDismiss = { showImportContactsDialog = false },
                onImport = { contacts, onDone ->
                    viewModel.importContacts(contacts, onDone)
                }
            )
        }

        if (showAddDebtDialog) {
            AddDebtDialog(
                parties = parties,
                preselectedPartyId = preselectedDebtPartyId,
                initialDebt = editingDebt,
                defaultExchangeRate = defaultExchangeRate,
                initialVoiceResult = pendingVoiceResult,
                noFridayReminders = noFridayReminders,
                onDismiss = {
                    showAddDebtDialog = false
                    editingDebt = null
                    preselectedDebtPartyId = null
                    pendingVoiceResult = null
                },
                onAddDebt = { partyId, type, amount, currency, note, collateral, collateralType, rate, remDate, customDate, partyName, attachmentPath ->
                    val currentEditing = editingDebt
                    if (currentEditing != null) {
                        if (currentEditing.attachmentPath != attachmentPath) {
                            viewModel.removeAttachment(currentEditing.attachmentPath)
                        }
                        viewModel.updateDebt(
                            debt = currentEditing.copy(
                                partyId = partyId,
                                type = type,
                                amount = amount,
                                currency = currency,
                                note = note,
                                collateral = collateral,
                                collateralType = collateralType,
                                originalExchangeRate = rate,
                                reminderDate = remDate,
                                date = customDate ?: currentEditing.date,
                                attachmentPath = attachmentPath
                            ),
                            partyName = partyName
                        )
                    } else {
                        viewModel.addDebt(
                            partyId = partyId,
                            type = type,
                            amount = amount,
                            currency = currency,
                            note = note,
                            collateral = collateral,
                            collateralType = collateralType,
                            originalExchangeRate = rate,
                            reminderDate = remDate,
                            customDate = customDate,
                            partyName = partyName,
                            attachmentPath = attachmentPath
                        )
                    }
                    showAddDebtDialog = false
                    editingDebt = null
                    preselectedDebtPartyId = null
                    pendingVoiceResult = null
                }
            )
        }

        if (showScanInvoiceDialog) {
            ScanInvoiceDialog(
                parties = parties,
                isScanning = isScanningInvoice,
                scannedData = scannedInvoiceData,
                scanError = scanErrorMessage,
                scanProgress = scanProgress,
                defaultExchangeRate = defaultExchangeRate,
                onDismiss = {
                    showScanInvoiceDialog = false
                    viewModel.clearScannedInvoice()
                },
                onScanImage = { uri -> viewModel.scanInvoice(context, uri) {} },
                onSaveToExistingParty = { partyId, partyName, amount, currency, note, dateMillis, attachmentName ->
                    viewModel.addDebt(
                        partyId = partyId,
                        type = "credit",
                        amount = amount,
                        currency = currency,
                        note = note,
                        collateral = null,
                        collateralType = null,
                        originalExchangeRate = if (currency == "IQD") defaultExchangeRate else null,
                        reminderDate = null,
                        customDate = dateMillis,
                        partyName = partyName,
                        attachmentPath = attachmentName
                    )
                    showScanInvoiceDialog = false
                    viewModel.clearScannedInvoice()
                },
                onSaveAsNewParty = { name, amount, currency, note, dateMillis, attachmentName ->
                    viewModel.addPartyWithInitialDebt(
                        name = name,
                        phone = "",
                        preferredCurrency = currency,
                        initialDebtAmount = amount,
                        type = "credit",
                        note = note,
                        collateral = null,
                        collateralType = null,
                        originalExchangeRate = if (currency == "IQD") defaultExchangeRate else null,
                        customDate = dateMillis,
                        attachmentPath = attachmentName
                    )
                    showScanInvoiceDialog = false
                    viewModel.clearScannedInvoice()
                }
            )
        }

        whatsNewEntry?.let { entry ->
            WhatsNewDialog(entry = entry, onDismiss = { markVersionSeen() })
        }
        updateInfo?.let { info ->
            UpdateDialog(
                info = info,
                onDismiss = {
                    updateInfo = null
                    context.prefs().edit().remove("pending_version").apply()
                },
                onUpdate = {
                    ApkDownloader.download(context, info.apkUrl)
                    updateInfo = null
                    context.prefs().edit().remove("pending_version").apply()
                }
            )
        }
    }
    }
}

/** Update prompt shared by the notification, startup and the Settings check button. */
@Composable
fun UpdateDialog(info: UpdateInfo, onDismiss: () -> Unit, onUpdate: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("update_dialog"),
        title = { Text("تحديث جديد للإصدار ${info.version}", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(info.notes.ifBlank { "تحديث جديد متاح" }, fontSize = 14.sp)
            }
        },
        confirmButton = {
            Button(onClick = onUpdate, modifier = Modifier.heightIn(min = DiwaniSizes.touchTarget)) {
                Text("تحديث الآن")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = DiwaniSizes.touchTarget)) {
                Text("لاحقاً")
            }
        }
    )
}

/** First launch after an update: highlights of that version only (no internet needed). */
@Composable
private fun WhatsNewDialog(entry: ChangelogEntry, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("whats_new_dialog"),
        title = {
            Text("ما الجديد في الإصدار ${entry.version}", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DiwaniSpacing.md)
            ) {
                if (entry.added.isNotEmpty()) {
                    Text("إضافات", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    entry.added.forEach { Text("• $it", fontSize = 13.sp) }
                }
                if (entry.fixed.isNotEmpty()) {
                    Text("إصلاحات", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    entry.fixed.forEach { Text("• $it", fontSize = 13.sp) }
                }
                if (entry.improved.isNotEmpty()) {
                    Text("تحسينات", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    entry.improved.forEach { Text("• $it", fontSize = 13.sp) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("حسناً") }
        }
    )
}

private fun sharePdfFile(context: Context, file: File?, chooserTitle: String) {
    PdfActions.sharePdf(context, file, chooserTitle)
}
