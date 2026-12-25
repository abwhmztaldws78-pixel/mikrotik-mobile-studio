package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedRouterDao {
    @Query("SELECT * FROM saved_routers ORDER BY lastConnectedAt DESC, createdAt DESC")
    fun observeAll(): Flow<List<SavedRouterEntity>>

    @Query("SELECT * FROM saved_routers WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SavedRouterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(router: SavedRouterEntity): Long

    @Update
    suspend fun update(router: SavedRouterEntity)

    @Query("DELETE FROM saved_routers WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface VirtualSnapshotDao {
    @Query("SELECT * FROM virtual_router_snapshots WHERE id = :id LIMIT 1")
    suspend fun getSnapshot(id: String = "default"): VirtualRouterSnapshotEntity?

    @Query("SELECT * FROM virtual_router_snapshots ORDER BY updatedAt DESC")
    fun observeAllSnapshots(): Flow<List<VirtualRouterSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSnapshot(snapshot: VirtualRouterSnapshotEntity)

    @Query("DELETE FROM virtual_router_snapshots WHERE id = :id")
    suspend fun deleteSnapshot(id: String)
}

@Dao
interface VoucherDao {
    @Query("SELECT * FROM voucher_batches ORDER BY createdAt DESC")
    fun observeBatches(): Flow<List<VoucherBatchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatch(batch: VoucherBatchEntity): Long

    @Query("DELETE FROM voucher_batches WHERE id = :batchId")
    suspend fun deleteBatch(batchId: Long)

    @Query("SELECT * FROM vouchers ORDER BY createdAt DESC, id DESC")
    fun observeAllVouchers(): Flow<List<VoucherEntity>>

    @Query("SELECT * FROM vouchers WHERE batchId = :batchId ORDER BY id ASC")
    fun observeVouchersByBatch(batchId: Long): Flow<List<VoucherEntity>>

    @Query("SELECT username FROM vouchers")
    suspend fun getAllUsernames(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertVouchers(vouchers: List<VoucherEntity>): List<Long>

    @Update
    suspend fun updateVoucher(voucher: VoucherEntity)

    @Delete
    suspend fun deleteVoucher(voucher: VoucherEntity)

    @Query("DELETE FROM vouchers WHERE batchId = :batchId")
    suspend fun deleteVouchersByBatch(batchId: Long)

    @Query("SELECT * FROM voucher_templates ORDER BY id ASC")
    fun observeTemplates(): Flow<List<VoucherTemplateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplate(template: VoucherTemplateEntity): Long

    @Delete
    suspend fun deleteTemplate(template: VoucherTemplateEntity)

    @Query("SELECT COUNT(*) FROM voucher_templates")
    suspend fun templateCount(): Int

    @Query("SELECT * FROM print_design_settings WHERE id = 1")
    fun observePrintDesign(): Flow<PrintDesignEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePrintDesign(settings: PrintDesignEntity)
}

@Dao
interface OperationLogDao {
    @Query("SELECT * FROM operation_logs ORDER BY timestamp DESC LIMIT 250")
    fun observeRecent(): Flow<List<OperationLogEntity>>

    @Insert
    suspend fun insert(log: OperationLogEntity)

    @Query("DELETE FROM operation_logs")
    suspend fun clearAll()
}

@Dao
interface AppSettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observe(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE id = 1")
    suspend fun get(): AppSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(settings: AppSettingsEntity)
}
