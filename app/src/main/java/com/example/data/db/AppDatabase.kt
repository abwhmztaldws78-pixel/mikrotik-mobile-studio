package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SavedRouterEntity::class,
        VirtualRouterSnapshotEntity::class,
        VoucherBatchEntity::class,
        VoucherEntity::class,
        VoucherTemplateEntity::class,
        PrintDesignEntity::class,
        OperationLogEntity::class,
        AppSettingsEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun savedRouterDao(): SavedRouterDao
    abstract fun virtualSnapshotDao(): VirtualSnapshotDao
    abstract fun voucherDao(): VoucherDao
    abstract fun operationLogDao(): OperationLogDao
    abstract fun appSettingsDao(): AppSettingsDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "mikrotik_mobile_studio.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
