package com.dairyfeed.billing.ui.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dairyfeed.billing.data.local.*
import com.dairyfeed.billing.domain.ProfitCalculator
import com.dairyfeed.billing.ui.theme.AppSection
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

data class StatementRow(val timestamp: Long, val title: String, val subtitle: String, val debitAmount: Double, val creditAmount: Double, val runningBalance: Double)
data class PartyStatementResult(val partyName: String, val startDateKey: String, val endDateKey: String, val openingBalance: Double, val totalBilledOrPurchased: Double, val totalPaid: Double, val closingBalance: Double, val rows: List<StatementRow>)
data class PeriodReportSummary(val label: String, val totalQty: Double, val totalSales: Double, val cashReceived: Double, val upiReceived: Double, val totalReceived: Double, val totalExpenses: Double, val netProfit: Double)

data class ReportsUiState(
    val section: AppSection = AppSection.FEED_SALE, val isMonthly: Boolean = false,
    val summary: PeriodReportSummary? = null, val pendingCustomers: List<CustomerEntity> = emptyList(),
    val payableDistributors: List<DistributorEntity> = emptyList(), val customers: List<CustomerEntity> = emptyList(),
    val distributors: List<DistributorEntity> = emptyList(), val activeStatement: PartyStatementResult? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class ReportsAndRemindersViewModel(
    private val reportsDao: ReportsDao, private val customerRateDao: CustomerRateDao,
    private val distributorStockDao: DistributorStockDao, private val expenseProfitDao: ExpenseProfitDao
) : ViewModel() {
    private val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH)
    private val dayFmt = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH)
    private val monthFmt = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH)
    private val _section = MutableStateFlow(AppSection.FEED_SALE)
    private val _isMonthly = MutableStateFlow(false)
    private val _anchorMillis = MutableStateFlow(System.currentTimeMillis())
    private val _summary = MutableStateFlow<PeriodReportSummary?>(null)
    private val _statement = MutableStateFlow<PartyStatementResult?>(null)

    private val pendingCustomersFlow = _section.flatMapLatest { sec -> reportsDao.observePendingCustomers(isFeed = sec == AppSection.FEED_SALE) }

    val uiState: StateFlow<ReportsUiState> = combine<Any?, ReportsUiState>(
        _section, _isMonthly, _summary, pendingCustomersFlow, distributorStockDao.observePayableDistributors(),
        customerRateDao.observeCustomers("", includeInactive = true), distributorStockDao.observeDistributors(""), _statement
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        ReportsUiState(
            section = arr[0] as AppSection, isMonthly = arr[1] as Boolean, summary = arr[2] as PeriodReportSummary?,
            pendingCustomers = arr[3] as List<CustomerEntity>, payableDistributors = arr[4] as List<DistributorEntity>,
            customers = arr[5] as List<CustomerEntity>, distributors = arr[6] as List<DistributorEntity>,
            activeStatement = arr[7] as PartyStatementResult?
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReportsUiState())

    init { refreshSummary() }
    fun setSection(section: AppSection) { _section.value = section; _statement.value = null; refreshSummary() }
    fun setMonthly(monthly: Boolean) { _isMonthly.value = monthly; refreshSummary() }
    fun shiftPeriod(delta: Int) {
        val cal = Calendar.getInstance().apply { timeInMillis = _anchorMillis.value }
        if (_isMonthly.value) cal.add(Calendar.MONTH, delta) else cal.add(Calendar.DAY_OF_MONTH, delta)
        _anchorMillis.value = cal.timeInMillis; refreshSummary()
    }

    fun refreshSummary() {
        val sec = _section.value; if (sec == AppSection.DISTRIBUTOR_STOCK) return
        val mode = if (sec == AppSection.FEED_SALE) SaleMode.FEED else SaleMode.MILK
        viewModelScope.launch {
            val cal = Calendar.getInstance().apply { timeInMillis = _anchorMillis.value }
            val (label, startKey, endKey) = if (!_isMonthly.value) {
                val k = keyFmt.format(cal.time); Triple(dayFmt.format(cal.time), k, k)
            } else {
                cal.set(Calendar.DAY_OF_MONTH, 1); val s = keyFmt.format(cal.time)
                cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH)); val e = keyFmt.format(cal.time)
                Triple(monthFmt.format(cal.time), s, e)
            }
            val billTotals = reportsDao.getPeriodBillTotals(mode, startKey, endKey)
            val cashDirect = reportsDao.getPeriodStandaloneByMethod(mode, PaymentMethod.CASH, startKey, endKey)
            val upiDirect = reportsDao.getPeriodStandaloneByMethod(mode, PaymentMethod.UPI, startKey, endKey)
            val wasted = expenseProfitDao.observePeriodWastedQty(mode, startKey, endKey).first()
            val priorSold = expenseProfitDao.observePriorSoldQty(mode, startKey).first()
            val priorWasted = expenseProfitDao.observePriorWastedQty(mode, startKey).first()
            val purchases = expenseProfitDao.observePurchasesUpToOldestFirst(mode, endKey).first()
            val expenses = expenseProfitDao.observeExpensesInRange(mode, startKey, endKey).first()
            val profit = ProfitCalculator.compute(billTotals.totalSales, billTotals.totalQuantity, wasted, priorSold, priorWasted, purchases, expenses)
            val cashTotal = billTotals.cashFromBills + cashDirect
            val upiTotal = billTotals.upiFromBills + upiDirect
            _summary.value = PeriodReportSummary(label, billTotals.totalQuantity, billTotals.totalSales, cashTotal, upiTotal, cashTotal + upiTotal, profit.totalExpenses, profit.netProfit)
        }
    }

    fun loadCustomerStatement(customer: CustomerEntity, startMillis: Long, endMillis: Long) {
        val mode = if (_section.value == AppSection.MILK_SALE) SaleMode.MILK else SaleMode.FEED
        val startKey = keyFmt.format(Date(startMillis)); val endKey = keyFmt.format(Date(endMillis))
        val unit = if (mode == SaleMode.FEED) "kg" else "L"
        viewModelScope.launch {
            val baseOpening = if (mode == SaleMode.FEED) customer.feedOpeningBalance else customer.milkOpeningBalance
            val openingAtStart = baseOpening + reportsDao.getCustomerNetBillsBefore(customer.id, mode, startKey) - reportsDao.getCustomerDirectPaidBefore(customer.id, mode, startKey)
            val bills = reportsDao.getCustomerBillsInRange(customer.id, mode, startKey, endKey)
            val payments = reportsDao.getCustomerPaymentsInRange(customer.id, mode, startKey, endKey)
            data class RawTx(val ts: Long, val title: String, val sub: String, val debit: Double, val credit: Double)
            val combined = buildList {
                bills.forEach { b -> add(RawTx(b.billTimestamp, "Bill: ${b.quantity} $unit @ ₹${b.rateApplied}", "${b.shift.name} • Paid ₹${b.paidAmount}", b.totalAmount, b.paidAmount)) }
                payments.forEach { p -> add(RawTx(p.paymentTimestamp, "Payment (${p.paymentMethod})", p.note ?: "Direct", 0.0, p.amount)) }
            }.sortedBy { it.ts }
            var running = openingAtStart
            val rows = combined.map { tx -> running = running + tx.debit - tx.credit; StatementRow(tx.ts, tx.title, tx.sub, tx.debit, tx.credit, running) }
            _statement.value = PartyStatementResult("${customer.name} (${customer.village})", startKey, endKey, openingAtStart, combined.sumOf { it.debit }, combined.sumOf { it.credit }, running, rows)
        }
    }

    fun loadDistributorStatement(distributor: DistributorEntity, startMillis: Long, endMillis: Long) {
        val startKey = keyFmt.format(Date(startMillis)); val endKey = keyFmt.format(Date(endMillis))
        viewModelScope.launch {
            val openingAtStart = distributor.openingBalance + reportsDao.getDistributorNetPurchasesBefore(distributor.id, startKey) - reportsDao.getDistributorDirectPaidBefore(distributor.id, startKey)
            val purchases = reportsDao.getDistributorPurchasesInRange(distributor.id, startKey, endKey)
            val payments = reportsDao.getDistributorPaymentsInRange(distributor.id, startKey, endKey)
            data class RawTx(val ts: Long, val title: String, val sub: String, val debit: Double, val credit: Double)
            val combined = buildList {
                purchases.forEach { p ->
                    val desc = if (p.mode == SaleMode.FEED) "${p.feedType}: ${p.quantityMan} man (${p.quantityUnits} kg)" else "Milk: ${p.quantityUnits} L @ ₹${p.costPerUnit}/L"
                    add(RawTx(p.purchaseTimestamp, desc, "Paid ₹${p.paidAmount}", p.totalAmount, p.paidAmount))
                }
                payments.forEach { p -> add(RawTx(p.paymentTimestamp, "Payment (${p.paymentMethod})", p.note ?: "Direct", 0.0, p.amount)) }
            }.sortedBy { it.ts }
            var running = openingAtStart
            val rows = combined.map { tx -> running = running + tx.debit - tx.credit; StatementRow(tx.ts, tx.title, tx.sub, tx.debit, tx.credit, running) }
            _statement.value = PartyStatementResult(distributor.name, startKey, endKey, openingAtStart, combined.sumOf { it.debit }, combined.sumOf { it.credit }, running, rows)
        }
    }

    companion object {
        fun factory(r: ReportsDao, c: CustomerRateDao, d: DistributorStockDao, e: ExpenseProfitDao): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ReportsAndRemindersViewModel(r, c, d, e) as T
        }
    }
}