package com.dairyfeed.billing.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

data class PeriodSalesTuple(val totalSales: Double, val soldQuantity: Double)

@Dao
interface ExpenseProfitDao {
    @Query("SELECT * FROM expenses WHERE mode = :mode AND isCancelled = 0 AND expenseDateKey BETWEEN :startDateKey AND :endDateKey ORDER BY expenseTimestamp DESC")
    fun observeExpensesInRange(mode: SaleMode, startDateKey: String, endDateKey: String): Flow<List<ExpenseEntity>>

    @Insert suspend fun insertExpense(expense: ExpenseEntity): Long
    @Query("UPDATE expenses SET isCancelled = 1 WHERE id = :id") suspend fun softCancelExpense(id: Long)
    @Query("UPDATE expenses SET isCancelled = 0 WHERE id = :id") suspend fun restoreExpense(id: Long)

    @Query("SELECT COALESCE(SUM(totalAmount), 0.0) AS totalSales, COALESCE(SUM(quantity), 0.0) AS soldQuantity FROM bills WHERE mode = :mode AND isCancelled = 0 AND billDateKey BETWEEN :startDateKey AND :endDateKey")
    fun observePeriodSales(mode: SaleMode, startDateKey: String, endDateKey: String): Flow<PeriodSalesTuple>

    @Query("SELECT COALESCE(SUM(quantityUnits), 0.0) FROM stock_wastage WHERE mode = :mode AND isCancelled = 0 AND wastageDateKey BETWEEN :startDateKey AND :endDateKey")
    fun observePeriodWastedQty(mode: SaleMode, startDateKey: String, endDateKey: String): Flow<Double>

    @Query("SELECT COALESCE(SUM(quantity), 0.0) FROM bills WHERE mode = :mode AND isCancelled = 0 AND billDateKey < :startDateKey")
    fun observePriorSoldQty(mode: SaleMode, startDateKey: String): Flow<Double>

    @Query("SELECT COALESCE(SUM(quantityUnits), 0.0) FROM stock_wastage WHERE mode = :mode AND isCancelled = 0 AND wastageDateKey < :startDateKey")
    fun observePriorWastedQty(mode: SaleMode, startDateKey: String): Flow<Double>

    @Query("SELECT * FROM purchases WHERE mode = :mode AND isCancelled = 0 AND purchaseDateKey <= :endDateKey ORDER BY purchaseTimestamp ASC, id ASC")
    fun observePurchasesUpToOldestFirst(mode: SaleMode, endDateKey: String): Flow<List<PurchaseEntity>>
}