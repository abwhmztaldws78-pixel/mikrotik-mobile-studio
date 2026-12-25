package com.example.data.repository

import com.example.data.db.AppDatabase
import com.example.data.db.AppSettingsEntity
import com.example.data.db.OperationLogEntity
import com.example.data.db.PrintDesignEntity
import com.example.data.db.SavedRouterEntity
import com.example.data.db.VirtualRouterSnapshotEntity
import com.example.data.db.VoucherBatchEntity
import com.example.data.db.VoucherEntity
import com.example.data.db.VoucherTemplateEntity
import com.example.security.LogSanitizer
import com.example.security.SecretCipher
import kotlinx.coroutines.flow.Flow

class AppRepository(
    private val db: AppDatabase,
    private val cipher: SecretCipher
) {
    val savedRouters: Flow<List<SavedRouterEntity>> = db.savedRouterDao().observeAll()
    val snapshots: Flow<List<VirtualRouterSnapshotEntity>> = db.virtualSnapshotDao().observeAllSnapshots()
    val voucherBatches: Flow<List<VoucherBatchEntity>> = db.voucherDao().observeBatches()
    val vouchers: Flow<List<VoucherEntity>> = db.voucherDao().observeAllVouchers()
    val voucherTemplates: Flow<List<VoucherTemplateEntity>> = db.voucherDao().observeTemplates()
    val printDesign: Flow<PrintDesignEntity?> = db.voucherDao().observePrintDesign()
    val operationLogs: Flow<List<OperationLogEntity>> = db.operationLogDao().observeRecent()
    val appSettings: Flow<AppSettingsEntity?> = db.appSettingsDao().observe()

    suspend fun saveRouter(
        existingId: Long = 0,
        name: String,
        host: String,
        port: Int,
        protocol: String,
        username: String,
        plainPassword: String,
        verifyTls: Boolean,
        readOnlyMode: Boolean
    ): Long {
        val encrypted = cipher.encrypt(plainPassword)
        val entity = SavedRouterEntity(
            id = existingId,
            name = name.trim(),
            host = host.trim(),
            port = port,
            protocol = protocol,
            username = username.trim(),
            encryptedPassword = encrypted,
            verifyTls = verifyTls,
            readOnlyMode = readOnlyMode
        )
        val id = db.savedRouterDao().insert(entity)
        log("REAL", "ROUTER", "Saved profile ${entity.name} (${entity.host}:${entity.port})", "OK", "Protocol=${entity.protocol}, TLS=$verifyTls")
        return id
    }

    suspend fun updateRouterMeta(router: SavedRouterEntity, version: String, boardName: String) {
        db.savedRouterDao().update(
            router.copy(
                lastDetectedVersion = version,
                lastBoardName = boardName,
                lastConnectedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getDecryptedPassword(router: SavedRouterEntity): String {
        return runCatching { cipher.decrypt(router.encryptedPassword) }.getOrDefault("")
    }

    suspend fun getRouterById(id: Long): SavedRouterEntity? = db.savedRouterDao().getById(id)

    suspend fun deleteRouter(id: Long) {
        db.savedRouterDao().deleteById(id)
        log("REAL", "ROUTER", "Deleted router profile #$id", "WARN", "Removed from local database")
    }

    suspend fun saveVirtualSnapshot(id: String, name: String, json: String) {
        db.virtualSnapshotDao().saveSnapshot(
            VirtualRouterSnapshotEntity(id = id, routerName = name, jsonPayload = json, updatedAt = System.currentTimeMillis())
        )
    }

    suspend fun getVirtualSnapshot(id: String = "default"): VirtualRouterSnapshotEntity? =
        db.virtualSnapshotDao().getSnapshot(id)

    suspend fun deleteVirtualSnapshot(id: String) {
        db.virtualSnapshotDao().deleteSnapshot(id)
    }

    suspend fun getAllVoucherUsernames(): Set<String> =
        db.voucherDao().getAllUsernames().toSet()

    suspend fun insertVoucherBatchWithCards(
        batch: VoucherBatchEntity,
        cards: List<VoucherEntity>
    ): Pair<Long, Int> {
        val batchId = db.voucherDao().insertBatch(batch)
        val attached = cards.map { it.copy(batchId = batchId) }
        val results = db.voucherDao().insertVouchers(attached)
        val insertedCount = results.count { it != -1L }
        return batchId to insertedCount
    }

    suspend fun updateVoucher(voucher: VoucherEntity) = db.voucherDao().updateVoucher(voucher)

    suspend fun deleteVoucher(voucher: VoucherEntity) = db.voucherDao().deleteVoucher(voucher)

    suspend fun deleteVoucherBatch(batchId: Long) {
        db.voucherDao().deleteVouchersByBatch(batchId)
        db.voucherDao().deleteBatch(batchId)
    }

    suspend fun saveVoucherTemplate(template: VoucherTemplateEntity) {
        db.voucherDao().insertTemplate(template)
    }

    suspend fun deleteVoucherTemplate(template: VoucherTemplateEntity) {
        db.voucherDao().deleteTemplate(template)
    }

    suspend fun seedDefaultTemplatesIfEmpty() {
        if (db.voucherDao().templateCount() > 0) return
        val defaults = listOf(
            VoucherTemplateEntity(
                name = "1 Hour Express",
                profileName = "1H-5M",
                prefix = "HR",
                durationLabel = "1h",
                validityLabel = "1d",
                rateLimit = "2M/5M",
                dataLimitBytes = 500L * 1024 * 1024,
                sharedUsers = 1,
                price = "2",
                passwordLength = 6,
                passwordPattern = "NUMERIC",
                sameUserAndPassword = true
            ),
            VoucherTemplateEntity(
                name = "3 Hours Plus",
                profileName = "3H-8M",
                prefix = "H3",
                durationLabel = "3h",
                validityLabel = "2d",
                rateLimit = "3M/8M",
                dataLimitBytes = 1_500L * 1024 * 1024,
                sharedUsers = 1,
                price = "5",
                passwordLength = 6,
                passwordPattern = "ALPHANUM",
                sameUserAndPassword = false
            ),
            VoucherTemplateEntity(
                name = "1 Day Pass",
                profileName = "1D-10M",
                prefix = "DY",
                durationLabel = "1d",
                validityLabel = "3d",
                rateLimit = "4M/10M",
                dataLimitBytes = 4L * 1024 * 1024 * 1024,
                sharedUsers = 1,
                price = "10",
                passwordLength = 6,
                passwordPattern = "NUMERIC",
                sameUserAndPassword = false
            ),
            VoucherTemplateEntity(
                name = "1 Week Value",
                profileName = "1W-10M",
                prefix = "WK",
                durationLabel = "7d",
                validityLabel = "14d",
                rateLimit = "4M/10M",
                dataLimitBytes = 20L * 1024 * 1024 * 1024,
                sharedUsers = 2,
                price = "35",
                passwordLength = 8,
                passwordPattern = "ALPHANUM",
                sameUserAndPassword = false
            ),
            VoucherTemplateEntity(
                name = "1 Month Home",
                profileName = "1M-20M",
                prefix = "MN",
                durationLabel = "30d",
                validityLabel = "30d",
                rateLimit = "8M/20M",
                dataLimitBytes = 100L * 1024 * 1024 * 1024,
                sharedUsers = 3,
                price = "90",
                passwordLength = 8,
                passwordPattern = "ALPHANUM",
                sameUserAndPassword = false
            ),
            VoucherTemplateEntity(
                name = "5 GB Data Card",
                profileName = "5GB-15M",
                prefix = "GB",
                durationLabel = "7d",
                validityLabel = "30d",
                rateLimit = "5M/15M",
                dataLimitBytes = 5L * 1024 * 1024 * 1024,
                sharedUsers = 1,
                price = "15",
                passwordLength = 7,
                passwordPattern = "ALPHANUM",
                sameUserAndPassword = false
            )
        )
        defaults.forEach { db.voucherDao().insertTemplate(it) }
    }

    suspend fun savePrintDesign(settings: PrintDesignEntity) {
        db.voucherDao().savePrintDesign(settings)
    }

    suspend fun getSettings(): AppSettingsEntity =
        db.appSettingsDao().get() ?: AppSettingsEntity()

    suspend fun saveSettings(settings: AppSettingsEntity) {
        db.appSettingsDao().save(settings)
    }

    suspend fun log(mode: String, category: String, action: String, status: String, details: String) {
        db.operationLogDao().insert(
            OperationLogEntity(
                timestamp = System.currentTimeMillis(),
                mode = mode,
                category = category,
                action = LogSanitizer.sanitize(action),
                status = status,
                details = LogSanitizer.sanitize(details)
            )
        )
    }

    suspend fun clearLogs() = db.operationLogDao().clearAll()
}
