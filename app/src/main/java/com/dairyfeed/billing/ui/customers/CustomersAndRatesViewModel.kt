package com.dairyfeed.billing.ui.customers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dairyfeed.billing.data.local.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class CustomersRatesUiState(
    val mode: SaleMode = SaleMode.FEED,
    val searchQuery: String = "",
    val showInactive: Boolean = false,
    val customers: List<CustomerEntity> = emptyList(),
    val centralRate: Double? = null,
    val rateHistory: List<RateHistoryEntity> = emptyList(),
    val message: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class CustomersAndRatesViewModel(private val dao: CustomerRateDao) : ViewModel() {
    private val _mode = MutableStateFlow(SaleMode.FEED)
    private val _searchQuery = MutableStateFlow("")
    private val _showInactive = MutableStateFlow(false)
    private val _message = MutableStateFlow<String?>(null)

    private val customersFlow = combine(_searchQuery, _showInactive) { q, inc -> q to inc }
        .flatMapLatest { (q, inc) -> dao.observeCustomers(q.trim(), inc) }
    private val centralRateFlow = _mode.flatMapLatest { dao.observeCentralRate(it) }
    private val rateHistoryFlow = _mode.flatMapLatest { dao.observeRateHistory(it) }

    val uiState: StateFlow<CustomersRatesUiState> = combine<Any?, CustomersRatesUiState>(
        _mode, _searchQuery, _showInactive, customersFlow, centralRateFlow, rateHistoryFlow, _message
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        CustomersRatesUiState(
            mode = values[0] as SaleMode,
            searchQuery = values[1] as String,
            showInactive = values[2] as Boolean,
            customers = values[3] as List<CustomerEntity>,
            centralRate = (values[4] as CentralRateEntity?)?.ratePerUnit,
            rateHistory = values[5] as List<RateHistoryEntity>,
            message = values[6] as String?
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CustomersRatesUiState())

    fun setMode(mode: SaleMode) { _mode.value = mode }
    fun setSearchQuery(query: String) { _searchQuery.value = query }
    fun toggleShowInactive() { _showInactive.value = !_showInactive.value }
    fun clearMessage() { _message.value = null }

    fun updateCentralRate(newRate: Double) {
        if (newRate <= 0) { _message.value = "Rate must be > 0"; return }
        viewModelScope.launch {
            dao.updateCentralRateWithHistory(_mode.value, newRate)
            _message.value = "Central rate updated / मुख्य दर अपडेट हो गई"
        }
    }

    fun setPersonalRate(customerId: Long, newRate: Double) {
        if (newRate <= 0) { _message.value = "Rate must be > 0"; return }
        viewModelScope.launch {
            dao.setPersonalRateWithHistory(customerId, _mode.value, newRate)
            _message.value = "Personal rate saved / विशेष दर सहेजी गई"
        }
    }

    fun removePersonalRate(customerId: Long) {
        viewModelScope.launch {
            dao.removePersonalRateWithHistory(customerId, _mode.value)
            _message.value = "Personal rate removed / विशेष दर हटाई गई"
        }
    }

    fun saveCustomer(
        editingId: Long?, name: String, phone: String, village: String,
        feedOpening: Double, milkOpening: Double, personalFeedRate: Double?, personalMilkRate: Double?
    ) {
        if (name.isBlank()) { _message.value = "Customer name is required"; return }
        viewModelScope.launch {
            dao.saveCustomerWithOptionalPersonalRates(editingId, name, phone, village, feedOpening, milkOpening, personalFeedRate, personalMilkRate)
            _message.value = if (editingId == null) "Customer added / ग्राहक जोड़ा गया" else "Customer updated"
        }
    }

    fun setCustomerActive(customerId: Long, active: Boolean) {
        viewModelScope.launch {
            dao.setCustomerActive(customerId, active)
            _message.value = if (active) "Customer reactivated" else "Customer deactivated"
        }
    }

    companion object {
        fun factory(dao: CustomerRateDao): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = CustomersAndRatesViewModel(dao) as T
        }
    }
}