package com.example.network

import com.example.domain.model.*
import com.example.domain.validation.ValidationUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLHandshakeException

/**
 * RouterOS v7+ REST API client using OkHttp.
 * Security rules:
 * - Enforces default system TLS certificate verification (never trusts all certs).
 * - Never logs Authorization headers or passwords.
 * - Never fabricates mock responses on failure.
 */
class MikroTikRestClient(
    private val config: RouterConnectionConfig
) : RouterClient {

    private val scheme = if (config.protocol == RouterProtocol.REST_HTTPS) "https" else "http"
    private val baseUrl = "$scheme://${config.host}:${config.port}/rest"
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private fun authHeader(): String = Credentials.basic(config.username, config.password)

    private fun buildRequest(path: String): Request.Builder =
        Request.Builder()
            .url("$baseUrl$path")
            .header("Authorization", authHeader())
            .header("Accept", "application/json")

    private suspend fun executeGetArray(path: String): Result<JSONArray> = withContext(Dispatchers.IO) {
        try {
            httpClient.newCall(buildRequest(path).get().build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(mapHttpError(resp.code, body))
                }
                Result.success(if (body.isBlank()) JSONArray() else JSONArray(body))
            }
        } catch (e: SSLHandshakeException) {
            Result.failure(RouterException("TLS certificate verification failed. Install a valid certificate on the router's www-ssl service.", "TLS_ERROR", e))
        } catch (e: IOException) {
            Result.failure(RouterException("Cannot reach ${config.host}:${config.port} — ${e.message ?: "network error"}", "NETWORK_ERROR", e))
        } catch (e: Exception) {
            Result.failure(RouterException("REST parse error: ${e.message}", "PARSE_ERROR", e))
        }
    }

    private suspend fun executeGetObject(path: String): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            httpClient.newCall(buildRequest(path).get().build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(mapHttpError(resp.code, body))
                }
                Result.success(if (body.isBlank()) JSONObject() else JSONObject(body))
            }
        } catch (e: SSLHandshakeException) {
            Result.failure(RouterException("TLS certificate verification failed. Install a valid certificate on the router's www-ssl service.", "TLS_ERROR", e))
        } catch (e: IOException) {
            Result.failure(RouterException("Cannot reach ${config.host}:${config.port} — ${e.message ?: "network error"}", "NETWORK_ERROR", e))
        } catch (e: Exception) {
            Result.failure(RouterException("REST parse error: ${e.message}", "PARSE_ERROR", e))
        }
    }

    private suspend fun executePost(path: String, payload: JSONObject): Result<String> = withContext(Dispatchers.IO) {
        if (config.readOnlyMode) {
            return@withContext Result.failure(RouterException("Connection is in Read-Only mode", "READ_ONLY"))
        }
        try {
            val req = buildRequest(path).post(payload.toString().toRequestBody(jsonMedia)).build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(mapHttpError(resp.code, body))
                }
                Result.success(body)
            }
        } catch (e: SSLHandshakeException) {
            Result.failure(RouterException("TLS certificate verification failed.", "TLS_ERROR", e))
        } catch (e: IOException) {
            Result.failure(RouterException("Network write error: ${e.message}", "NETWORK_ERROR", e))
        }
    }

    private suspend fun executePut(path: String, payload: JSONObject): Result<String> = withContext(Dispatchers.IO) {
        if (config.readOnlyMode) {
            return@withContext Result.failure(RouterException("Connection is in Read-Only mode", "READ_ONLY"))
        }
        try {
            val req = buildRequest(path).put(payload.toString().toRequestBody(jsonMedia)).build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(mapHttpError(resp.code, body))
                }
                Result.success(body)
            }
        } catch (e: Exception) {
            Result.failure(RouterException("Write failed: ${e.message}", "WRITE_ERROR", e))
        }
    }

    private suspend fun executePatch(path: String, payload: JSONObject): Result<Unit> = withContext(Dispatchers.IO) {
        if (config.readOnlyMode) {
            return@withContext Result.failure(RouterException("Connection is in Read-Only mode", "READ_ONLY"))
        }
        try {
            val req = buildRequest(path).patch(payload.toString().toRequestBody(jsonMedia)).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(mapHttpError(resp.code, resp.body?.string().orEmpty()))
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(RouterException("Update failed: ${e.message}", "WRITE_ERROR", e))
        }
    }

    private suspend fun executeDelete(path: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (config.readOnlyMode) {
            return@withContext Result.failure(RouterException("Connection is in Read-Only mode", "READ_ONLY"))
        }
        try {
            val req = buildRequest(path).delete().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(mapHttpError(resp.code, resp.body?.string().orEmpty()))
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(RouterException("Delete failed: ${e.message}", "WRITE_ERROR", e))
        }
    }

    private fun mapHttpError(code: Int, body: String): RouterException {
        val detail = runCatching { JSONObject(body).optString("detail", "") }.getOrDefault("")
            .ifBlank { runCatching { JSONObject(body).optString("message", "") }.getOrDefault("") }
        return when (code) {
            401 -> RouterException("Authentication failed (401). Check username/password and API permissions.", "AUTH_ERROR")
            403 -> RouterException("Access denied (403). Insufficient RouterOS user group privileges.", "FORBIDDEN")
            404 -> RouterException("REST endpoint not found (404). Ensure RouterOS v7.1+ with REST enabled.", "UNSUPPORTED")
            else -> RouterException("Router returned HTTP $code${if (detail.isNotBlank()) ": $detail" else ""}", "HTTP_$code")
        }
    }

    override suspend fun testConnection(): Result<Pair<RouterDeviceInfo, RouterCapabilities>> {
        val infoRes = fetchDeviceInfo()
        return infoRes.map { info -> info to RouterCapabilitiesDetector.detect(info.version) }
    }

    override suspend fun fetchDeviceInfo(): Result<RouterDeviceInfo> {
        val resObj = executeGetObject("/system/resource").getOrElse { return Result.failure(it) }
        val idObj = executeGetObject("/system/identity").getOrNull()
        val version = resObj.optString("version", "unknown")
        return Result.success(
            RouterDeviceInfo(
                identity = idObj?.optString("name", config.name) ?: config.name,
                boardName = resObj.optString("board-name", "MikroTik"),
                architecture = resObj.optString("architecture-name", ""),
                version = version,
                uptimeSeconds = ValidationUtils.parseDurationSeconds(resObj.optString("uptime", "0s")),
                cpuLoadPercent = resObj.optString("cpu-load", "0").toIntOrNull() ?: 0,
                freeMemoryBytes = resObj.optString("free-memory", "0").toLongOrNull() ?: 0L,
                totalMemoryBytes = resObj.optString("total-memory", "0").toLongOrNull() ?: 1L,
                freeHddBytes = resObj.optString("free-hdd-space", "0").toLongOrNull() ?: 0L,
                totalHddBytes = resObj.optString("total-hdd-space", "0").toLongOrNull() ?: 1L,
                licenseLevel = resObj.optString("platform", "RouterOS")
            )
        )
    }

    override suspend fun fetchInterfaces(): Result<List<NetworkInterface>> =
        executeGetArray("/interface").map { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val t = o.optString("type", "ether")
                NetworkInterface(
                    id = o.optString(".id", "if-$i"),
                    name = o.optString("name"),
                    type = when {
                        t.contains("wlan") || t.contains("wifi") -> InterfaceType.WIRELESS
                        t.contains("vlan") -> InterfaceType.VLAN
                        t.contains("bridge") -> InterfaceType.BRIDGE
                        t.contains("bond") -> InterfaceType.BONDING
                        t.contains("gre") -> InterfaceType.GRE
                        t.contains("wireguard") -> InterfaceType.WIREGUARD
                        t.contains("pppoe") -> InterfaceType.PPPOE
                        else -> InterfaceType.ETHERNET
                    },
                    macAddress = o.optString("mac-address", ""),
                    mtu = o.optString("actual-mtu", o.optString("mtu", "1500")).toIntOrNull() ?: 1500,
                    running = o.optString("running", "false") == "true",
                    disabled = o.optString("disabled", "false") == "true",
                    rxBytes = o.optString("rx-byte", "0").toLongOrNull() ?: 0L,
                    txBytes = o.optString("tx-byte", "0").toLongOrNull() ?: 0L,
                    comment = o.optString("comment", "")
                )
            }
        }

    override suspend fun toggleInterface(id: String, disabled: Boolean): Result<Unit> =
        executePatch("/interface/$id", JSONObject().put("disabled", disabled.toString()))

    override suspend fun fetchIpAddresses(): Result<List<IpAddressEntry>> =
        executeGetArray("/ip/address").map { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                IpAddressEntry(
                    id = o.optString(".id", "ip-$i"),
                    address = o.optString("address"),
                    network = o.optString("network"),
                    interfaceName = o.optString("interface"),
                    dynamic = o.optString("dynamic") == "true",
                    disabled = o.optString("disabled") == "true",
                    comment = o.optString("comment", "")
                )
            }
        }

    override suspend fun fetchHotspotUserProfiles(): Result<List<HotspotUserProfile>> =
        executeGetArray("/ip/hotspot/user/profile").map { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                HotspotUserProfile(
                    id = o.optString(".id", "up-$i"),
                    name = o.optString("name"),
                    rateLimit = o.optString("rate-limit", "unlimited"),
                    sharedUsers = o.optString("shared-users", "1").toIntOrNull() ?: 1,
                    sessionTimeout = o.optString("session-timeout", ""),
                    idleTimeout = o.optString("idle-timeout", "")
                )
            }
        }

    override suspend fun fetchHotspotUsers(): Result<List<HotspotUser>> =
        executeGetArray("/ip/hotspot/user").map { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                HotspotUser(
                    id = o.optString(".id", "hu-$i"),
                    name = o.optString("name"),
                    password = "", // never echo stored passwords in listings
                    profileName = o.optString("profile", "default"),
                    serverName = o.optString("server", "all"),
                    limitUptime = o.optString("limit-uptime", ""),
                    limitBytesTotal = o.optString("limit-bytes-total", "0").toLongOrNull() ?: 0L,
                    bytesIn = o.optString("bytes-in", "0").toLongOrNull() ?: 0L,
                    bytesOut = o.optString("bytes-out", "0").toLongOrNull() ?: 0L,
                    disabled = o.optString("disabled") == "true",
                    status = if (o.optString("disabled") == "true") "disabled" else "unused",
                    comment = o.optString("comment", "")
                )
            }
        }

    override suspend fun fetchHotspotActive(): Result<List<HotspotActiveSession>> =
        executeGetArray("/ip/hotspot/active").map { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                HotspotActiveSession(
                    id = o.optString(".id", "ha-$i"),
                    user = o.optString("user"),
                    address = o.optString("address"),
                    macAddress = o.optString("mac-address"),
                    serverName = o.optString("server"),
                    profileName = "",
                    uptimeSeconds = ValidationUtils.parseDurationSeconds(o.optString("uptime", "0s")),
                    bytesIn = o.optString("bytes-in", "0").toLongOrNull() ?: 0L,
                    bytesOut = o.optString("bytes-out", "0").toLongOrNull() ?: 0L,
                    rxBps = 0L,
                    txBps = 0L,
                    loginBy = o.optString("login-by", "")
                )
            }
        }

    override suspend fun addHotspotUser(user: HotspotUser): Result<Unit> {
        val payload = JSONObject().apply {
            put("name", user.name)
            put("password", user.password)
            put("profile", user.profileName)
            if (user.serverName.isNotBlank()) put("server", user.serverName)
            if (user.limitUptime.isNotBlank()) put("limit-uptime", user.limitUptime)
            if (user.limitBytesTotal > 0L) put("limit-bytes-total", user.limitBytesTotal.toString())
            if (user.comment.isNotBlank()) put("comment", user.comment)
        }
        return executePut("/ip/hotspot/user", payload).map { Unit }
    }

    override suspend fun removeHotspotActive(id: String): Result<Unit> =
        executeDelete("/ip/hotspot/active/$id")

    override suspend fun fetchFirewallRules(table: FirewallTable): Result<List<FirewallRule>> {
        val path = when (table) {
            FirewallTable.FILTER -> "/ip/firewall/filter"
            FirewallTable.NAT -> "/ip/firewall/nat"
            FirewallTable.MANGLE -> "/ip/firewall/mangle"
            FirewallTable.RAW -> "/ip/firewall/raw"
        }
        return executeGetArray(path).map { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                FirewallRule(
                    id = o.optString(".id", "fw-$i"),
                    table = table,
                    order = i + 1,
                    chain = o.optString("chain"),
                    action = o.optString("action"),
                    protocol = o.optString("protocol", ""),
                    srcAddress = o.optString("src-address", ""),
                    dstAddress = o.optString("dst-address", ""),
                    dstPort = o.optString("dst-port", ""),
                    inInterface = o.optString("in-interface", ""),
                    outInterface = o.optString("out-interface", ""),
                    packets = o.optString("packets", "0").toLongOrNull() ?: 0L,
                    bytes = o.optString("bytes", "0").toLongOrNull() ?: 0L,
                    disabled = o.optString("disabled") == "true",
                    comment = o.optString("comment", "")
                )
            }
        }
    }

    override suspend fun fetchSimpleQueues(): Result<List<SimpleQueue>> =
        executeGetArray("/queue/simple").map { arr ->
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val maxLimit = o.optString("max-limit", "0/0").split("/")
                SimpleQueue(
                    id = o.optString(".id", "q-$i"),
                    name = o.optString("name"),
                    target = o.optString("target"),
                    maxLimitUpload = maxLimit.getOrElse(0) { "0" },
                    maxLimitDownload = maxLimit.getOrElse(1) { "0" },
                    priority = o.optString("priority", "8/8"),
                    dynamic = o.optString("dynamic") == "true",
                    disabled = o.optString("disabled") == "true",
                    comment = o.optString("comment", "")
                )
            }
        }

    override suspend fun fetchLogs(): Result<List<RouterLogEntry>> =
        executeGetArray("/log").map { arr ->
            (0 until arr.length()).reversed().take(80).mapIndexed { idx, i ->
                val o = arr.getJSONObject(i)
                val topics = o.optString("topics", "info")
                val severity = when {
                    topics.contains("error") -> "error"
                    topics.contains("warning") -> "warning"
                    topics.contains("critical") -> "critical"
                    else -> "info"
                }
                RouterLogEntry(
                    id = o.optString(".id", "lg-$idx"),
                    time = o.optString("time"),
                    topics = topics,
                    severity = severity,
                    message = o.optString("message")
                )
            }
        }

    override suspend fun runPing(address: String, count: Int): Result<List<DiagnosticPingResult>> =
        withContext(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put("address", address)
                    put("count", count.coerceIn(1, 10).toString())
                }
                val req = buildRequest("/tool/ping").post(payload.toString().toRequestBody(jsonMedia)).build()
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) return@withContext Result.failure(mapHttpError(resp.code, body))
                    val arr = JSONArray(body)
                    val out = (0 until arr.length()).map { i ->
                        val o = arr.getJSONObject(i)
                        val timeStr = o.optString("time", "0ms")
                        val ms = Regex("(\\d+(?:\\.\\d+)?)").find(timeStr)?.value?.toDoubleOrNull() ?: 0.0
                        DiagnosticPingResult(
                            seq = o.optString("seq", "$i").toIntOrNull() ?: i,
                            host = o.optString("host", address),
                            size = o.optString("size", "0").toIntOrNull() ?: 0,
                            ttl = o.optString("ttl", "0").toIntOrNull() ?: 0,
                            timeMs = ms,
                            status = o.optString("status", if (ms > 0) "echo reply" else "timeout")
                        )
                    }
                    Result.success(out)
                }
            } catch (e: Exception) {
                Result.failure(RouterException("Ping failed: ${e.message}", "PING_ERROR", e))
            }
        }

    override suspend fun reboot(): Result<Unit> =
        executePost("/system/reboot", JSONObject()).map { Unit }
}
