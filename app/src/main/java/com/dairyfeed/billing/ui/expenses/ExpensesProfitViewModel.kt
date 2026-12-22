package com.dairyfeed.billing.ui.expenses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dairyfeed.billing.data.local.*
import com.dairyfeed.billing.domain.ProfitBreakdown
import com.dairyfeed.billing.domain.ProfitCalculator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

enum class ProfitPeriod { DAILY, MONTHLY }

data class ExpensesProfitUiState(
    val mode: SaleMode = SaleMode.FEED, val period: ProfitPeriod = ProfitPeriod.DAILY,
    val periodLabel: String = "", val startDateKey: String = "", val endDateKey: String = "",
    val breakdown: ProfitBreakdown = ProfitBreakdown(), val expenses: List<ExpenseEntity> = emptyList(),
    val lastDeletedExpenseId: Long? = null, val message: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class ExpensesProfitViewModel(private val dao: ExpenseProfitDao) : ViewModel() {
    private val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH)
    private val dayLabelFmt = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH)
    private val monthLabelFmt = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH)
    private val _mode = MutableStateFlow(SaleMode.FEED)
    private val _period = MutableStateFlow(ProfitPeriod.DAILY)
    private val _anchorMillis = MutableStateFlow(System.currentTimeMillis())
    private val _lastDeletedId = MutableStateFlow<Long?>(null)
    private val _message = MutableStateFlow<String?>(null)

    private val periodBoundsFlow = combine(_period, _anchorMillis) { period, anchor -> computeBounds(period, anchor) }

    val uiState: StateFlow<ExpensesProfitUiState> = combine(_mode, periodBoundsFlow) { m, b -> m to b }.flatMapLatest { (mode, bounds) ->
        val (period, label, startKey, endKey) = bounds
        val firstBatch = combine(
            dao.observePeriodSales(mode, startKey, endKey), dao.observePeriodWastedQty(mode, startKey, endKey),
            dao.observePriorSoldQty(mode, startKey), dao.observePriorWastedQty(mode, startKey),
            dao.observePurchasesUpToOldestFirst(mode, endKey)
        ) { sales, wasted, priorSold, priorWasted, purchases -> Tuple5(sales, wasted, priorSold, priorWasted, purchases) }

        combine(firstBatch, dao.observeExpensesInRange(mode, startKey, endKey), _lastDeletedId, _message) { inputs, expenses, deletedId, msg ->
            ExpensesProfitUiState(
                mode = mode, period = period, periodLabel = label, startDateKey = startKey, endDateKey = endKey,
                breakdown = ProfitCalculator.compute(inputs.a.totalSales, inputs.a.soldQuantity, inputs.b, inputs.c, inputs.d, inputs.e, expenses),
                expenses = expenses, lastDeletedExpenseId = deletedId, message = msg
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ExpensesProfitUiState())

    fun setMode(mode: SaleMode) { _mode.value = mode }
    fun setPeriod(period: ProfitPeriod) { _period.value = period }
    fun clearMessage() { _message.value = null }

    fun shiftPeriod(delta: Int) {
        val cal = Calendar.getInstance().apply { timeInMillis = _anchorMillis.value }
        if (_period.value == ProfitPeriod.DAILY) cal.add(Calendar.DAY_OF_MONTH, delta) else cal.add(Calendar.MONTH, delta)
        _anchorMillis.value = cal.timeInMillis
    }

    fun addExpense(category: ExpenseCategory, amount: Double, note: String, timestamp: Long) {
        if (amount <= 0) return
        viewModelScope.launch {
            dao.insertExpense(ExpenseEntity(mode = _mode.value, category = category, amount = amount, note = note.trim(), expenseTimestamp = timestamp, expenseDateKey = keyFmt.format(Date(timestamp))))
            _message.value = "Expense added"
        }
    }

    fun deleteExpense(expenseId: Long) { viewModelScope.launch { dao.softCancelExpense(expenseId); _lastDeletedId.value = expenseId; _message.value = "Expense deleted" } }
    fun undoDeleteExpense() { val id = _lastDeletedId.value ?: return; viewModelScope.launch { dao.restoreExpense(id); _lastDeletedId.value = null; _message.value = "Expense restored" } }

    private fun computeBounds(period: ProfitPeriod, anchorMillis: Long): Quad<ProfitPeriod, String, String, String> {
        val cal = Calendar.getInstance().apply { timeInMillis = anchorMillis }
        return if (period == ProfitPeriod.DAILY) {
            val key = keyFmt.format(cal.time)
            Quad(period, dayLabelFmt.format(cal.time), key, key)
        } else {
            cal.set(Calendar.DAY_OF_MONTH, 1); val s = keyFmt.format(cal.time)
            cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH)); val e = keyFmt.format(cal.time)
            Quad(period, monthLabelFmt.format(cal.time), s, e)
        }
    }
    private data class Tuple5<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
    companion object {
        fun factory(dao: ExpenseProfitDao): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ExpensesProfitViewModel(dao) as T
        }
    }
}