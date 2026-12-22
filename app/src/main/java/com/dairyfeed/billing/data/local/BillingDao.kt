package com.dairyfeed.billing.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

data class DailySummaryTuple(val totalSales: Double, val billCount: Int, val cashFromBills: Double, val upiFromBills: Double)

@Dao
interface BillingDao {
    @Query("SELECT * FROM customers WHERE id = :id") suspend fun getCustomer(id: Long): CustomerEntity?
    @Query("SELECT * FROM bills WHERE id = :billId") suspend fun getBillById(billId: Long): BillEntity?
    @Query("SELECT * FROM bills WHERE mode = :mode ORDER BY billTimestamp DESC LIMIT :limit") fun observeRecentBills(mode: SaleMode, limit: Int = 30): Flow<List<BillEntity>>
    @Query("SELECT * FROM standalone_payments WHERE mode = :mode AND isCancelled = 0 ORDER BY paymentTimestamp DESC LIMIT :limit") fun observeRecentPayments(mode: SaleMode, limit: Int = 20): Flow<List<StandalonePaymentEntity>>
    @Query("SELECT * FROM bills WHERE customerId = :customerId AND mode = :mode AND isCancelled = 0 ORDER BY billTimestamp DESC LIMIT 1") suspend fun getLastBillForCustomer(customerId: Long, mode: SaleMode): BillEntity?

    @Query("""
        SELECT b.* FROM bills b
        INNER JOIN (SELECT customerId, MAX(billTimestamp) AS maxTs FROM bills WHERE mode = :mode AND isCancelled = 0 GROUP BY customerId) latest
        ON b.customerId = latest.customerId AND b.billTimestamp = latest.maxTs
        WHERE b.mode = :mode AND b.isCancelled = 0
    """)
    fun observeLatestBillPerCustomer(mode: SaleMode): Flow<List<BillEntity>>

    @Query("SELECT * FROM bills WHERE mode = :mode AND billDateKey = :dateKey AND shift = :shift AND isCancelled = 0")
    fun observeBillsForDateAndShift(mode: SaleMode, dateKey: String, shift: ShiftType): Flow<List<BillEntity>>

    @Query("""
        SELECT COALESCE(SUM(totalAmount), 0.0) AS totalSales, COUNT(*) AS billCount,
               COALESCE(SUM(CASE WHEN paymentMethod = 'CASH' THEN paidAmount ELSE 0.0 END), 0.0) AS cashFromBills,
               COALESCE(SUM(CASE WHEN paymentMethod = 'UPI' THEN paidAmount ELSE 0.0 END), 0.0) AS upiFromBills
        FROM bills WHERE mode = :mode AND billDateKey = :dateKey AND isCancelled = 0
    """)
    fun observeDailyBillSummary(mode: SaleMode, dateKey: String): Flow<DailySummaryTuple>

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM standalone_payments WHERE mode = :mode AND paymentDateKey = :dateKey AND paymentMethod = :method AND isCancelled = 0")
    fun observeDailyStandaloneByMethod(mode: SaleMode, dateKey: String, method: PaymentMethod): Flow<Double>

    @Query("""
        SELECT COALESCE(SUM(CASE WHEN :isFeed = 1 THEN feedBalance ELSE milkBalance END), 0.0)
        FROM customers WHERE isActive = 1 AND ((:isFeed = 1 AND feedBalance > 0) OR (:isFeed = 0 AND milkBalance > 0))
    """)
    fun observeTotalPending(isFeed: Boolean): Flow<Double>

    @Query("SELECT * FROM bill_change_logs WHERE mode = :mode ORDER BY changedAt DESC")
    fun observeChangeLogs(mode: SaleMode): Flow<List<BillChangeLogEntity>>

    @Query("SELECT COALESCE(SUM(totalAmount), 0.0) FROM bills WHERE customerId = :cid AND mode = :mode AND isCancelled = 0") suspend fun sumActiveBilled(cid: Long, mode: SaleMode): Double
    @Query("SELECT COALESCE(SUM(paidAmount), 0.0) FROM bills WHERE customerId = :cid AND mode = :mode AND isCancelled = 0") suspend fun sumActivePaidOnBills(cid: Long, mode: SaleMode): Double
    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM standalone_payments WHERE customerId = :cid AND mode = :mode AND isCancelled = 0") suspend fun sumActiveStandalonePaid(cid: Long, mode: SaleMode): Double
    @Query("UPDATE customers SET feedBalance = :bal, updatedAt = :now WHERE id = :cid") suspend fun updateFeedBalance(cid: Long, bal: Double, now: Long = System.currentTimeMillis())
    @Query("UPDATE customers SET milkBalance = :bal, updatedAt = :now WHERE id = :cid") suspend fun updateMilkBalance(cid: Long, bal: Double, now: Long = System.currentTimeMillis())

    @Insert suspend fun insertBill(bill: BillEntity): Long
    @Update suspend fun updateBill(bill: BillEntity)
    @Query("DELETE FROM bills WHERE id = :billId") suspend fun deleteBillHard(billId: Long)
    @Insert suspend fun insertStandalonePayment(payment: StandalonePaymentEntity): Long
    @Query("DELETE FROM standalone_payments WHERE id = :paymentId") suspend fun deletePaymentHard(paymentId: Long)
    @Insert suspend fun insertChangeLog(log: BillChangeLogEntity)

    @Transaction
    suspend fun recalculateCustomerBalance(customerId: Long, mode: SaleMode) {
        val c = getCustomer(customerId) ?: return
        val opening = if (mode == SaleMode.FEED) c.feedOpeningBalance else c.milkOpeningBalance
        val newBalance = opening + sumActiveBilled(customerId, mode) - sumActivePaidOnBills(customerId, mode) - sumActiveStandalonePaid(customerId, mode)
        if (mode == SaleMode.FEED) updateFeedBalance(customerId, newBalance) else updateMilkBalance(customerId, newBalance)
    }

    @Transaction
    suspend fun saveNewBill(bill: BillEntity): Long {
        val id = insertBill(bill)
        recalculateCustomerBalance(bill.customerId, bill.mode)
        return id
    }

    @Transaction
    suspend fun undoNewBill(billId: Long) {
        val bill = getBillById(billId) ?: return
        deleteBillHard(billId)
        recalculateCustomerBalance(bill.customerId, bill.mode)
    }

    @Transaction
    suspend fun editBillWithAudit(
        billId: Long, newQty: Double, newBagWeightsCsv: String?, newRate: Double,
        newPaid: Double, newMethod: PaymentMethod, newTimestamp: Long, newDateKey: String, newShift: ShiftType
    ) {
        val old = getBillById(billId) ?: return
        val newTotal = newQty * newRate
        val unit = if (old.mode == SaleMode.FEED) "kg" else "L"
        updateBill(old.copy(quantity = newQty, bagWeightsCsv = newBagWeightsCsv, rateApplied = newRate, totalAmount = newTotal, paidAmount = newPaid, paymentMethod = newMethod, billTimestamp = newTimestamp, billDateKey = newDateKey, shift = newShift, updatedAt = System.currentTimeMillis()))
        insertChangeLog(BillChangeLogEntity(billId = old.id, mode = old.mode, customerId = old.customerId, customerName = old.customerNameSnapshot, action = "EDITED", oldDetails = "${old.quantity}$unit = ₹${old.totalAmount}, Paid ₹${old.paidAmount}", newDetails = "$newQty$unit = ₹$newTotal, Paid ₹$newPaid"))
        recalculateCustomerBalance(old.customerId, old.mode)
    }

    @Transaction
    suspend fun cancelBillWithAudit(billId: Long, reason: String?) {
        val old = getBillById(billId) ?: return
        if (old.isCancelled) return
        val unit = if (old.mode == SaleMode.FEED) "kg" else "L"
        updateBill(old.copy(isCancelled = true, cancelReason = reason?.ifBlank { null }, updatedAt = System.currentTimeMillis()))
        insertChangeLog(BillChangeLogEntity(billId = old.id, mode = old.mode, customerId = old.customerId, customerName = old.customerNameSnapshot, action = "CANCELLED", oldDetails = "${old.quantity}$unit = ₹${old.totalAmount}", newDetails = "Cancelled${if (!reason.isNullOrBlank()) ": $reason" else ""}"))
        recalculateCustomerBalance(old.customerId, old.mode)
    }

    @Transaction
    suspend fun saveStandalonePayment(payment: StandalonePaymentEntity): Long {
        val id = insertStandalonePayment(payment)
        recalculateCustomerBalance(payment.customerId, payment.mode)
        return id
    }

    @Transaction
    suspend fun undoStandalonePayment(paymentId: Long, customerId: Long, mode: SaleMode) {
        deletePaymentHard(paymentId)
        recalculateCustomerBalance(customerId, mode)
    }
}