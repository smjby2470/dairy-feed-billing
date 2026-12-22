package com.dairyfeed.billing.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerRateDao {
    @Query("""
        SELECT * FROM customers
        WHERE (:includeInactive = 1 OR isActive = 1)
          AND (:query = '' OR name LIKE '%' || :query || '%' OR phone LIKE '%' || :query || '%' OR village LIKE '%' || :query || '%')
        ORDER BY isActive DESC, name COLLATE NOCASE ASC
    """)
    fun observeCustomers(query: String, includeInactive: Boolean): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE id = :id")
    suspend fun getCustomerById(id: Long): CustomerEntity?

    @Insert suspend fun insertCustomer(customer: CustomerEntity): Long
    @Update suspend fun updateCustomer(customer: CustomerEntity)

    @Query("UPDATE customers SET isActive = :active, updatedAt = :now WHERE id = :customerId")
    suspend fun setCustomerActive(customerId: Long, active: Boolean, now: Long = System.currentTimeMillis())

    @Query("SELECT * FROM central_rates WHERE mode = :mode")
    fun observeCentralRate(mode: SaleMode): Flow<CentralRateEntity?>

    @Upsert suspend fun upsertCentralRate(rate: CentralRateEntity)

    @Query("SELECT * FROM rate_history WHERE mode = :mode ORDER BY changedAt DESC")
    fun observeRateHistory(mode: SaleMode): Flow<List<RateHistoryEntity>>

    @Insert suspend fun insertRateHistory(entry: RateHistoryEntity)

    @Transaction
    suspend fun updateCentralRateWithHistory(mode: SaleMode, newRate: Double) {
        val now = System.currentTimeMillis()
        upsertCentralRate(CentralRateEntity(mode = mode, ratePerUnit = newRate, updatedAt = now))
        insertRateHistory(RateHistoryEntity(mode = mode, rate = newRate, actionType = RateActionType.CENTRAL_UPDATED, changedAt = now))
    }

    @Transaction
    suspend fun setPersonalRateWithHistory(customerId: Long, mode: SaleMode, newRate: Double) {
        val customer = getCustomerById(customerId) ?: return
        val now = System.currentTimeMillis()
        val updated = if (mode == SaleMode.FEED) customer.copy(personalFeedRate = newRate, updatedAt = now)
        else customer.copy(personalMilkRate = newRate, updatedAt = now)
        updateCustomer(updated)
        insertRateHistory(RateHistoryEntity(mode = mode, customerId = customerId, customerNameSnapshot = customer.name, rate = newRate, actionType = RateActionType.PERSONAL_SET, changedAt = now))
    }

    @Transaction
    suspend fun removePersonalRateWithHistory(customerId: Long, mode: SaleMode) {
        val customer = getCustomerById(customerId) ?: return
        val now = System.currentTimeMillis()
        val updated = if (mode == SaleMode.FEED) customer.copy(personalFeedRate = null, updatedAt = now)
        else customer.copy(personalMilkRate = null, updatedAt = now)
        updateCustomer(updated)
        insertRateHistory(RateHistoryEntity(mode = mode, customerId = customerId, customerNameSnapshot = customer.name, rate = null, actionType = RateActionType.PERSONAL_REMOVED, changedAt = now))
    }

    @Transaction
    suspend fun saveCustomerWithOptionalPersonalRates(
        editingId: Long?, name: String, phone: String, village: String,
        feedOpening: Double, milkOpening: Double, personalFeedRate: Double?, personalMilkRate: Double?
    ) {
        val now = System.currentTimeMillis()
        if (editingId == null) {
            val newId = insertCustomer(
                CustomerEntity(
                    name = name.trim(), phone = phone.trim(), village = village.trim(),
                    feedOpeningBalance = feedOpening, milkOpeningBalance = milkOpening,
                    feedBalance = feedOpening, milkBalance = milkOpening,
                    personalFeedRate = personalFeedRate, personalMilkRate = personalMilkRate,
                    createdAt = now, updatedAt = now
                )
            )
            if (personalFeedRate != null) insertRateHistory(RateHistoryEntity(mode = SaleMode.FEED, customerId = newId, customerNameSnapshot = name.trim(), rate = personalFeedRate, actionType = RateActionType.PERSONAL_SET, changedAt = now))
            if (personalMilkRate != null) insertRateHistory(RateHistoryEntity(mode = SaleMode.MILK, customerId = newId, customerNameSnapshot = name.trim(), rate = personalMilkRate, actionType = RateActionType.PERSONAL_SET, changedAt = now))
        } else {
            val existing = getCustomerById(editingId) ?: return
            val feedDelta = feedOpening - existing.feedOpeningBalance
            val milkDelta = milkOpening - existing.milkOpeningBalance
            updateCustomer(
                existing.copy(
                    name = name.trim(), phone = phone.trim(), village = village.trim(),
                    feedOpeningBalance = feedOpening, milkOpeningBalance = milkOpening,
                    feedBalance = existing.feedBalance + feedDelta, milkBalance = existing.milkBalance + milkDelta,
                    personalFeedRate = personalFeedRate, personalMilkRate = personalMilkRate, updatedAt = now
                )
            )
            if (existing.personalFeedRate != personalFeedRate) insertRateHistory(RateHistoryEntity(mode = SaleMode.FEED, customerId = editingId, customerNameSnapshot = name.trim(), rate = personalFeedRate, actionType = if (personalFeedRate != null) RateActionType.PERSONAL_SET else RateActionType.PERSONAL_REMOVED, changedAt = now))
            if (existing.personalMilkRate != personalMilkRate) insertRateHistory(RateHistoryEntity(mode = SaleMode.MILK, customerId = editingId, customerNameSnapshot = name.trim(), rate = personalMilkRate, actionType = if (personalMilkRate != null) RateActionType.PERSONAL_SET else RateActionType.PERSONAL_REMOVED, changedAt = now))
        }
    }
}