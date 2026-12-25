package com.example.domain.model

enum class AppLanguage(val code: String) { AR("ar"), EN("en") }
enum class AppThemeMode { DARK, LIGHT }
enum class OperatingMode { VIRTUAL, REAL }

enum class RouterProtocol(val defaultPort: Int, val isEncrypted: Boolean, val label: String) {
    REST_HTTPS(443, true, "REST API (HTTPS)"),
    API_SSL(8729, true, "API-SSL (TLS)"),
    REST_HTTP(80, false, "REST API (HTTP)"),
    API_TCP(8728, false, "RouterOS API (TCP)")
}

data class RouterCapabilities(
    val routerOsVersion: String = "",
    val majorVersion: Int = 7,
    val minorVersion: Int = 15,
    val supportsRestApi: Boolean = true,
    val supportsWireGuard: Boolean = true,
    val supportsWifiWave2: Boolean = true,
    val supportsLayer7: Boolean = true,
    val supportsShutdown: Boolean = true,
    val supportsCloudDdns: Boolean = true,
    val supportsPacketSniffer: Boolean = true,
    val supportsOpenVpn: Boolean = true,
    val supportsPptp: Boolean = true
)

data class RouterDeviceInfo(
    val identity: String = "MT-Virtual-GW",
    val boardName: String = "RB5009UG+S+IN (Sim)",
    val architecture: String = "arm64",
    val version: String = "7.15.3 (stable)",
    val uptimeSeconds: Long = 3_624,
    val cpuLoadPercent: Int = 14,
    val freeMemoryBytes: Long = 742_000_000L,
    val totalMemoryBytes: Long = 1_073_741_824L,
    val freeHddBytes: Long = 890_000_000L,
    val totalHddBytes: Long = 1_073_741_824L,
    val voltage: String = "24.1V",
    val temperatureC: Int = 41,
    val licenseLevel: String = "Level 5 (Sim)",
    val serialNumber: String = "VIRT-0001-2026"
)

data class NetworkInterface(
    val id: String,
    val name: String,
    val type: InterfaceType,
    val macAddress: String,
    val mtu: Int = 1500,
    val running: Boolean = true,
    val disabled: Boolean = false,
    val rxBps: Long = 0L,
    val txBps: Long = 0L,
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val interfaceList: String = "LAN",
    val vlanId: Int? = null,
    val parentInterface: String? = null,
    val remoteAddress: String? = null,
    val comment: String = ""
)

enum class InterfaceType(val label: String) {
    ETHERNET("ether"),
    WIRELESS("wifi"),
    VLAN("vlan"),
    BRIDGE("bridge"),
    BONDING("bonding"),
    GRE("gre-tunnel"),
    PPPOE("pppoe-out"),
    WIREGUARD("wireguard")
}

data class BridgeEntry(
    val id: String,
    val name: String,
    val stpMode: String = "rstp",
    val vlanFiltering: Boolean = false,
    val mtu: Int = 1500,
    val macAddress: String,
    val running: Boolean = true,
    val disabled: Boolean = false,
    val comment: String = ""
)

data class BridgePort(
    val id: String,
    val bridgeName: String,
    val interfaceName: String,
    val pvid: Int = 1,
    val pathCost: Int = 10,
    val priority: String = "0x80",
    val role: String = "designated-port",
    val forwarding: Boolean = true,
    val disabled: Boolean = false
)

data class IpAddressEntry(
    val id: String,
    val address: String, // CIDR e.g. 192.168.88.1/24
    val network: String,
    val interfaceName: String,
    val dynamic: Boolean = false,
    val disabled: Boolean = false,
    val comment: String = ""
)

data class IpPoolEntry(
    val id: String,
    val name: String,
    val ranges: String, // e.g. 192.168.88.10-192.168.88.254
    val nextPool: String = ""
)

data class DhcpClientEntry(
    val id: String,
    val interfaceName: String,
    val addDefaultRoute: Boolean = true,
    val usePeerDns: Boolean = true,
    val status: String = "bound",
    val assignedAddress: String = "203.0.113.42/24",
    val gateway: String = "203.0.113.1",
    val disabled: Boolean = false
)

data class DhcpServerEntry(
    val id: String,
    val name: String,
    val interfaceName: String,
    val addressPool: String,
    val leaseTime: String = "1d",
    val disabled: Boolean = false
)

data class DhcpNetworkEntry(
    val id: String,
    val address: String,
    val gateway: String,
    val dnsServers: String = "1.1.1.1,8.8.8.8"
)

data class DhcpLeaseEntry(
    val id: String,
    val address: String,
    val macAddress: String,
    val hostName: String,
    val serverName: String,
    val status: String = "bound",
    val expiresAfter: String = "23:45:10",
    val dynamic: Boolean = true
)

data class DnsConfig(
    val servers: String = "1.1.1.1,8.8.8.8",
    val allowRemoteRequests: Boolean = true,
    val cacheSizeKb: Int = 2048,
    val cacheUsedKb: Int = 412,
    val staticRecords: List<DnsStaticRecord> = emptyList()
)

data class DnsStaticRecord(
    val id: String,
    val name: String,
    val address: String,
    val ttl: String = "1d"
)

data class ArpEntry(
    val id: String,
    val address: String,
    val macAddress: String,
    val interfaceName: String,
    val dynamic: Boolean = true,
    val complete: Boolean = true
)

data class RouteEntry(
    val id: String,
    val dstAddress: String,
    val gateway: String,
    val distance: Int = 1,
    val routingTable: String = "main",
    val active: Boolean = true,
    val dynamic: Boolean = false,
    val disabled: Boolean = false,
    val comment: String = ""
)

data class NeighborEntry(
    val id: String,
    val identity: String,
    val address: String,
    val macAddress: String,
    val interfaceName: String,
    val platform: String = "MikroTik",
    val version: String = "7.15.3"
)

enum class FirewallTable(val label: String) {
    FILTER("Filter"),
    NAT("NAT"),
    MANGLE("Mangle"),
    RAW("Raw")
}

data class FirewallRule(
    val id: String,
    val table: FirewallTable,
    val order: Int,
    val chain: String,
    val action: String,
    val protocol: String = "",
    val srcAddress: String = "",
    val dstAddress: String = "",
    val dstPort: String = "",
    val inInterface: String = "",
    val outInterface: String = "",
    val packets: Long = 0L,
    val bytes: Long = 0L,
    val disabled: Boolean = false,
    val comment: String = ""
)

data class AddressListEntry(
    val id: String,
    val listName: String,
    val address: String,
    val timeout: String = "",
    val comment: String = ""
)

data class TrackedConnection(
    val id: String,
    val protocol: String,
    val srcAddress: String,
    val dstAddress: String,
    val replyDstAddress: String,
    val state: String,
    val timeout: String,
    val origBytes: Long,
    val replBytes: Long
)

data class SimpleQueue(
    val id: String,
    val name: String,
    val target: String,
    val maxLimitUpload: String,   // e.g. "2M"
    val maxLimitDownload: String, // e.g. "5M"
    val burstLimitUpload: String = "",
    val burstLimitDownload: String = "",
    val priority: String = "8/8",
    val currentUploadBps: Long = 0L,
    val currentDownloadBps: Long = 0L,
    val totalUploadBytes: Long = 0L,
    val totalDownloadBytes: Long = 0L,
    val dynamic: Boolean = false,
    val disabled: Boolean = false,
    val comment: String = ""
)

data class QueueTypeEntry(
    val id: String,
    val name: String,
    val kind: String, // pcq, sfq, fq-codel, pfifo
    val rateLimit: String = "",
    val classifier: String = ""
)

data class QueueTreeEntry(
    val id: String,
    val name: String,
    val parent: String,
    val packetMark: String,
    val queueType: String,
    val maxLimit: String,
    val priority: Int = 8,
    val disabled: Boolean = false
)

data class HotspotServer(
    val id: String,
    val name: String,
    val interfaceName: String,
    val addressPool: String,
    val profileName: String,
    val idleTimeout: String = "5m",
    val keepaliveTimeout: String = "2m",
    val disabled: Boolean = false
)

data class HotspotServerProfile(
    val id: String,
    val name: String,
    val hotspotAddress: String,
    val dnsName: String,
    val loginBy: String = "http-chap,http-pap,cookie",
    val htmlDirectory: String = "hotspot",
    val httpCookieLifetime: String = "3d",
    val useHttps: Boolean = false
)

data class HotspotUserProfile(
    val id: String,
    val name: String,
    val rateLimit: String, // e.g. "2M/5M" (up/down)
    val sharedUsers: Int = 1,
    val sessionTimeout: String = "1h",
    val validity: String = "1d",
    val dataLimitBytes: Long = 0L, // 0 = unlimited
    val idleTimeout: String = "5m",
    val price: String = "",
    val comment: String = ""
)

data class HotspotUser(
    val id: String,
    val name: String,
    val password: String,
    val profileName: String,
    val serverName: String = "all",
    val limitUptime: String = "",
    val limitBytesTotal: Long = 0L,
    val uptimeUsedSeconds: Long = 0L,
    val bytesIn: Long = 0L,
    val bytesOut: Long = 0L,
    val status: String = "unused", // unused, active, expired, disabled
    val batchName: String = "",
    val disabled: Boolean = false,
    val comment: String = ""
)

data class HotspotActiveSession(
    val id: String,
    val user: String,
    val address: String,
    val macAddress: String,
    val serverName: String,
    val profileName: String,
    val uptimeSeconds: Long,
    val bytesIn: Long,
    val bytesOut: Long,
    val rxBps: Long,
    val txBps: Long,
    val loginBy: String = "http-chap"
)

data class HotspotHost(
    val id: String,
    val macAddress: String,
    val address: String,
    val toAddress: String,
    val serverName: String,
    val authorized: Boolean,
    val bypassed: Boolean
)

data class HotspotCookie(
    val id: String,
    val user: String,
    val macAddress: String,
    val expiresIn: String
)

data class IpBindingEntry(
    val id: String,
    val macAddress: String,
    val address: String = "",
    val type: String = "bypassed", // bypassed, blocked, regular
    val serverName: String = "all",
    val comment: String = ""
)

data class WalledGardenEntry(
    val id: String,
    val dstHost: String,
    val dstPort: String = "",
    val action: String = "allow",
    val comment: String = ""
)

data class HotspotLoginPageSettings(
    val networkTitle: String = "SkyNet Wi-Fi",
    val welcomeMessage: String = "Enter your voucher code to connect",
    val supportPhone: String = "+966 50 000 0000",
    val accentHex: String = "#00A8E8",
    val showTrialButton: Boolean = false,
    val showQrScannerHint: Boolean = true
)

data class PppProfile(
    val id: String,
    val name: String,
    val localAddress: String,
    val remoteAddress: String,
    val rateLimit: String,
    val dnsServer: String = "1.1.1.1"
)

data class PppSecret(
    val id: String,
    val name: String,
    val password: String,
    val service: String = "pppoe", // pppoe, l2tp, sstp, pptp, any
    val profileName: String,
    val remoteAddress: String = "",
    val disabled: Boolean = false,
    val comment: String = ""
)

data class PppActiveSession(
    val id: String,
    val name: String,
    val service: String,
    val callerId: String,
    val address: String,
    val uptimeSeconds: Long,
    val rxBps: Long,
    val txBps: Long
)

data class PppoeServerEntry(
    val id: String,
    val serviceName: String,
    val interfaceName: String,
    val defaultProfile: String,
    val maxMtu: Int = 1492,
    val authMethods: String = "mschap2,chap",
    val disabled: Boolean = false
)

data class WirelessInterface(
    val id: String,
    val name: String,
    val mode: String = "ap-bridge",
    val ssid: String,
    val password: String,
    val securityProfile: String = "wpa2-psk",
    val band: String = "5ghz-ax",
    val frequencyMhz: Int = 5180,
    val channelWidth: String = "80mhz",
    val txPowerDbm: Int = 20,
    val disabled: Boolean = false
)

data class WirelessClient(
    val id: String,
    val interfaceName: String,
    val macAddress: String,
    val signalDbm: Int,
    val txRate: String,
    val rxRate: String,
    val uptime: String
)

data class WirelessAccessRule(
    val id: String,
    val macAddress: String,
    val interfaceName: String,
    val authentication: Boolean = true,
    val forwarding: Boolean = true,
    val comment: String = ""
)

data class VpnTunnel(
    val id: String,
    val name: String,
    val type: String, // WireGuard, IPsec, L2TP, SSTP, OpenVPN
    val role: String, // Server, Client
    val endpoint: String,
    val listenPort: Int,
    val localAddress: String,
    val publicKeyPreview: String = "",
    val status: String = "up", // up, down, connecting
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val disabled: Boolean = false
)

data class RouterPackage(
    val name: String,
    val version: String,
    val buildTime: String = "2026-06-15",
    val disabled: Boolean = false
)

data class RouterUserAccount(
    val id: String,
    val name: String,
    val group: String,
    val allowedAddress: String = "",
    val disabled: Boolean = false
)

data class RouterCertEntry(
    val id: String,
    val name: String,
    val commonName: String,
    val keySize: Int = 2048,
    val expiresAt: String,
    val trusted: Boolean = true
)

data class RouterLogEntry(
    val id: String,
    val time: String,
    val topics: String,
    val severity: String, // info, warning, error, critical
    val message: String
)

data class SchedulerEntry(
    val id: String,
    val name: String,
    val interval: String,
    val nextRun: String,
    val onEvent: String,
    val runCount: Int = 0,
    val disabled: Boolean = false
)

data class ScriptEntry(
    val id: String,
    val name: String,
    val policy: String = "read,write",
    val source: String,
    val runCount: Int = 0,
    val lastStarted: String = "never"
)

data class RouterFileEntry(
    val id: String,
    val name: String,
    val type: String,
    val sizeBytes: Long,
    val createdAt: String
)

data class TrafficSample(
    val timestampMs: Long,
    val rxBps: Long,
    val txBps: Long
)

data class DiagnosticPingResult(
    val seq: Int,
    val host: String,
    val size: Int,
    val ttl: Int,
    val timeMs: Double,
    val status: String
)

data class TracerouteHop(
    val hop: Int,
    val address: String,
    val avgMs: Double,
    val lossPercent: Int,
    val label: String
)

data class TorchEntry(
    val srcAddress: String,
    val dstAddress: String,
    val protocol: String,
    val rxBps: Long,
    val txBps: Long
)

data class ScanEntry(
    val address: String,
    val macAddress: String,
    val identity: String,
    val responseMs: Int
)

data class NetwatchEntry(
    val id: String,
    val host: String,
    val interval: String,
    val timeoutMs: Int,
    val status: String, // up, down
    val lastRttMs: Double
)
