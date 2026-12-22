package com.dairyfeed.billing

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dairyfeed.billing.backup.DailyDriveBackupWorker
import com.dairyfeed.billing.backup.DriveBackupManager
import com.dairyfeed.billing.data.local.*
import com.dairyfeed.billing.security.PinLockManager
import com.dairyfeed.billing.security.PinLockScreen
import com.dairyfeed.billing.ui.billing.*
import com.dairyfeed.billing.ui.customers.CustomersAndRatesScreen
import com.dairyfeed.billing.ui.customers.CustomersAndRatesViewModel
import com.dairyfeed.billing.ui.distributor.DistributorHubScreen
import com.dairyfeed.billing.ui.distributor.DistributorStockViewModel
import com.dairyfeed.billing.ui.expenses.ExpensesAndProfitScreen
import com.dairyfeed.billing.ui.expenses.ExpensesProfitViewModel
import com.dairyfeed.billing.ui.i18n.AppLanguage
import com.dairyfeed.billing.ui.i18n.getStrings
import com.dairyfeed.billing.ui.reports.ReportsAndRemindersScreen
import com.dairyfeed.billing.ui.reports.ReportsAndRemindersViewModel
import com.dairyfeed.billing.ui.screens.SalesHomeDashboard
import com.dairyfeed.billing.ui.screens.TopSectionSwitch
import com.dairyfeed.billing.ui.settings.SettingsScreen
import com.dairyfeed.billing.ui.theme.AppSection
import com.dairyfeed.billing.ui.theme.DairyBillingTheme

private enum class BottomTab { HOME, PARTIES, REPORTS, SETTINGS }
private enum class SubScreen { NONE, NEW_BILL, DAILY_ENTRY, EXPENSES_PROFIT }

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DailyDriveBackupWorker.scheduleDaily(this)

        setContent {
            val context = LocalContext.current
            val db = remember { AppDatabase.getInstance(context) }
            val prefs = remember { context.getSharedPreferences("app_prefs", MODE_PRIVATE) }
            val pinManager = remember { PinLockManager(context) }

            var isUnlocked by remember { mutableStateOf(!pinManager.isPinEnabled()) }
            var currentSection by remember { mutableStateOf(AppSection.FEED_SALE) }
            var currentTab by remember { mutableStateOf(BottomTab.HOME) }
            var subScreen by remember { mutableStateOf(SubScreen.NONE) }
            var language by remember { mutableStateOf(if (prefs.getString("lang", "EN") == "HI") AppLanguage.HI else AppLanguage.EN) }
            var isDarkMode by remember { mutableStateOf(prefs.getBoolean("dark_mode", false)) }
            var shopName by remember { mutableStateOf(prefs.getString("shop_name", "My Dairy & Feed") ?: "My Dairy & Feed") }

            val customerVm: CustomersAndRatesViewModel = viewModel(factory = CustomersAndRatesViewModel.factory(db.customerRateDao()))
            val billingVm: BillingViewModel = viewModel(factory = BillingViewModel.factory(db.customerRateDao(), db.billingDao()))
            val distVm: DistributorStockViewModel = viewModel(factory = DistributorStockViewModel.factory(db.distributorStockDao()))
            val expVm: ExpensesProfitViewModel = viewModel(factory = ExpensesProfitViewModel.factory(db.expenseProfitDao()))
            val reportsVm: ReportsAndRemindersViewModel = viewModel(factory = ReportsAndRemindersViewModel.factory(db.reportsDao(), db.customerRateDao(), db.distributorStockDao(), db.expenseProfitDao()))

            LaunchedEffect(currentSection) {
                reportsVm.setSection(currentSection)
                if (currentSection == AppSection.FEED_SALE) {
                    customerVm.setMode(SaleMode.FEED); billingVm.setMode(SaleMode.FEED); expVm.setMode(SaleMode.FEED)
                } else if (currentSection == AppSection.MILK_SALE) {
                    customerVm.setMode(SaleMode.MILK); billingVm.setMode(SaleMode.MILK); expVm.setMode(SaleMode.MILK)
                }
            }

            val strings = remember(language) { getStrings(language) }
            val isHi = language == AppLanguage.HI

            DairyBillingTheme(section = currentSection, darkTheme = isDarkMode) {
                if (!isUnlocked) {
                    PinLockScreen(isHi, { pinManager.verifyPin(it) }, { isUnlocked = true })
                } else {
                    val custState by customerVm.uiState.collectAsState()
                    val billState by billingVm.uiState.collectAsState()
                    val distState by distVm.uiState.collectAsState()
                    val expState by expVm.uiState.collectAsState()
                    val repState by reportsVm.uiState.collectAsState()
                    var showAddPaymentDialog by remember { mutableStateOf(false) }
                    var editingBill by remember { mutableStateOf<BillEntity?>(null) }

                    when (subScreen) {
                        SubScreen.DAILY_ENTRY -> DailyEntryScreen(
                            uiState = billState, isHi = isHi, onBack = { subScreen = SubScreen.NONE },
                            onDateChange = { billingVm.setDailyDateKey(it) }, onShiftChange = { billingVm.setDailyShift(it) },
                            onSaveRow = { cust, qty, rate, paid, method, ts, shift -> billingVm.saveBill(cust, qty, null, rate, paid, method, ts, shift) }
                        )
                        SubScreen.EXPENSES_PROFIT -> Column(Modifier.fillMaxSize()) {
                            TopAppBar(
                                title = { Text(if (isHi) "खर्च और लाभ" else "Expenses & Profit") },
                                navigationIcon = { IconButton(onClick = { subScreen = SubScreen.NONE }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) } }
                            )
                            ExpensesAndProfitScreen(
                                uiState = expState, isHi = isHi, onPeriodChange = { expVm.setPeriod(it) }, onShiftPeriod = { expVm.shiftPeriod(it) },
                                onAddExpense = { c, a, n, ts -> expVm.addExpense(c, a, n, ts) }, onDeleteExpense = { expVm.deleteExpense(it) },
                                onUndoDelete = { expVm.undoDeleteExpense() }, onClearMessage = { expVm.clearMessage() }
                            )
                        }
                        SubScreen.NEW_BILL -> LiveBillingScreen(
                            section = currentSection, customers = billState.activeCustomers, centralRate = billState.centralRate,
                            shopName = shopName, strings = strings, isHi = isHi,
                            onGetYesterdayQty = { cid -> billingVm.getYesterdayQty(cid) },
                            onSaveBill = { cust, qty, bagCsv, rate, paid, method, ts, shift, onSavedId -> billingVm.saveBill(cust, qty, bagCsv, rate, paid, method, ts, shift, onSavedId) },
                            onUndoBill = { billingVm.undoLastBill() }, onBack = { subScreen = SubScreen.NONE }
                        )
                        SubScreen.NONE -> Scaffold(
                            containerColor = MaterialTheme.colorScheme.background,
                            topBar = {
                                Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
                                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) { TopSectionSwitch(currentSection, { currentSection = it }, strings) }
                                }
                            },
                            bottomBar = {
                                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                                    NavigationBarItem(selected = currentTab == BottomTab.HOME, onClick = { currentTab = BottomTab.HOME }, icon = { Icon(Icons.Rounded.Home, null) }, label = { Text(strings.home, maxLines = 1) })
                                    NavigationBarItem(selected = currentTab == BottomTab.PARTIES, onClick = { currentTab = BottomTab.PARTIES }, icon = { Icon(Icons.Rounded.People, null) }, label = { Text(if (currentSection == AppSection.DISTRIBUTOR_STOCK) strings.distributors else strings.customers, maxLines = 1) })
                                    NavigationBarItem(selected = currentTab == BottomTab.REPORTS, onClick = { currentTab = BottomTab.REPORTS }, icon = { Icon(Icons.Rounded.BarChart, null) }, label = { Text(strings.reports, maxLines = 1) })
                                    NavigationBarItem(selected = currentTab == BottomTab.SETTINGS, onClick = { currentTab = BottomTab.SETTINGS }, icon = { Icon(Icons.Rounded.Settings, null) }, label = { Text(strings.settings, maxLines = 1) })
                                }
                            }
                        ) { padding ->
                            Box(Modifier.padding(padding)) {
                                AnimatedContent(targetState = currentTab, label = "tab") { tab ->
                                    when (tab) {
                                        BottomTab.HOME -> if (currentSection == AppSection.DISTRIBUTOR_STOCK) {
                                            DistributorHubScreen(
                                                uiState = distState, isHi = isHi, onSearchChange = { distVm.setSearch(it) },
                                                onSaveDistributor = { id, n, p, a, bal -> distVm.saveDistributor(id, n, p, a, bal) },
                                                onSaveFeedPurchase = { d, t, u, q, pr, pd, m, ts -> distVm.saveFeedPurchase(d, t, u, q, pr, pd, m, ts) },
                                                onSaveMilkPurchase = { d, l, r, pd, m, ts -> distVm.saveMilkPurchase(d, l, r, pd, m, ts) },
                                                onEditPurchase = { old, t, q, pr, pd, m, ts -> distVm.editPurchase(old, t, q, pr, pd, m, ts) },
                                                onCancelPurchase = { id, r -> distVm.cancelPurchase(id, r) },
                                                onPayDistributor = { d, a, m, ts, n -> distVm.payDistributor(d, a, m, ts, n) },
                                                onRecordWastage = { m, q, r, ts -> distVm.recordWastage(m, q, r, ts) },
                                                onUpdateThreshold = { m, t -> distVm.updateLowStockThreshold(m, t) }, onClearMessage = { distVm.clearMessage() }
                                            )
                                        } else {
                                            SalesHomeDashboard(
                                                section = currentSection, billState = billState, distState = distState,
                                                backupFailed = DriveBackupManager(context).getStatusInfo().lastBackupFailed,
                                                strings = strings, isHi = isHi,
                                                onNewBill = { subScreen = SubScreen.NEW_BILL }, onDailyEntry = { subScreen = SubScreen.DAILY_ENTRY },
                                                onAddPayment = { showAddPaymentDialog = true }, onAddCustomer = { currentTab = BottomTab.PARTIES },
                                                onExpensesProfit = { subScreen = SubScreen.EXPENSES_PROFIT },
                                                onGoToPurchase = { currentSection = AppSection.DISTRIBUTOR_STOCK },
                                                onGoToBackup = { currentTab = BottomTab.SETTINGS }, onClickBill = { editingBill = it }
                                            )
                                        }
                                        BottomTab.PARTIES -> if (currentSection == AppSection.DISTRIBUTOR_STOCK) {
                                            DistributorHubScreen(
                                                uiState = distState, isHi = isHi, onSearchChange = { distVm.setSearch(it) },
                                                onSaveDistributor = { id, n, p, a, bal -> distVm.saveDistributor(id, n, p, a, bal) },
                                                onSaveFeedPurchase = { d, t, u, q, pr, pd, m, ts -> distVm.saveFeedPurchase(d, t, u, q, pr, pd, m, ts) },
                                                onSaveMilkPurchase = { d, l, r, pd, m, ts -> distVm.saveMilkPurchase(d, l, r, pd, m, ts) },
                                                onEditPurchase = { old, t, q, pr, pd, m, ts -> distVm.editPurchase(old, t, q, pr, pd, m, ts) },
                                                onCancelPurchase = { id, r -> distVm.cancelPurchase(id, r) },
                                                onPayDistributor = { d, a, m, ts, n -> distVm.payDistributor(d, a, m, ts, n) },
                                                onRecordWastage = { m, q, r, ts -> distVm.recordWastage(m, q, r, ts) },
                                                onUpdateThreshold = { m, t -> distVm.updateLowStockThreshold(m, t) }, onClearMessage = { distVm.clearMessage() }
                                            )
                                        } else {
                                            CustomersAndRatesScreen(
                                                uiState = custState, language = language, onSearchChange = { customerVm.setSearchQuery(it) },
                                                onToggleShowInactive = { customerVm.toggleShowInactive() }, onUpdateCentralRate = { customerVm.updateCentralRate(it) },
                                                onSetPersonalRate = { id, r -> customerVm.setPersonalRate(id, r) }, onRemovePersonalRate = { customerVm.removePersonalRate(it) },
                                                onSaveCustomer = { id, n, p, v, fb, mb, pf, pm -> customerVm.saveCustomer(id, n, p, v, fb, mb, pf, pm) },
                                                onSetCustomerActive = { id, a -> customerVm.setCustomerActive(id, a) }, onClearMessage = { customerVm.clearMessage() }
                                            )
                                        }
                                        BottomTab.REPORTS -> ReportsAndRemindersScreen(
                                            uiState = repState, shopName = shopName, isHi = isHi,
                                            onToggleMonthly = { reportsVm.setMonthly(it) }, onShiftPeriod = { reportsVm.shiftPeriod(it) },
                                            onLoadCustomerStatement = { c, s, e -> reportsVm.loadCustomerStatement(c, s, e) },
                                            onLoadDistributorStatement = { d, s, e -> reportsVm.loadDistributorStatement(d, s, e) }
                                        )
                                        BottomTab.SETTINGS -> SettingsScreen(
                                            shopName = shopName, onShopNameChange = { shopName = it; prefs.edit().putString("shop_name", it).apply() },
                                            language = language, onLanguageChange = { language = it; prefs.edit().putString("lang", it.name).apply() },
                                            isDarkMode = isDarkMode, onDarkModeChange = { isDarkMode = it; prefs.edit().putBoolean("dark_mode", it).apply() }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (showAddPaymentDialog) {
                        AddPaymentDialog(if (currentSection == AppSection.MILK_SALE) SaleMode.MILK else SaleMode.FEED, billState.activeCustomers, isHi, { showAddPaymentDialog = false }) { cust, amt, m, ts, note ->
                            billingVm.saveStandalonePayment(cust, amt, m, ts, note)
                        }
                    }
                    editingBill?.let { b ->
                        EditOrCancelBillDialog(b, isHi, { editingBill = null }, { q, csv, paid, m, ts, sh -> billingVm.editBill(b, q, csv, paid, m, ts, sh) }) { reason -> billingVm.cancelBill(b.id, reason) }
                    }
                }
            }
        }
    }
}