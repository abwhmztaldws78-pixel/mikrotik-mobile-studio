package com.example.domain.validation

object ValidationUtils {
    private val ipv4Regex = Regex("^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$")
    private val cidrRegex = Regex("^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)/(3[0-2]|[12]?\\d)$")
    private val macRegex = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$")
    private val rateRegex = Regex("^\\d+(\\.\\d+)?[kKmMgG]?$")
    private val hostRegex = Regex("^[a-zA-Z0-9._-]+$")

    fun isValidIpv4(ip: String): Boolean = ipv4Regex.matches(ip.trim())

    fun isValidCidr(cidr: String): Boolean = cidrRegex.matches(cidr.trim())

    fun isValidMac(mac: String): Boolean = macRegex.matches(mac.trim())

    fun isValidPort(port: Int): Boolean = port in 1..65535

    fun isValidHost(host: String): Boolean {
        val h = host.trim()
        return h.isNotEmpty() && h.length <= 253 && hostRegex.matches(h)
    }

    fun isValidRateLimitPair(rate: String): Boolean {
        val trimmed = rate.trim()
        if (trimmed.isEmpty()) return false
        val parts = trimmed.split("/")
        if (parts.size != 2) return false
        return rateRegex.matches(parts[0].trim()) && rateRegex.matches(parts[1].trim())
    }

    fun isValidPoolRange(range: String): Boolean {
        val parts = range.trim().split("-")
        if (parts.size != 2) return false
        val start = ipToLong(parts[0].trim()) ?: return false
        val end = ipToLong(parts[1].trim()) ?: return false
        return end >= start
    }

    fun ipToLong(ip: String): Long? {
        if (!isValidIpv4(ip)) return null
        val octets = ip.trim().split(".").map { it.toLongOrNull() ?: return null }
        return (octets[0] shl 24) or (octets[1] shl 16) or (octets[2] shl 8) or octets[3]
    }

    fun longToIp(value: Long): String {
        return "${(value ushr 24) and 0xFF}.${(value ushr 16) and 0xFF}.${(value ushr 8) and 0xFF}.${value and 0xFF}"
    }

    fun computeNetworkCidr(cidr: String): String {
        if (!isValidCidr(cidr)) return ""
        val parts = cidr.trim().split("/")
        val ipLong = ipToLong(parts[0]) ?: return ""
        val prefix = parts[1].toInt()
        val mask = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
        return longToIp(ipLong and mask)
    }

    fun parseRateToBps(rate: String): Long {
        val clean = rate.trim().lowercase()
        if (clean.isEmpty()) return 0L
        val multiplier = when {
            clean.endsWith("g") -> 1_000_000_000L
            clean.endsWith("m") -> 1_000_000L
            clean.endsWith("k") -> 1_000L
            else -> 1L
        }
        val numStr = clean.trimEnd('g', 'm', 'k')
        val value = numStr.toDoubleOrNull() ?: return 0L
        return (value * multiplier).toLong()
    }

    fun formatBps(bps: Long): String {
        return when {
            bps >= 1_000_000_000L -> String.format("%.2f Gbps", bps / 1_000_000_000.0)
            bps >= 1_000_000L -> String.format("%.2f Mbps", bps / 1_000_000.0)
            bps >= 1_000L -> String.format("%.1f Kbps", bps / 1_000.0)
            else -> "$bps bps"
        }
    }

    fun formatBytes(bytes: Long): String {
        return when {
            bytes >= 1_073_741_824L -> String.format("%.2f GB", bytes / 1_073_741_824.0)
            bytes >= 1_048_576L -> String.format("%.1f MB", bytes / 1_048_576.0)
            bytes >= 1_024L -> String.format("%.1f KB", bytes / 1_024.0)
            else -> "$bytes B"
        }
    }

    fun formatUptime(seconds: Long): String {
        val days = seconds / 86400
        val hrs = (seconds % 86400) / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (days > 0) "${days}d ${"%02d:%02d:%02d".format(hrs, mins, secs)}"
        else "%02d:%02d:%02d".format(hrs, mins, secs)
    }

    fun parseDurationSeconds(label: String): Long {
        val s = label.trim().lowercase()
        val num = Regex("\\d+").find(s)?.value?.toLongOrNull() ?: 0L
        return when {
            s.endsWith("d") -> num * 86400L
            s.endsWith("w") -> num * 604800L
            s.endsWith("h") -> num * 3600L
            s.endsWith("m") -> num * 60L
            s.endsWith("s") -> num
            else -> num * 3600L
        }
    }
}
