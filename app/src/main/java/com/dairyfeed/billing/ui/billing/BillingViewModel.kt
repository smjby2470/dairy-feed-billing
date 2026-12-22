package com.dairyfeed.billing.ui.billing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dairyfeed.billing.data.local.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

data class DailyEntryRowItem(
    val customer: CustomerEntity,
    val effectiveRate: Double?,
    val yesterdayQty: Double?,
    val existingShiftBill: BillEntity?
)

data class BillingHubUiState(
    val mode: SaleMode = SaleMode.FEED,
    val centralRate: Double? = null,
    val activeCustomers: List<CustomerEntity> = emptyList(),
    val todaySales: Double = 0.0,
    val todayBillsCount: Int = 0,
    val todayCashReceived: Double = 0.0,
    val todayUpiReceived: Double = 0.0,
    val totalPending: Double = 0.0,
    val recentBills: List<BillEntity> = emptyList(),
    val recentPayments: List<StandalonePaymentEntity> = emptyList(),
    val changeLogs: List<BillChangeLogEntity> = emptyList(),
    val dailyDateKey: String = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date()),
    val dailyShift: ShiftType = if (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 12) ShiftType.MORNING else ShiftType.EVENING,
    val dailyRows: List<DailyEntryRowItem> = emptyList(),
    val lastSavedBillId: Long? = null,
    val lastSavedPaymentInfo: Triple<Long, Long, SaleMode>? = null,
    val message: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class BillingViewModel(private val customerRateDao: CustomerRateDao, private val billingDao: BillingDao) : ViewModel() {
    private val dateKeyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH)
    private val _mode = MutableStateFlow(SaleMode.FEED)
    private val _dailyDateKey = MutableStateFlow(dateKeyFmt.format(Date()))
    private val _dailyShift = MutableStateFlow(if (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 12) ShiftType.MORNING else ShiftType.EVENING)
    private val _message = MutableStateFlow<String?>(null)
    private val _lastSavedBillId = MutableStateFlow<Long?>(null)
    private val _lastSavedPayment = MutableStateFlow<Triple<Long, Long, SaleMode>?>(null)
    private val todayKey = dateKeyFmt.format(Date())

    private val customersFlow = customerRateDao.observeCustomers("", includeInactive = false)
    private val centralRateFlow = _mode.flatMapLatest { customerRateDao.observeCentralRate(it) }
    private val recentBillsFlow = _mode.flatMapLatest { billingDao.observeRecentBills(it) }
    private val recentPaymentsFlow = _mode.flatMapLatest { billingDao.observeRecentPayments(it) }
    private val changeLogsFlow = _mode.flatMapLatest { billingDao.observeChangeLogs(it) }
    private val todayBillSummaryFlow = _mode.flatMapLatest { billingDao.observeDailyBillSummary(it, todayKey) }
    private val todayCashDirectFlow = _mode.flatMapLatest { billingDao.observeDailyStandaloneByMethod(it, todayKey, PaymentMethod.CASH) }
    private val todayUpiDirectFlow = _mode.flatMapLatest { billingDao.observeDailyStandaloneByMethod(it, todayKey, PaymentMethod.UPI) }
    private val totalPendingFlow = _mode.flatMapLatest { billingDao.observeTotalPending(it == SaleMode.FEED) }

    private val dailyRowsFlow = combine(_mode, _dailyDateKey, _dailyShift, customersFlow, centralRateFlow) { mode, dateKey, shift, customers, central ->
        Tuple5(mode, dateKey, shift, customers, central?.ratePerUnit)
    }.flatMapLatest { (mode, dateKey, shift, customers, centralRate) ->
        combine(billingDao.observeLatestBillPerCustomer(mode), billingDao.observeBillsForDateAndShift(mode, dateKey, shift)) { latestBills, existingShiftBills ->
            val latestByCustomer = latestBills.associateBy { it.customerId }
            val shiftByCustomer = existingShiftBills.associateBy { it.customerId }
            customers.map { c ->
                val personal = if (mode == SaleMode.FEED) c.personalFeedRate else c.personalMilkRate
                DailyEntryRowItem(c, personal ?: centralRate, latestByCustomer[c.id]?.quantity, shiftByCustomer[c.id])
            }
        }
    }

    val uiState: StateFlow<BillingHubUiState> = combine<Any?, BillingHubUiState>(
        _mode, centralRateFlow, customersFlow, todayBillSummaryFlow, todayCashDirectFlow,
        todayUpiDirectFlow, totalPendingFlow, recentBillsFlow, recentPaymentsFlow, changeLogsFlow,
        _dailyDateKey, _dailyShift, dailyRowsFlow, _lastSavedBillId, _lastSavedPayment, _message
    ) { arr ->
        val billSummary = arr[3] as DailySummaryTuple
        @Suppress("UNCHECKED_CAST")
        BillingHubUiState(
            mode = arr[0] as SaleMode,
            centralRate = (arr[1] as CentralRateEntity?)?.ratePerUnit,
            activeCustomers = arr[2] as List<CustomerEntity>,
            todaySales = billSummary.totalSales,
            todayBillsCount = billSummary.billCount,
            todayCashReceived = billSummary.cashFromBills + (arr[4] as Double),
            todayUpiReceived = billSummary.upiFromBills + (arr[5] as Double),
            totalPending = arr[6] as Double,
            recentBills = arr[7] as List<BillEntity>,
            recentPayments = arr[8] as List<StandalonePaymentEntity>,
            changeLogs = arr[9] as List<BillChangeLogEntity>,
            dailyDateKey = arr[10] as String,
            dailyShift = arr[11] as ShiftType,
            dailyRows = arr[12] as List<DailyEntryRowItem>,
            lastSavedBillId = arr[13] as Long?,
            lastSavedPaymentInfo = arr[14] as Triple<Long, Long, SaleMode>?,
            message = arr[15] as String?
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BillingHubUiState())

    fun setMode(mode: SaleMode) { _mode.value = mode }
    fun setDailyDateKey(dateKey: String) { _dailyDateKey.value = dateKey }
    fun setDailyShift(shift: ShiftType) { _dailyShift.value = shift }
    fun clearMessage() { _message.value = null }

    suspend fun getYesterdayQty(customerId: Long): Double? = billingDao.getLastBillForCustomer(customerId, _mode.value)?.quantity

    fun saveBill(
        customer: CustomerEntity, quantity: Double, bagWeightsCsv: String?, rateApplied: Double,
        paidAmount: Double, paymentMethod: PaymentMethod, billTimestamp: Long, shift: ShiftType, onSaved: (Long) -> Unit = {}
    ) {
        if (quantity <= 0 || rateApplied <= 0) { _message.value = "Enter valid quantity & rate"; return }
        viewModelScope.launch {
            val prevBal = if (_mode.value == SaleMode.FEED) customer.feedBalance else customer.milkBalance
            val billId = billingDao.saveNewBill(
                BillEntity(
                    mode = _mode.value, customerId = customer.id, customerNameSnapshot = customer.name,
                    customerVillageSnapshot = customer.village, billTimestamp = billTimestamp,
                    billDateKey = dateKeyFmt.format(Date(billTimestamp)), shift = shift,
                    quantity = quantity, bagWeightsCsv = bagWeightsCsv, rateApplied = rateApplied,
                    totalAmount = quantity * rateApplied, paidAmount = paidAmount,
                    paymentMethod = paymentMethod, previousBalanceSnapshot = prevBal
                )
            )
            _lastSavedBillId.value = billId
            onSaved(billId)
        }
    }

    fun undoLastBill() {
        val id = _lastSavedBillId.value ?: return
        viewModelScope.launch { billingDao.undoNewBill(id); _lastSavedBillId.value = null; _message.value = "Bill undone" }
    }

    fun editBill(bill: BillEntity, newQty: Double, newBagWeightsCsv: String?, newPaid: Double, newMethod: PaymentMethod, newTimestamp: Long, newShift: ShiftType) {
        if (newQty <= 0) return
        viewModelScope.launch {
            billingDao.editBillWithAudit(bill.id, newQty, newBagWeightsCsv, bill.rateApplied, newPaid, newMethod, newTimestamp, dateKeyFmt.format(Date(newTimestamp)), newShift)
            _message.value = "Bill updated & logged"
        }
    }

    fun cancelBill(billId: Long, reason: String?) {
        viewModelScope.launch { billingDao.cancelBillWithAudit(billId, reason); _message.value = "Bill cancelled" }
    }

    fun saveStandalonePayment(customer: CustomerEntity, amount: Double, method: PaymentMethod, timestamp: Long, note: String?) {
        if (amount <= 0) return
        viewModelScope.launch {
            val mode = _mode.value
            val id = billingDao.saveStandalonePayment(
                StandalonePaymentEntity(mode = mode, customerId = customer.id, customerNameSnapshot = customer.name, paymentTimestamp = timestamp, paymentDateKey = dateKeyFmt.format(Date(timestamp)), amount = amount, paymentMethod = method, note = note?.ifBlank { null })
            )
            _lastSavedPayment.value = Triple(id, customer.id, mode)
            _message.value = "Payment saved"
        }
    }

    private data class Tuple5<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
    companion object {
        fun factory(customerRateDao: CustomerRateDao, billingDao: BillingDao): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = BillingViewModel(customerRateDao, billingDao) as T
        }
    }
}