package com.dairyfeed.billing.ui.distributor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dairyfeed.billing.data.local.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

enum class FeedCalcUnit { MAN, KG }

data class DistributorStockUiState(
    val searchQuery: String = "",
    val distributors: List<DistributorEntity> = emptyList(),
    val payableDistributors: List<DistributorEntity> = emptyList(),
    val totalPayable: Double = 0.0,
    val recentPurchases: List<PurchaseEntity> = emptyList(),
    val feedStockKg: Double = 0.0,
    val milkStockLitres: Double = 0.0,
    val feedLowThreshold: Double = 100.0,
    val milkLowThreshold: Double = 10.0,
    val feedWastage: List<StockWastageEntity> = emptyList(),
    val milkWastage: List<StockWastageEntity> = emptyList(),
    val message: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class DistributorStockViewModel(private val dao: DistributorStockDao) : ViewModel() {
    private val dateKeyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH)
    private val _search = MutableStateFlow("")
    private val _message = MutableStateFlow<String?>(null)

    val uiState: StateFlow<DistributorStockUiState> = combine<Any?, DistributorStockUiState>(
        _search,
        _search.flatMapLatest { dao.observeDistributors(it.trim()) },
        dao.observePayableDistributors(),
        dao.observeTotalPayableToDistributors(),
        dao.observeRecentPurchases(),
        dao.observeRemainingStock(SaleMode.FEED),
        dao.observeRemainingStock(SaleMode.MILK),
        dao.observeStockSettings(SaleMode.FEED),
        dao.observeStockSettings(SaleMode.MILK),
        dao.observeWastage(SaleMode.FEED),
        dao.observeWastage(SaleMode.MILK),
        _message
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        DistributorStockUiState(
            searchQuery = arr[0] as String,
            distributors = arr[1] as List<DistributorEntity>,
            payableDistributors = arr[2] as List<DistributorEntity>,
            totalPayable = arr[3] as Double,
            recentPurchases = arr[4] as List<PurchaseEntity>,
            feedStockKg = arr[5] as Double,
            milkStockLitres = arr[6] as Double,
            feedLowThreshold = (arr[7] as StockSettingsEntity?)?.lowStockThresholdUnits ?: 100.0,
            milkLowThreshold = (arr[8] as StockSettingsEntity?)?.lowStockThresholdUnits ?: 10.0,
            feedWastage = arr[9] as List<StockWastageEntity>,
            milkWastage = arr[10] as List<StockWastageEntity>,
            message = arr[11] as String?
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DistributorStockUiState())

    fun setSearch(q: String) { _search.value = q }
    fun clearMessage() { _message.value = null }

    fun saveDistributor(editingId: Long?, name: String, phone: String, address: String, oldPending: Double) {
        if (name.isBlank()) { _message.value = "Distributor name required"; return }
        viewModelScope.launch {
            dao.saveDistributor(editingId, name, phone, address, oldPending)
            _message.value = if (editingId == null) "Distributor added" else "Distributor updated"
        }
    }

    fun saveFeedPurchase(
        distributor: DistributorEntity, feedType: String, calcUnit: FeedCalcUnit,
        enteredQty: Double, enteredPrice: Double, paidAmount: Double, method: PaymentMethod, timestamp: Long
    ) {
        if (enteredQty <= 0 || enteredPrice <= 0) { _message.value = "Enter valid qty & price"; return }
        val totalKg = if (calcUnit == FeedCalcUnit.MAN) enteredQty * 40.0 else enteredQty
        val totalMan = if (calcUnit == FeedCalcUnit.MAN) enteredQty else enteredQty / 40.0
        val costPerKg = if (calcUnit == FeedCalcUnit.MAN) enteredPrice / 40.0 else enteredPrice
        val pricePerMan = if (calcUnit == FeedCalcUnit.MAN) enteredPrice else enteredPrice * 40.0
        val totalAmt = totalKg * costPerKg

        viewModelScope.launch {
            dao.saveNewPurchase(
                PurchaseEntity(
                    mode = SaleMode.FEED, distributorId = distributor.id, distributorNameSnapshot = distributor.name,
                    purchaseTimestamp = timestamp, purchaseDateKey = dateKeyFmt.format(Date(timestamp)),
                    feedType = feedType.ifBlank { "Cattle Feed" }, quantityMan = totalMan, pricePerMan = pricePerMan,
                    quantityUnits = totalKg, costPerUnit = costPerKg, totalAmount = totalAmt,
                    paidAmount = paidAmount, paymentMethod = method
                )
            )
            _message.value = "Feed purchase saved (+${"%.1f".format(totalKg)} kg)"
        }
    }

    fun saveMilkPurchase(distributor: DistributorEntity, litres: Double, ratePerLitre: Double, paidAmount: Double, method: PaymentMethod, timestamp: Long) {
        if (litres <= 0 || ratePerLitre <= 0) { _message.value = "Enter valid litres & rate"; return }
        viewModelScope.launch {
            dao.saveNewPurchase(
                PurchaseEntity(
                    mode = SaleMode.MILK, distributorId = distributor.id, distributorNameSnapshot = distributor.name,
                    purchaseTimestamp = timestamp, purchaseDateKey = dateKeyFmt.format(Date(timestamp)),
                    quantityUnits = litres, costPerUnit = ratePerLitre, totalAmount = litres * ratePerLitre,
                    paidAmount = paidAmount, paymentMethod = method
                )
            )
            _message.value = "Milk received saved (+$litres L)"
        }
    }

    fun editPurchase(old: PurchaseEntity, newFeedType: String?, newQtyManOrLitres: Double, newPricePerManOrLitre: Double, newPaid: Double, newMethod: PaymentMethod, newTimestamp: Long) {
        if (newQtyManOrLitres <= 0 || newPricePerManOrLitre <= 0) return
        viewModelScope.launch {
            val isFeed = old.mode == SaleMode.FEED
            val newUnits = if (isFeed) newQtyManOrLitres * 40.0 else newQtyManOrLitres
            val newCostPerUnit = if (isFeed) newPricePerManOrLitre / 40.0 else newPricePerManOrLitre
            dao.editPurchaseWithAudit(old.id, if (isFeed) newFeedType else null, if (isFeed) newQtyManOrLitres else null, if (isFeed) newPricePerManOrLitre else null, newUnits, newCostPerUnit, newQtyManOrLitres * newPricePerManOrLitre, newPaid, newMethod, newTimestamp, dateKeyFmt.format(Date(newTimestamp)))
            _message.value = "Purchase updated"
        }
    }

    fun cancelPurchase(purchaseId: Long, reason: String?) {
        viewModelScope.launch { dao.cancelPurchaseWithAudit(purchaseId, reason); _message.value = "Purchase cancelled" }
    }

    fun payDistributor(distributor: DistributorEntity, amount: Double, method: PaymentMethod, timestamp: Long, note: String?) {
        if (amount <= 0) return
        viewModelScope.launch {
            dao.saveDistributorPayment(DistributorPaymentEntity(distributorId = distributor.id, distributorNameSnapshot = distributor.name, paymentTimestamp = timestamp, paymentDateKey = dateKeyFmt.format(Date(timestamp)), amount = amount, paymentMethod = method, note = note?.ifBlank { null }))
            _message.value = "Distributor payment saved"
        }
    }

    fun recordWastage(mode: SaleMode, quantityUnits: Double, reason: String, timestamp: Long) {
        if (quantityUnits <= 0) return
        viewModelScope.launch {
            dao.insertWastage(StockWastageEntity(mode = mode, quantityUnits = quantityUnits, reason = reason.ifBlank { "Spoiled" }, wastageTimestamp = timestamp, wastageDateKey = dateKeyFmt.format(Date(timestamp))))
            _message.value = "Wastage recorded"
        }
    }

    fun updateLowStockThreshold(mode: SaleMode, threshold: Double) {
        if (threshold < 0) return
        viewModelScope.launch { dao.upsertStockSettings(StockSettingsEntity(mode, threshold)); _message.value = "Alert limit updated" }
    }

    companion object {
        fun factory(dao: DistributorStockDao): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = DistributorStockViewModel(dao) as T
        }
    }
}