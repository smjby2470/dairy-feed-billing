package com.dairyfeed.billing.domain

import com.dairyfeed.billing.data.local.PurchaseEntity
import kotlin.math.min

object StockFifoCalculator {
    data class FifoBatch(val purchaseId: Long, val remainingUnits: Double, val costPerUnit: Double)

    fun calculateFifoCost(
        purchasesOldestFirst: List<PurchaseEntity>,
        priorConsumedUnits: Double,
        unitsToConsume: Double
    ): Double {
        if (unitsToConsume <= 0.0) return 0.0
        val batches = purchasesOldestFirst.map { FifoBatch(it.id, it.quantityUnits, it.costPerUnit) }.toMutableList()
        var toSkip = priorConsumedUnits.coerceAtLeast(0.0)
        var index = 0

        while (toSkip > 0.0 && index < batches.size) {
            val avail = batches[index].remainingUnits
            val taken = min(avail, toSkip)
            batches[index] = batches[index].copy(remainingUnits = avail - taken)
            toSkip -= taken
            if (batches[index].remainingUnits <= 0.0001) index++
        }

        var need = unitsToConsume
        var totalCost = 0.0
        while (need > 0.0 && index < batches.size) {
            val batch = batches[index]
            val taken = min(batch.remainingUnits, need)
            totalCost += taken * batch.costPerUnit
            need -= taken
            index++
        }

        if (need > 0.0 && purchasesOldestFirst.isNotEmpty()) {
            totalCost += need * purchasesOldestFirst.last().costPerUnit
        }
        return totalCost
    }
}