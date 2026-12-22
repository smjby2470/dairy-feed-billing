package com.dairyfeed.billing.domain

import com.dairyfeed.billing.data.local.ExpenseCategory
import com.dairyfeed.billing.data.local.ExpenseEntity
import com.dairyfeed.billing.data.local.PurchaseEntity

data class ProfitBreakdown(
    val totalSales: Double = 0.0,
    val soldQty: Double = 0.0,
    val fifoCogs: Double = 0.0,
    val wastedQty: Double = 0.0,
    val wastageCost: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val expensesByCategory: Map<ExpenseCategory, Double> = emptyMap()
) {
    val netProfit: Double get() = totalSales - fifoCogs - wastageCost - totalExpenses
}

object ProfitCalculator {
    fun compute(
        totalSales: Double,
        soldQty: Double,
        wastedQty: Double,
        priorSoldQty: Double,
        priorWastedQty: Double,
        purchasesOldestFirst: List<PurchaseEntity>,
        expenses: List<ExpenseEntity>
    ): ProfitBreakdown {
        val priorConsumed = priorSoldQty + priorWastedQty
        val fifoCogs = StockFifoCalculator.calculateFifoCost(purchasesOldestFirst, priorConsumed, soldQty)
        val wastageCost = StockFifoCalculator.calculateFifoCost(purchasesOldestFirst, priorConsumed + soldQty, wastedQty)
        val totalExp = expenses.sumOf { it.amount }
        val byCat = expenses.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.amount } }
        return ProfitBreakdown(totalSales, soldQty, fifoCogs, wastedQty, wastageCost, totalExp, byCat)
    }
}