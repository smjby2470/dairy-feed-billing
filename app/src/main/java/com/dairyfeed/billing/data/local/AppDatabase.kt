package com.dairyfeed.billing.data.local

import android.content.Context
import androidx.room.*
import androidx.sqlite.db.SupportSQLiteQuery

@Dao
interface MaintenanceDao {
    @RawQuery
    suspend fun checkpoint(query: SupportSQLiteQuery): Int
}

@Database(
    entities = [
        CustomerEntity::class, CentralRateEntity::class, RateHistoryEntity::class,
        BillEntity::class, StandalonePaymentEntity::class, BillChangeLogEntity::class,
        DistributorEntity::class, PurchaseEntity::class, DistributorPaymentEntity::class,
        PurchaseChangeLogEntity::class, StockWastageEntity::class, StockSettingsEntity::class,
        ExpenseEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(AppTypeConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun customerRateDao(): CustomerRateDao
    abstract fun billingDao(): BillingDao
    abstract fun distributorStockDao(): DistributorStockDao
    abstract fun expenseProfitDao(): ExpenseProfitDao
    abstract fun reportsDao(): ReportsDao
    abstract fun maintenanceDao(): MaintenanceDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "dairy_feed_billing.db"
                ).build().also { INSTANCE = it }
            }
        }

        fun closeForRestore() {
            synchronized(this) {
                INSTANCE?.close()
                INSTANCE = null
            }
        }
    }
}