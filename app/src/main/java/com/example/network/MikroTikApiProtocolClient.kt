package com.example.network

import com.example.domain.model.*
import com.example.domain.validation.ValidationUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocketFactory

/**
 * Native binary RouterOS API / API-SSL protocol client (ports 8728 / 8729).
 * Uses strict default system SSLSocketFactory for API-SSL. Never trusts all certs.
 * Supports RouterOS v6.43+ and v7+ plaintext-over-TLS login authentication.
 */
class MikroTikApiProtocolClient(
    private val config: RouterConnectionConfig
) : RouterClient {

    private suspend fun <T> withSession(block: (suspend (InputStream, OutputStream) -> T)): Result<T> =
        withContext(Dispatchers.IO) {
            var socket: Socket? = null
            try {
                socket = if (config.protocol == RouterProtocol.API_SSL) {
                    val sslSocket = SSLSocketFactory.getDefault().createSocket()
                    sslSocket.connect(InetSocketAddress(config.host, config.port), 7000)
                    sslSocket.soTimeout = 10000
                    sslSocket
                } else {
                    Socket().apply {
                        connect(InetSocketAddress(config.host, config.port), 7000)
                        soTimeout = 10000
                    }
                }
                val input = socket.getInputStream()
                val output = socket.getOutputStream()

                writeSentence(output, listOf("/login", "=name=${config.username}", "=password=${config.password}"))
                val loginReply = readReply(input)
                val trap = loginReply.firstOrNull { it.startsWith("!trap") || it.startsWith("!fatal") }
                if (trap != null) {
                    return@withContext Result.failure(RouterException("RouterOS API login rejected: $trap", "AUTH_ERROR"))
                }
                Result.success(block(input, output))
            } catch (e: SSLHandshakeException) {
                Result.failure(RouterException("API-SSL TLS certificate verification failed.", "TLS_ERROR", e))
            } catch (e: Exception) {
                Result.failure(RouterException("API connection error (${config.host}:${config.port}): ${e.message}", "NETWORK_ERROR", e))
            } finally {
                runCatching { socket?.close() }
            }
        }

    private fun executeCommand(input: InputStream, output: OutputStream, words: List<String>): List<Map<String, String>> {
        writeSentence(output, words)
        val rows = mutableListOf<Map<String, String>>()
        while (true) {
            val sentence = readSentence(input)
            if (sentence.isEmpty()) break
            val header = sentence[0]
            if (header == "!done") break
            if (header == "!trap" || header == "!fatal") {
                val msg = sentence.find { it.startsWith("=message=") }?.removePrefix("=message=") ?: header
                throw RouterException("RouterOS API error: $msg", "API_TRAP")
            }
            if (header == "!re") {
                val map = mutableMapOf<String, String>()
                for (w in sentence.drop(1)) {
                    if (w.startsWith("=")) {
                        val eq = w.indexOf('=', 1)
                        if (eq > 1) map[w.substring(1, eq)] = w.substring(eq + 1)
                    }
                }
                rows += map
            }
        }
        return rows
    }

    private fun writeSentence(out: OutputStream, words: List<String>) {
        for (word in words) {
            val bytes = word.toByteArray(Charsets.UTF_8)
            writeLength(out, bytes.size)
            out.write(bytes)
        }
        out.write(0)
        out.flush()
    }

    private fun writeLength(out: OutputStream, len: Int) {
        when {
            len < 0x80 -> out.write(len)
            len < 0x4000 -> {
                out.write((len shr 8) or 0x80)
                out.write(len and 0xFF)
            }
            len < 0x200000 -> {
                out.write((len shr 16) or 0xC0)
                out.write((len shr 8) and 0xFF)
                out.write(len and 0xFF)
            }
            len < 0x10000000 -> {
                out.write((len shr 24) or 0xE0)
                out.write((len shr 16) and 0xFF)
                out.write((len shr 8) and 0xFF)
                out.write(len and 0xFF)
            }
            else -> {
                out.write(0xF0)
                out.write((len shr 24) and 0xFF)
                out.write((len shr 16) and 0xFF)
                out.write((len shr 8) and 0xFF)
                out.write(len and 0xFF)
            }
        }
    }

    private fun readLength(input: InputStream): Int {
        val c1 = input.read()
        if (c1 < 0) return -1
        return when {
            (c1 and 0x80) == 0 -> c1
            (c1 and 0xC0) == 0x80 -> ((c1 and 0x3F) shl 8) or input.read()
            (c1 and 0xE0) == 0xC0 -> ((c1 and 0x1F) shl 16) or (input.read() shl 8) or input.read()
            (c1 and 0xF0) == 0xE0 -> ((c1 and 0x0F) shl 24) or (input.read() shl 16) or (input.read() shl 8) or input.read()
            else -> (input.read() shl 24) or (input.read() shl 16) or (input.read() shl 8) or input.read()
        }
    }

    private fun readSentence(input: InputStream): List<String> {
        val words = mutableListOf<String>()
        while (true) {
            val len = readLength(input)
            if (len <= 0) break
            val buf = ByteArray(len)
            var read = 0
            while (read < len) {
                val n = input.read(buf, read, len - read)
                if (n < 0) break
                read += n
            }
            words += String(buf, 0, read, Charsets.UTF_8)
        }
        return words
    }

    private fun readReply(input: InputStream): List<String> {
        val all = mutableListOf<String>()
        while (true) {
            val s = readSentence(input)
            if (s.isEmpty()) break
            all += s
            if (s[0] == "!done" || s[0] == "!fatal") break
        }
        return all
    }

    override suspend fun testConnection(): Result<Pair<RouterDeviceInfo, RouterCapabilities>> =
        fetchDeviceInfo().map { it to RouterCapabilitiesDetector.detect(it.version) }

    override suspend fun fetchDeviceInfo(): Result<RouterDeviceInfo> = withSession { inp, out ->
        val res = executeCommand(inp, out, listOf("/system/resource/print")).firstOrNull() ?: emptyMap()
        val id = executeCommand(inp, out, listOf("/system/identity/print")).firstOrNull() ?: emptyMap()
        RouterDeviceInfo(
            identity = id["name"] ?: config.name,
            boardName = res["board-name"] ?: "MikroTik",
            architecture = res["architecture-name"] ?: "",
            version = res["version"] ?: "unknown",
            uptimeSeconds = ValidationUtils.parseDurationSeconds(res["uptime"] ?: "0s"),
            cpuLoadPercent = res["cpu-load"]?.toIntOrNull() ?: 0,
            freeMemoryBytes = res["free-memory"]?.toLongOrNull() ?: 0L,
            totalMemoryBytes = res["total-memory"]?.toLongOrNull() ?: 1L,
            freeHddBytes = res["free-hdd-space"]?.toLongOrNull() ?: 0L,
            totalHddBytes = res["total-hdd-space"]?.toLongOrNull() ?: 1L,
            licenseLevel = res["platform"] ?: "RouterOS"
        )
    }

    override suspend fun fetchInterfaces(): Result<List<NetworkInterface>> = withSession { inp, out ->
        executeCommand(inp, out, listOf("/interface/print")).mapIndexed { idx, m ->
            NetworkInterface(
                id = m[".id"] ?: "if-$idx",
                name = m["name"] ?: "if$idx",
                type = if ((m["type"] ?: "").contains("wlan")) InterfaceType.WIRELESS else InterfaceType.ETHERNET,
                macAddress = m["mac-address"] ?: "",
                mtu = m["mtu"]?.toIntOrNull() ?: 1500,
                running = m["running"] == "true",
                disabled = m["disabled"] == "true",
                rxBytes = m["rx-byte"]?.toLongOrNull() ?: 0L,
                txBytes = m["tx-byte"]?.toLongOrNull() ?: 0L,
                comment = m["comment"] ?: ""
            )
        }
    }

    override suspend fun toggleInterface(id: String, disabled: Boolean): Result<Unit> =
        if (config.readOnlyMode) Result.failure(RouterException("Read-only mode enabled", "READ_ONLY"))
        else withSession { inp, out ->
            executeCommand(inp, out, listOf("/interface/set", "=.id=$id", "=disabled=$disabled"))
            Unit
        }

    override suspend fun fetchIpAddresses(): Result<List<IpAddressEntry>> = withSession { inp, out ->
        executeCommand(inp, out, listOf("/ip/address/print")).mapIndexed { idx, m ->
            IpAddressEntry(m[".id"] ?: "ip-$idx", m["address"] ?: "", m["network"] ?: "", m["interface"] ?: "", m["dynamic"] == "true", m["disabled"] == "true", m["comment"] ?: "")
        }
    }

    override suspend fun fetchHotspotUserProfiles(): Result<List<HotspotUserProfile>> = withSession { inp, out ->
        executeCommand(inp, out, listOf("/ip/hotspot/user/profile/print")).mapIndexed { idx, m ->
            HotspotUserProfile(m[".id"] ?: "up-$idx", m["name"] ?: "default", m["rate-limit"] ?: "unlimited", m["shared-users"]?.toIntOrNull() ?: 1, m["session-timeout"] ?: "")
        }
    }

    override suspend fun fetchHotspotUsers(): Result<List<HotspotUser>> = withSession { inp, out ->
        executeCommand(inp, out, listOf("/ip/hotspot/user/print")).mapIndexed { idx, m ->
            HotspotUser(m[".id"] ?: "hu-$idx", m["name"] ?: "", "", m["profile"] ?: "default", m["server"] ?: "all", m["limit-uptime"] ?: "", m["limit-bytes-total"]?.toLongOrNull() ?: 0L, disabled = m["disabled"] == "true", comment = m["comment"] ?: "")
        }
    }

    override suspend fun fetchHotspotActive(): Result<List<HotspotActiveSession>> = withSession { inp, out ->
        executeCommand(inp, out, listOf("/ip/hotspot/active/print")).mapIndexed { idx, m ->
            HotspotActiveSession(m[".id"] ?: "ha-$idx", m["user"] ?: "", m["address"] ?: "", m["mac-address"] ?: "", m["server"] ?: "", "", ValidationUtils.parseDurationSeconds(m["uptime"] ?: "0s"), m["bytes-in"]?.toLongOrNull() ?: 0L, m["bytes-out"]?.toLongOrNull() ?: 0L, 0L, 0L)
        }
    }

    override suspend fun addHotspotUser(user: HotspotUser): Result<Unit> =
        if (config.readOnlyMode) Result.failure(RouterException("Read-only mode enabled", "READ_ONLY"))
        else withSession { inp, out ->
            val cmd = mutableListOf("/ip/hotspot/user/add", "=name=${user.name}", "=password=${user.password}", "=profile=${user.profileName}")
            if (user.limitUptime.isNotBlank()) cmd += "=limit-uptime=${user.limitUptime}"
            if (user.limitBytesTotal > 0L) cmd += "=limit-bytes-total=${user.limitBytesTotal}"
            if (user.comment.isNotBlank()) cmd += "=comment=${user.comment}"
            executeCommand(inp, out, cmd)
            Unit
        }

    override suspend fun removeHotspotActive(id: String): Result<Unit> =
        if (config.readOnlyMode) Result.failure(RouterException("Read-only mode enabled", "READ_ONLY"))
        else withSession { inp, out ->
            executeCommand(inp, out, listOf("/ip/hotspot/active/remove", "=.id=$id"))
            Unit
        }

    override suspend fun fetchFirewallRules(table: FirewallTable): Result<List<FirewallRule>> = withSession { inp, out ->
        val path = "/ip/firewall/${table.name.lowercase()}/print"
        executeCommand(inp, out, listOf(path)).mapIndexed { idx, m ->
            FirewallRule(m[".id"] ?: "fw-$idx", table, idx + 1, m["chain"] ?: "", m["action"] ?: "", m["protocol"] ?: "", m["src-address"] ?: "", m["dst-address"] ?: "", m["dst-port"] ?: "", m["in-interface"] ?: "", m["out-interface"] ?: "", m["packets"]?.toLongOrNull() ?: 0L, m["bytes"]?.toLongOrNull() ?: 0L, m["disabled"] == "true", m["comment"] ?: "")
        }
    }

    override suspend fun fetchSimpleQueues(): Result<List<SimpleQueue>> = withSession { inp, out ->
        executeCommand(inp, out, listOf("/queue/simple/print")).mapIndexed { idx, m ->
            val parts = (m["max-limit"] ?: "0/0").split("/")
            SimpleQueue(m[".id"] ?: "q-$idx", m["name"] ?: "", m["target"] ?: "", parts.getOrElse(0) { "0" }, parts.getOrElse(1) { "0" }, dynamic = m["dynamic"] == "true", disabled = m["disabled"] == "true")
        }
    }

    override suspend fun fetchLogs(): Result<List<RouterLogEntry>> = withSession { inp, out ->
        executeCommand(inp, out, listOf("/log/print")).reversed().take(80).mapIndexed { idx, m ->
            val topics = m["topics"] ?: "info"
            RouterLogEntry(m[".id"] ?: "lg-$idx", m["time"] ?: "", topics, if (topics.contains("error")) "error" else if (topics.contains("warning")) "warning" else "info", m["message"] ?: "")
        }
    }

    override suspend fun runPing(address: String, count: Int): Result<List<DiagnosticPingResult>> = withSession { inp, out ->
        executeCommand(inp, out, listOf("/ping", "=address=$address", "=count=${count.coerceIn(1, 10)}")).mapIndexed { idx, m ->
            val ms = Regex("(\\d+(?:\\.\\d+)?)").find(m["time"] ?: "0ms")?.value?.toDoubleOrNull() ?: 0.0
            DiagnosticPingResult(idx, m["host"] ?: address, m["size"]?.toIntOrNull() ?: 0, m["ttl"]?.toIntOrNull() ?: 0, ms, m["status"] ?: "echo reply")
        }
    }

    override suspend fun reboot(): Result<Unit> =
        if (config.readOnlyMode) Result.failure(RouterException("Read-only mode enabled", "READ_ONLY"))
        else withSession { inp, out ->
            executeCommand(inp, out, listOf("/system/reboot"))
            Unit
        }
}
