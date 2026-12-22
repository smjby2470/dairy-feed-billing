package com.dairyfeed.billing.data.local

import androidx.room.*

enum class SaleMode { FEED, MILK }
enum class RateActionType { CENTRAL_UPDATED, PERSONAL_SET, PERSONAL_REMOVED }
enum class ShiftType { MORNING, EVENING }
enum class PaymentMethod { CASH, UPI }
enum class ExpenseCategory { TRANSPORT, LABOUR, RENT, OTHER }

class AppTypeConverters {
    @TypeConverter fun fromSaleMode(value: SaleMode): String = value.name
    @TypeConverter fun toSaleMode(value: String): SaleMode = SaleMode.valueOf(value)
    @TypeConverter fun fromRateAction(value: RateActionType): String = value.name
    @TypeConverter fun toRateAction(value: String): RateActionType = RateActionType.valueOf(value)
    @TypeConverter fun fromShift(value: ShiftType): String = value.name
    @TypeConverter fun toShift(value: String): ShiftType = ShiftType.valueOf(value)
    @TypeConverter fun fromPaymentMethod(value: PaymentMethod): String = value.name
    @TypeConverter fun toPaymentMethod(value: String): PaymentMethod = PaymentMethod.valueOf(value)
    @TypeConverter fun fromExpenseCategory(value: ExpenseCategory): String = value.name
    @TypeConverter fun toExpenseCategory(value: String): ExpenseCategory = ExpenseCategory.valueOf(value)
}

@Entity(tableName = "customers", indices = [Index(value = ["name"]), Index(value = ["phone"]), Index(value = ["isActive"])])
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String,
    val village: String,
    val feedOpeningBalance: Double = 0.0,
    val milkOpeningBalance: Double = 0.0,
    val feedBalance: Double = 0.0,
    val milkBalance: Double = 0.0,
    val personalFeedRate: Double? = null,
    val personalMilkRate: Double? = null,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "central_rates")
data class CentralRateEntity(
    @PrimaryKey val mode: SaleMode,
    val ratePerUnit: Double,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "rate_history",
    foreignKeys = [ForeignKey(entity = CustomerEntity::class, parentColumns = ["id"], childColumns = ["customerId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index(value = ["mode", "changedAt"]), Index(value = ["customerId"])]
)
data class RateHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mode: SaleMode,
    val customerId: Long? = null,
    val customerNameSnapshot: String? = null,
    val rate: Double? = null,
    val actionType: RateActionType,
    val changedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "bills",
    foreignKeys = [ForeignKey(entity = CustomerEntity::class, parentColumns = ["id"], childColumns = ["customerId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index(value = ["mode", "billDateKey", "shift"]), Index(value = ["customerId", "mode", "billTimestamp"])]
)
data class BillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mode: SaleMode,
    val customerId: Long,
    val customerNameSnapshot: String,
    val customerVillageSnapshot: String,
    val billTimestamp: Long,
    val billDateKey: String,
    val shift: ShiftType,
    val quantity: Double,
    val bagWeightsCsv: String? = null,
    val rateApplied: Double,
    val totalAmount: Double,
    val paidAmount: Double,
    val paymentMethod: PaymentMethod,
    val previousBalanceSnapshot: Double,
    val isCancelled: Boolean = false,
    val cancelReason: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "standalone_payments",
    foreignKeys = [ForeignKey(entity = CustomerEntity::class, parentColumns = ["id"], childColumns = ["customerId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index(value = ["mode", "paymentDateKey"]), Index(value = ["customerId", "mode"])]
)
data class StandalonePaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mode: SaleMode,
    val customerId: Long,
    val customerNameSnapshot: String,
    val paymentTimestamp: Long,
    val paymentDateKey: String,
    val amount: Double,
    val paymentMethod: PaymentMethod,
    val note: String? = null,
    val isCancelled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "bill_change_logs", indices = [Index(value = ["billId"]), Index(value = ["mode", "changedAt"])])
data class BillChangeLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val billId: Long,
    val mode: SaleMode,
    val customerId: Long,
    val customerName: String,
    val action: String,
    val oldDetails: String,
    val newDetails: String,
    val changedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "distributors", indices = [Index(value = ["name"]), Index(value = ["phone"])])
data class DistributorEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String,
    val address: String,
    val openingBalance: Double = 0.0,
    val currentBalance: Double = 0.0,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "purchases",
    foreignKeys = [ForeignKey(entity = DistributorEntity::class, parentColumns = ["id"], childColumns = ["distributorId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index(value = ["mode", "isCancelled", "purchaseTimestamp"]), Index(value = ["distributorId", "purchaseTimestamp"])]
)
data class PurchaseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mode: SaleMode,
    val distributorId: Long,
    val distributorNameSnapshot: String,
    val purchaseTimestamp: Long,
    val purchaseDateKey: String,
    val feedType: String? = null,
    val quantityMan: Double? = null,
    val pricePerMan: Double? = null,
    val quantityUnits: Double,
    val costPerUnit: Double,
    val totalAmount: Double,
    val paidAmount: Double,
    val paymentMethod: PaymentMethod,
    val isCancelled: Boolean = false,
    val cancelReason: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "distributor_payments",
    foreignKeys = [ForeignKey(entity = DistributorEntity::class, parentColumns = ["id"], childColumns = ["distributorId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index(value = ["distributorId", "paymentTimestamp"])]
)
data class DistributorPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val distributorId: Long,
    val distributorNameSnapshot: String,
    val paymentTimestamp: Long,
    val paymentDateKey: String,
    val amount: Double,
    val paymentMethod: PaymentMethod,
    val note: String? = null,
    val isCancelled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "purchase_change_logs", indices = [Index(value = ["purchaseId"]), Index(value = ["changedAt"])])
data class PurchaseChangeLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val purchaseId: Long,
    val mode: SaleMode,
    val distributorId: Long,
    val distributorName: String,
    val action: String,
    val oldDetails: String,
    val newDetails: String,
    val changedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "stock_wastage", indices = [Index(value = ["mode", "wastageDateKey"])])
data class StockWastageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mode: SaleMode,
    val quantityUnits: Double,
    val reason: String,
    val wastageTimestamp: Long,
    val wastageDateKey: String,
    val isCancelled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "stock_settings")
data class StockSettingsEntity(
    @PrimaryKey val mode: SaleMode,
    val lowStockThresholdUnits: Double
)

@Entity(tableName = "expenses", indices = [Index(value = ["mode", "expenseDateKey", "isCancelled"])])
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mode: SaleMode,
    val category: ExpenseCategory,
    val amount: Double,
    val note: String = "",
    val expenseTimestamp: Long,
    val expenseDateKey: String,
    val isCancelled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)