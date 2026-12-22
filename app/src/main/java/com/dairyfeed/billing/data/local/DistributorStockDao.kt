package com.dairyfeed.billing.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface DistributorStockDao {
    @Query("SELECT * FROM distributors WHERE isActive = 1 AND (:query = '' OR name LIKE '%' || :query || '%' OR phone LIKE '%' || :query || '%' OR address LIKE '%' || :query || '%') ORDER BY name COLLATE NOCASE ASC")
    fun observeDistributors(query: String): Flow<List<DistributorEntity>>

    @Query("SELECT * FROM distributors WHERE isActive = 1 AND currentBalance > 0 ORDER BY currentBalance DESC")
    fun observePayableDistributors(): Flow<List<DistributorEntity>>

    @Query("SELECT COALESCE(SUM(currentBalance), 0.0) FROM distributors WHERE isActive = 1 AND currentBalance > 0")
    fun observeTotalPayableToDistributors(): Flow<Double>

    @Query("SELECT * FROM distributors WHERE id = :id") suspend fun getDistributorById(id: Long): DistributorEntity?
    @Insert suspend fun insertDistributor(d: DistributorEntity): Long
    @Update suspend fun updateDistributor(d: DistributorEntity)

    @Query("SELECT COALESCE(SUM(totalAmount), 0.0) FROM purchases WHERE distributorId = :did AND isCancelled = 0") suspend fun sumDistributorPurchased(did: Long): Double
    @Query("SELECT COALESCE(SUM(paidAmount), 0.0) FROM purchases WHERE distributorId = :did AND isCancelled = 0") suspend fun sumDistributorPaidOnPurchases(did: Long): Double
    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM distributor_payments WHERE distributorId = :did AND isCancelled = 0") suspend fun sumDistributorDirectPayments(did: Long): Double
    @Query("UPDATE distributors SET currentBalance = :bal, updatedAt = :now WHERE id = :did") suspend fun updateDistributorBalance(did: Long, bal: Double, now: Long = System.currentTimeMillis())

    @Transaction
    suspend fun recalculateDistributorBalance(distributorId: Long) {
        val d = getDistributorById(distributorId) ?: return
        val newBal = d.openingBalance + sumDistributorPurchased(distributorId) - sumDistributorPaidOnPurchases(distributorId) - sumDistributorDirectPayments(distributorId)
        updateDistributorBalance(distributorId, newBal)
    }

    @Transaction
    suspend fun saveDistributor(editingId: Long?, name: String, phone: String, address: String, openingBalance: Double) {
        val now = System.currentTimeMillis()
        if (editingId == null) {
            insertDistributor(DistributorEntity(name = name.trim(), phone = phone.trim(), address = address.trim(), openingBalance = openingBalance, currentBalance = openingBalance, createdAt = now, updatedAt = now))
        } else {
            val existing = getDistributorById(editingId) ?: return
            val delta = openingBalance - existing.openingBalance
            updateDistributor(existing.copy(name = name.trim(), phone = phone.trim(), address = address.trim(), openingBalance = openingBalance, currentBalance = existing.currentBalance + delta, updatedAt = now))
        }
    }

    @Query("SELECT * FROM purchases ORDER BY purchaseTimestamp DESC LIMIT :limit") fun observeRecentPurchases(limit: Int = 40): Flow<List<PurchaseEntity>>
    @Query("SELECT * FROM purchases WHERE id = :id") suspend fun getPurchaseById(id: Long): PurchaseEntity?
    @Insert suspend fun insertPurchase(p: PurchaseEntity): Long
    @Update suspend fun updatePurchase(p: PurchaseEntity)
    @Insert suspend fun insertPurchaseChangeLog(log: PurchaseChangeLogEntity)

    @Transaction
    suspend fun saveNewPurchase(purchase: PurchaseEntity): Long {
        val id = insertPurchase(purchase)
        recalculateDistributorBalance(purchase.distributorId)
        return id
    }

    @Transaction
    suspend fun editPurchaseWithAudit(
        purchaseId: Long, newFeedType: String?, newMan: Double?, newPricePerMan: Double?,
        newUnits: Double, newCostPerUnit: Double, newTotalAmount: Double, newPaidAmount: Double,
        newMethod: PaymentMethod, newTimestamp: Long, newDateKey: String
    ) {
        val old = getPurchaseById(purchaseId) ?: return
        val unit = if (old.mode == SaleMode.FEED) "kg" else "L"
        updatePurchase(old.copy(feedType = newFeedType, quantityMan = newMan, pricePerMan = newPricePerMan, quantityUnits = newUnits, costPerUnit = newCostPerUnit, totalAmount = newTotalAmount, paidAmount = newPaidAmount, paymentMethod = newMethod, purchaseTimestamp = newTimestamp, purchaseDateKey = newDateKey, updatedAt = System.currentTimeMillis()))
        insertPurchaseChangeLog(PurchaseChangeLogEntity(purchaseId = old.id, mode = old.mode, distributorId = old.distributorId, distributorName = old.distributorNameSnapshot, action = "EDITED", oldDetails = "${old.quantityUnits}$unit = ₹${old.totalAmount}", newDetails = "$newUnits$unit = ₹$newTotalAmount"))
        recalculateDistributorBalance(old.distributorId)
    }

    @Transaction
    suspend fun cancelPurchaseWithAudit(purchaseId: Long, reason: String?) {
        val old = getPurchaseById(purchaseId) ?: return
        if (old.isCancelled) return
        val unit = if (old.mode == SaleMode.FEED) "kg" else "L"
        updatePurchase(old.copy(isCancelled = true, cancelReason = reason?.ifBlank { null }, updatedAt = System.currentTimeMillis()))
        insertPurchaseChangeLog(PurchaseChangeLogEntity(purchaseId = old.id, mode = old.mode, distributorId = old.distributorId, distributorName = old.distributorNameSnapshot, action = "CANCELLED", oldDetails = "${old.quantityUnits}$unit = ₹${old.totalAmount}", newDetails = "Cancelled"))
        recalculateDistributorBalance(old.distributorId)
    }

    @Insert suspend fun insertDistributorPayment(p: DistributorPaymentEntity): Long
    @Query("DELETE FROM distributor_payments WHERE id = :id") suspend fun deleteDistributorPaymentHard(id: Long)

    @Transaction
    suspend fun saveDistributorPayment(payment: DistributorPaymentEntity): Long {
        val id = insertDistributorPayment(payment)
        recalculateDistributorBalance(payment.distributorId)
        return id
    }

    @Transaction
    suspend fun undoDistributorPayment(paymentId: Long, distributorId: Long) {
        deleteDistributorPaymentHard(paymentId)
        recalculateDistributorBalance(distributorId)
    }

    @Query("""
        SELECT
            (SELECT COALESCE(SUM(quantityUnits), 0.0) FROM purchases WHERE mode = :mode AND isCancelled = 0)
            - (SELECT COALESCE(SUM(quantity), 0.0) FROM bills WHERE mode = :mode AND isCancelled = 0)
            - (SELECT COALESCE(SUM(quantityUnits), 0.0) FROM stock_wastage WHERE mode = :mode AND isCancelled = 0)
    """)
    fun observeRemainingStock(mode: SaleMode): Flow<Double>

    @Query("SELECT * FROM stock_wastage WHERE mode = :mode AND isCancelled = 0 ORDER BY wastageTimestamp DESC LIMIT 30")
    fun observeWastage(mode: SaleMode): Flow<List<StockWastageEntity>>

    @Insert suspend fun insertWastage(w: StockWastageEntity): Long
    @Query("SELECT * FROM stock_settings WHERE mode = :mode") fun observeStockSettings(mode: SaleMode): Flow<StockSettingsEntity?>
    @Upsert suspend fun upsertStockSettings(settings: StockSettingsEntity)
}