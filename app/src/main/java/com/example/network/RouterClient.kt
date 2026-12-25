package com.example.network

import com.example.domain.model.*

data class RouterConnectionConfig(
    val id: Long = 0,
    val name: String,
    val host: String,
    val port: Int,
    val protocol: RouterProtocol,
    val username: String,
    val password: String,
    val verifyTls: Boolean = true,
    val readOnlyMode: Boolean = false
)

class RouterException(
    message: String,
    val code: String = "ROUTER_ERROR",
    cause: Throwable? = null
) : Exception(message, cause)

data class VoucherPushResult(
    val username: String,
    val success: Boolean,
    val skippedDuplicate: Boolean = false,
    val error: String = ""
)

object RouterCapabilitiesDetector {
    fun detect(versionString: String): RouterCapabilities {
        val clean = versionString.trim()
        val nums = Regex("(\\d+)\\.(\\d+)").find(clean)
        val major = nums?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 6
        val minor = nums?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
        val isV7 = major >= 7
        return RouterCapabilities(
            routerOsVersion = clean,
            majorVersion = major,
            minorVersion = minor,
            supportsRestApi = isV7 && minor >= 1,
            supportsWireGuard = isV7,
            supportsWifiWave2 = isV7 && minor >= 13,
            supportsLayer7 = !isV7 || minor < 18,
            supportsShutdown = true,
            supportsCloudDdns = major >= 6,
            supportsPacketSniffer = true,
            supportsOpenVpn = true,
            supportsPptp = true
        )
    }
}

interface RouterClient {
    suspend fun testConnection(): Result<Pair<RouterDeviceInfo, RouterCapabilities>>
    suspend fun fetchDeviceInfo(): Result<RouterDeviceInfo>
    suspend fun fetchInterfaces(): Result<List<NetworkInterface>>
    suspend fun toggleInterface(id: String, disabled: Boolean): Result<Unit>
    suspend fun fetchIpAddresses(): Result<List<IpAddressEntry>>
    suspend fun fetchHotspotUserProfiles(): Result<List<HotspotUserProfile>>
    suspend fun fetchHotspotUsers(): Result<List<HotspotUser>>
    suspend fun fetchHotspotActive(): Result<List<HotspotActiveSession>>
    suspend fun addHotspotUser(user: HotspotUser): Result<Unit>
    suspend fun removeHotspotActive(id: String): Result<Unit>
    suspend fun fetchFirewallRules(table: FirewallTable): Result<List<FirewallRule>>
    suspend fun fetchSimpleQueues(): Result<List<SimpleQueue>>
    suspend fun fetchLogs(): Result<List<RouterLogEntry>>
    suspend fun runPing(address: String, count: Int = 4): Result<List<DiagnosticPingResult>>
    suspend fun reboot(): Result<Unit>
}
