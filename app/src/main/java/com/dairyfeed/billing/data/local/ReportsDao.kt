package com.dairyfeed.billing.data.local

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class PeriodCollectionTuple(val totalSales: Double, val totalQuantity: Double, val cashFromBills: Double, val upiFromBills: Double)

@Dao
interface ReportsDao {
    @Query("SELECT * FROM customers WHERE isActive = 1 AND ((:isFeed = 1 AND feedBalance > 0) OR (:isFeed = 0 AND milkBalance > 0)) ORDER BY CASE WHEN :isFeed = 1 THEN feedBalance ELSE milkBalance END DESC")
    fun observePendingCustomers(isFeed: Boolean): Flow<List<CustomerEntity>>

    @Query("""
        SELECT COALESCE(SUM(totalAmount), 0.0) AS totalSales, COALESCE(SUM(quantity), 0.0) AS totalQuantity,
               COALESCE(SUM(CASE WHEN paymentMethod = 'CASH' THEN paidAmount ELSE 0.0 END), 0.0) AS cashFromBills,
               COALESCE(SUM(CASE WHEN paymentMethod = 'UPI' THEN paidAmount ELSE 0.0 END), 0.0) AS upiFromBills
        FROM bills WHERE mode = :mode AND isCancelled = 0 AND billDateKey BETWEEN :startDateKey AND :endDateKey
    """)
    suspend fun getPeriodBillTotals(mode: SaleMode, startDateKey: String, endDateKey: String): PeriodCollectionTuple

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM standalone_payments WHERE mode = :mode AND isCancelled = 0 AND paymentMethod = :method AND paymentDateKey BETWEEN :startDateKey AND :endDateKey")
    suspend fun getPeriodStandaloneByMethod(mode: SaleMode, method: PaymentMethod, startDateKey: String, endDateKey: String): Double

    @Query("SELECT COALESCE(SUM(totalAmount - paidAmount), 0.0) FROM bills WHERE customerId = :cid AND mode = :mode AND isCancelled = 0 AND billDateKey < :startDateKey")
    suspend fun getCustomerNetBillsBefore(cid: Long, mode: SaleMode, startDateKey: String): Double

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM standalone_payments WHERE customerId = :cid AND mode = :mode AND isCancelled = 0 AND paymentDateKey < :startDateKey")
    suspend fun getCustomerDirectPaidBefore(cid: Long, mode: SaleMode, startDateKey: String): Double

    @Query("SELECT * FROM bills WHERE customerId = :cid AND mode = :mode AND isCancelled = 0 AND billDateKey BETWEEN :startDateKey AND :endDateKey ORDER BY billTimestamp ASC")
    suspend fun getCustomerBillsInRange(cid: Long, mode: SaleMode, startDateKey: String, endDateKey: String): List<BillEntity>

    @Query("SELECT * FROM standalone_payments WHERE customerId = :cid AND mode = :mode AND isCancelled = 0 AND paymentDateKey BETWEEN :startDateKey AND :endDateKey ORDER BY paymentTimestamp ASC")
    suspend fun getCustomerPaymentsInRange(cid: Long, mode: SaleMode, startDateKey: String, endDateKey: String): List<StandalonePaymentEntity>

    @Query("SELECT COALESCE(SUM(totalAmount - paidAmount), 0.0) FROM purchases WHERE distributorId = :did AND isCancelled = 0 AND purchaseDateKey < :startDateKey")
    suspend fun getDistributorNetPurchasesBefore(did: Long, startDateKey: String): Double

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM distributor_payments WHERE distributorId = :did AND isCancelled = 0 AND paymentDateKey < :startDateKey")
    suspend fun getDistributorDirectPaidBefore(did: Long, startDateKey: String): Double

    @Query("SELECT * FROM purchases WHERE distributorId = :did AND isCancelled = 0 AND purchaseDateKey BETWEEN :startDateKey AND :endDateKey ORDER BY purchaseTimestamp ASC")
    suspend fun getDistributorPurchasesInRange(did: Long, startDateKey: String, endDateKey: String): List<PurchaseEntity>

    @Query("SELECT * FROM distributor_payments WHERE distributorId = :did AND isCancelled = 0 AND paymentDateKey BETWEEN :startDateKey AND :endDateKey ORDER BY paymentTimestamp ASC")
    suspend fun getDistributorPaymentsInRange(did: Long, startDateKey: String, endDateKey: String): List<DistributorPaymentEntity>
}