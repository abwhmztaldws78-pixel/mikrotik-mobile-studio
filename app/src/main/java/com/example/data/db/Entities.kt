package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "saved_routers")
data class SavedRouterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val host: String,
    val port: Int,
    val protocol: String, // REST_HTTPS, API_SSL, REST_HTTP, API_TCP
    val username: String,
    val encryptedPassword: String,
    val verifyTls: Boolean = true,
    val readOnlyMode: Boolean = false,
    val lastDetectedVersion: String = "",
    val lastBoardName: String = "",
    val lastConnectedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "virtual_router_snapshots")
data class VirtualRouterSnapshotEntity(
    @PrimaryKey val id: String = "default",
    val routerName: String,
    val jsonPayload: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "voucher_batches")
data class VoucherBatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val profileName: String,
    val prefix: String,
    val count: Int,
    val durationLabel: String,
    val rateLimit: String,
    val dataLimitBytes: Long,
    val price: String,
    val sharedUsers: Int,
    val targetMode: String, // VIRTUAL or REAL
    val targetRouterId: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "vouchers")
data class VoucherEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val batchId: Long,
    val batchName: String,
    val username: String,
    val password: String,
    val profileName: String,
    val durationLabel: String,
    val validityLabel: String,
    val rateLimit: String,
    val dataLimitBytes: Long,
    val sharedUsers: Int,
    val price: String,
    val status: String, // UNUSED, ACTIVE, EXPIRED, DISABLED
    val routerSyncState: String, // LOCAL_ONLY, SYNCED, FAILED
    val syncError: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long? = null,
    val usedAt: Long? = null
)

@Entity(tableName = "voucher_templates")
data class VoucherTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val profileName: String,
    val prefix: String,
    val durationLabel: String,
    val validityLabel: String,
    val rateLimit: String,
    val dataLimitBytes: Long,
    val sharedUsers: Int,
    val price: String,
    val passwordLength: Int,
    val passwordPattern: String, // NUMERIC, ALPHANUM, ALPHA_LOWER, ALPHA_UPPER
    val sameUserAndPassword: Boolean
)

@Entity(tableName = "print_design_settings")
data class PrintDesignEntity(
    @PrimaryKey val id: Int = 1,
    val networkName: String = "SkyNet Wi-Fi",
    val subtitle: String = "High-Speed Hotspot",
    val showLogoBadge: Boolean = true,
    val showQrCode: Boolean = true,
    val showPrice: Boolean = true,
    val showSpeed: Boolean = true,
    val showDataLimit: Boolean = true,
    val cardsPerPage: Int = 12,
    val cardSize: String = "STANDARD", // COMPACT, STANDARD, LARGE
    val accentHex: String = "#00A8E8"
)

@Entity(tableName = "operation_logs")
data class OperationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val mode: String, // VIRTUAL, REAL, SYSTEM
    val category: String,
    val action: String,
    val status: String, // OK, WARN, ERROR
    val details: String
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val language: String = "ar",
    val themeMode: String = "DARK",
    val operatingMode: String = "VIRTUAL",
    val activeRouterId: Long? = null
)
