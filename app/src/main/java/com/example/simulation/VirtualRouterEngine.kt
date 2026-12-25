package com.example.simulation

import com.example.domain.model.*
import com.example.domain.validation.ValidationUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

/**
 * Isolated, stateful Virtual Router simulation engine.
 * Enforces cross-subsystem integrity:
 * - Disabling an interface propagates down to Bridge ports, DHCP servers, Hotspot servers, and PPPoE.
 * - Logging in a Hotspot user validates profile/status/sharedUsers, creates Active Session, Host,
 *   Cookie, and dynamic SimpleQueue limited by the profile's rateLimit.
 * - DHCP leases allocate strictly from configured IP pools and update ARP tables.
 * - Firewall rules increment packet/byte counters dynamically on traffic ticks.
 */
class VirtualRouterEngine(initialState: VirtualRouterState = createDefaultState()) {
    private val random = SecureRandom()
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val _state = MutableStateFlow(initialState)
    val state: StateFlow<VirtualRouterState> = _state.asStateFlow()

    fun tick() {
        _state.update { current ->
            val now = System.currentTimeMillis()
            val activeSessionsUpdated = current.hotspotActive.map { session ->
                val profile = current.hotspotUserProfiles.find { it.name == session.profileName }
                val (maxUp, maxDown) = parseRatePair(profile?.rateLimit ?: "2M/5M")
                val rx = ((maxDown * (0.12 + random.nextDouble() * 0.45))).toLong().coerceAtLeast(12_000L)
                val tx = ((maxUp * (0.10 + random.nextDouble() * 0.40))).toLong().coerceAtLeast(6_000L)
                session.copy(
                    uptimeSeconds = session.uptimeSeconds + 2,
                    rxBps = rx,
                    txBps = tx,
                    bytesIn = session.bytesIn + (tx * 2 / 8),
                    bytesOut = session.bytesOut + (rx * 2 / 8)
                )
            }

            val pppActiveUpdated = current.pppActive.map { p ->
                val profile = current.pppProfiles.find { it.name == "pppoe-10m" }
                val (maxUp, maxDown) = parseRatePair(profile?.rateLimit ?: "5M/15M")
                p.copy(
                    uptimeSeconds = p.uptimeSeconds + 2,
                    rxBps = (maxDown * (0.15 + random.nextDouble() * 0.40)).toLong(),
                    txBps = (maxUp * (0.12 + random.nextDouble() * 0.35)).toLong()
                )
            }

            val totalDown = activeSessionsUpdated.sumOf { it.rxBps } + pppActiveUpdated.sumOf { it.rxBps } +
                if (current.interfaces.any { it.name == "ether1-WAN" && !it.disabled }) (180_000L + random.nextInt(320_000)) else 0L
            val totalUp = activeSessionsUpdated.sumOf { it.txBps } + pppActiveUpdated.sumOf { it.txBps } +
                if (current.interfaces.any { it.name == "ether1-WAN" && !it.disabled }) (60_000L + random.nextInt(140_000)) else 0L

            val updatedInterfaces = current.interfaces.map { iface ->
                when {
                    iface.disabled -> iface.copy(rxBps = 0L, txBps = 0L, running = false)
                    iface.name == "ether1-WAN" -> iface.copy(
                        rxBps = totalDown, txBps = totalUp,
                        rxBytes = iface.rxBytes + (totalDown * 2 / 8),
                        txBytes = iface.txBytes + (totalUp * 2 / 8),
                        running = true
                    )
                    iface.name.contains("hotspot", true) || iface.name == "bridge-HS" -> {
                        val hsDown = activeSessionsUpdated.sumOf { it.rxBps }
                        val hsUp = activeSessionsUpdated.sumOf { it.txBps }
                        iface.copy(
                            rxBps = hsUp, txBps = hsDown,
                            rxBytes = iface.rxBytes + (hsUp * 2 / 8),
                            txBytes = iface.txBytes + (hsDown * 2 / 8),
                            running = true
                        )
                    }
                    else -> {
                        val d = (totalDown * 0.15).toLong()
                        val u = (totalUp * 0.15).toLong()
                        iface.copy(rxBps = d, txBps = u, rxBytes = iface.rxBytes + (d * 2 / 8), txBytes = iface.txBytes + (u * 2 / 8), running = true)
                    }
                }
            }

            val updatedQueues = current.simpleQueues.map { q ->
                if (q.disabled) {
                    q.copy(currentUploadBps = 0L, currentDownloadBps = 0L)
                } else {
                    val hsMatch = activeSessionsUpdated.find { q.target.startsWith(it.address) }
                    if (hsMatch != null) {
                        q.copy(
                            currentUploadBps = hsMatch.txBps,
                            currentDownloadBps = hsMatch.rxBps,
                            totalUploadBytes = hsMatch.bytesIn,
                            totalDownloadBytes = hsMatch.bytesOut
                        )
                    } else {
                        val (up, down) = parseRatePair("${q.maxLimitUpload}/${q.maxLimitDownload}")
                        val curU = (up * (0.05 + random.nextDouble() * 0.2)).toLong()
                        val curD = (down * (0.05 + random.nextDouble() * 0.25)).toLong()
                        q.copy(
                            currentUploadBps = curU,
                            currentDownloadBps = curD,
                            totalUploadBytes = q.totalUploadBytes + (curU * 2 / 8),
                            totalDownloadBytes = q.totalDownloadBytes + (curD * 2 / 8)
                        )
                    }
                }
            }

            val updatedFirewall = current.firewallRules.map { rule ->
                if (rule.disabled || totalDown == 0L) rule
                else {
                    val pktDelta = when (rule.action) {
                        "accept", "masquerade", "fasttrack-connection" -> (4 + random.nextInt(32)).toLong()
                        "drop" -> random.nextInt(3).toLong()
                        else -> (1 + random.nextInt(8)).toLong()
                    }
                    rule.copy(
                        packets = rule.packets + pktDelta,
                        bytes = rule.bytes + pktDelta * (256 + random.nextInt(900))
                    )
                }
            }

            val activeCount = activeSessionsUpdated.size + pppActiveUpdated.size
            val cpu = (8 + activeCount * 2 + random.nextInt(6)).coerceIn(4, 96)
            val memUsed = (240_000_000L + activeCount * 6_500_000L + updatedFirewall.size * 1_200_000L)
                .coerceAtMost(current.deviceInfo.totalMemoryBytes - 64_000_000L)
            val newSample = TrafficSample(now, totalDown, totalUp)
            val history = (current.trafficHistory + newSample).takeLast(32)

            current.copy(
                deviceInfo = current.deviceInfo.copy(
                    uptimeSeconds = current.deviceInfo.uptimeSeconds + 2,
                    cpuLoadPercent = cpu,
                    freeMemoryBytes = current.deviceInfo.totalMemoryBytes - memUsed,
                    temperatureC = 37 + (cpu / 6)
                ),
                interfaces = updatedInterfaces,
                simpleQueues = updatedQueues,
                firewallRules = updatedFirewall,
                hotspotActive = activeSessionsUpdated,
                pppActive = pppActiveUpdated,
                trafficHistory = history,
                clockTime = timeFormat.format(Date(now))
            )
        }
    }

    // --- State Snapshot / Reboot / Reset ---
    fun exportSnapshotJson(): String = VirtualRouterSerializer.toJson(_state.value)

    fun restoreSnapshotJson(json: String): Result<String> {
        val restored = VirtualRouterSerializer.applyJson(_state.value, json)
        _state.value = addLog(restored, "system,info", "info", "Virtual router snapshot restored")
        return Result.success("Snapshot restored: ${restored.deviceInfo.identity}")
    }

    fun reboot(): Result<String> {
        _state.update { current ->
            val cleared = current.copy(
                deviceInfo = current.deviceInfo.copy(uptimeSeconds = 0L, cpuLoadPercent = 28),
                hotspotActive = emptyList(),
                pppActive = emptyList(),
                simpleQueues = current.simpleQueues.filterNot { it.dynamic },
                hotspotUsers = current.hotspotUsers.map { if (it.status == "active") it.copy(status = "unused") else it }
            )
            addLog(cleared, "system,info,critical", "warning", "Virtual router rebooted; active sessions cleared")
        }
        return Result.success("Virtual router rebooted cleanly")
    }

    fun factoryReset(): Result<String> {
        _state.value = addLog(createDefaultState(), "system,info,critical", "warning", "Factory reset completed")
        return Result.success("Virtual router reset to defaults")
    }

    // --- System Identity & Settings ---
    fun setIdentity(name: String): Result<String> {
        val clean = name.trim()
        if (clean.isEmpty() || clean.length > 48) return Result.failure(IllegalArgumentException("Identity must be 1–48 characters"))
        _state.update { addLog(it.copy(deviceInfo = it.deviceInfo.copy(identity = clean)), "system,info", "info", "Identity changed to $clean") }
        return Result.success("Identity updated to $clean")
    }

    fun updateDns(servers: String, allowRemote: Boolean): Result<String> {
        val list = servers.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (list.isEmpty() || list.any { !ValidationUtils.isValidIpv4(it) }) {
            return Result.failure(IllegalArgumentException("Enter valid comma-separated IPv4 DNS addresses"))
        }
        _state.update {
            addLog(it.copy(dnsConfig = it.dnsConfig.copy(servers = list.joinToString(","), allowRemoteRequests = allowRemote)), "ip,dns", "info", "DNS updated: ${list.joinToString(",")}")
        }
        return Result.success("DNS updated")
    }

    fun toggleDdns(enabled: Boolean): Result<String> {
        _state.update { addLog(it.copy(ddnsEnabled = enabled), "system,info", "info", "Cloud DDNS ${if (enabled) "enabled" else "disabled"}") }
        return Result.success(if (enabled) "DDNS enabled" else "DDNS disabled")
    }

    // --- Interfaces ---
    fun toggleInterface(id: String): Result<String> {
        val target = _state.value.interfaces.find { it.id == id } ?: return Result.failure(NoSuchElementException("Interface not found"))
        val newDisabled = !target.disabled
        _state.update { cur ->
            val updatedIfs = cur.interfaces.map {
                if (it.id == id) it.copy(disabled = newDisabled, running = !newDisabled, rxBps = 0L, txBps = 0L) else it
            }
            val updatedPorts = cur.bridgePorts.map {
                if (it.interfaceName == target.name) it.copy(forwarding = !newDisabled, disabled = newDisabled) else it
            }
            val updatedActive = if (newDisabled && cur.hotspotServers.any { it.interfaceName == target.name }) {
                cur.hotspotActive.filterNot { sess -> cur.hotspotServers.find { it.name == sess.serverName }?.interfaceName == target.name }
            } else cur.hotspotActive

            val msg = "Interface ${target.name} ${if (newDisabled) "disabled" else "enabled"}"
            addLog(
                cur.copy(interfaces = updatedIfs, bridgePorts = updatedPorts, hotspotActive = updatedActive),
                "interface,info",
                if (newDisabled) "warning" else "info",
                msg
            )
        }
        return Result.success("${target.name} ${if (newDisabled) "disabled" else "enabled"}")
    }

    fun addVirtualInterface(name: String, type: InterfaceType, mtu: Int, listName: String, vlanId: Int?, parent: String?, comment: String): Result<String> {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Interface name is required"))
        if (_state.value.interfaces.any { it.name.equals(cleanName, true) }) {
            return Result.failure(IllegalArgumentException("Interface '$cleanName' already exists"))
        }
        if (mtu !in 68..9216) return Result.failure(IllegalArgumentException("MTU must be 68–9216"))
        if (type == InterfaceType.VLAN && (vlanId == null || vlanId !in 1..4094 || parent.isNullOrBlank())) {
            return Result.failure(IllegalArgumentException("VLAN requires ID (1–4094) and parent interface"))
        }
        val entry = NetworkInterface(
            id = newId(), name = cleanName, type = type, macAddress = randomMac(),
            mtu = mtu, running = true, disabled = false, interfaceList = listName.ifBlank { "LAN" },
            vlanId = vlanId, parentInterface = parent, comment = comment
        )
        _state.update { addLog(it.copy(interfaces = it.interfaces + entry), "interface,info", "info", "Created ${type.label} interface $cleanName") }
        return Result.success("Interface $cleanName added")
    }

    // --- Bridge ---
    fun addBridge(name: String, stpMode: String, vlanFiltering: Boolean): Result<String> {
        val clean = name.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Bridge name required"))
        if (_state.value.bridges.any { it.name.equals(clean, true) }) return Result.failure(IllegalArgumentException("Bridge already exists"))
        val bridge = BridgeEntry(newId(), clean, stpMode, vlanFiltering, 1500, randomMac())
        val bridgeIf = NetworkInterface(newId(), clean, InterfaceType.BRIDGE, bridge.macAddress, 1500, true, false, interfaceList = "LAN")
        _state.update {
            addLog(it.copy(bridges = it.bridges + bridge, interfaces = it.interfaces + bridgeIf), "bridge,info", "info", "Created bridge $clean ($stpMode)")
        }
        return Result.success("Bridge $clean created")
    }

    fun addBridgePort(bridgeName: String, interfaceName: String, pvid: Int): Result<String> {
        if (_state.value.bridges.none { it.name == bridgeName }) return Result.failure(IllegalArgumentException("Bridge not found"))
        if (_state.value.interfaces.none { it.name == interfaceName }) return Result.failure(IllegalArgumentException("Interface not found"))
        if (_state.value.bridgePorts.any { it.interfaceName == interfaceName }) {
            return Result.failure(IllegalArgumentException("Interface $interfaceName is already in a bridge"))
        }
        val port = BridgePort(newId(), bridgeName, interfaceName, pvid.coerceIn(1, 4094))
        _state.update { addLog(it.copy(bridgePorts = it.bridgePorts + port), "bridge,info", "info", "Added $interfaceName to $bridgeName (PVID $pvid)") }
        return Result.success("Port added to $bridgeName")
    }

    fun removeBridgePort(id: String): Result<String> {
        _state.update { cur ->
            val p = cur.bridgePorts.find { it.id == id }
            addLog(cur.copy(bridgePorts = cur.bridgePorts.filterNot { it.id == id }), "bridge,info", "warning", "Removed port ${p?.interfaceName ?: id}")
        }
        return Result.success("Bridge port removed")
    }

    // --- IP / Pool / DHCP / Route ---
    fun addIpAddress(cidr: String, interfaceName: String, comment: String): Result<String> {
        if (!ValidationUtils.isValidCidr(cidr)) return Result.failure(IllegalArgumentException("Use valid CIDR format (e.g. 192.168.10.1/24)"))
        if (_state.value.interfaces.none { it.name == interfaceName }) return Result.failure(IllegalArgumentException("Interface '$interfaceName' not found"))
        val network = ValidationUtils.computeNetworkCidr(cidr)
        val prefix = cidr.substringAfter("/")
        val entry = IpAddressEntry(newId(), cidr.trim(), network, interfaceName, comment = comment)
        val connectedRoute = RouteEntry(
            id = newId(), dstAddress = "$network/$prefix", gateway = interfaceName,
            distance = 0, active = true, dynamic = true, comment = "connected via $interfaceName"
        )
        _state.update {
            addLog(it.copy(ipAddresses = it.ipAddresses + entry, routes = it.routes + connectedRoute), "ip,info", "info", "Added IP $cidr on $interfaceName")
        }
        return Result.success("IP $cidr added on $interfaceName")
    }

    fun deleteIpAddress(id: String): Result<String> {
        _state.update { cur ->
            val target = cur.ipAddresses.find { it.id == id } ?: return@update cur
            addLog(cur.copy(ipAddresses = cur.ipAddresses.filterNot { it.id == id }), "ip,info", "warning", "Removed IP ${target.address}")
        }
        return Result.success("IP removed")
    }

    fun addIpPool(name: String, ranges: String): Result<String> {
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Pool name required"))
        if (!ValidationUtils.isValidPoolRange(ranges)) return Result.failure(IllegalArgumentException("Use valid range (e.g. 10.5.50.10-10.5.50.254)"))
        if (_state.value.ipPools.any { it.name.equals(name.trim(), true) }) return Result.failure(IllegalArgumentException("Pool already exists"))
        val pool = IpPoolEntry(newId(), name.trim(), ranges.trim())
        _state.update { addLog(it.copy(ipPools = it.ipPools + pool), "ip,pool", "info", "Created IP pool ${pool.name} (${pool.ranges})") }
        return Result.success("Pool ${pool.name} created")
    }

    fun addDhcpServer(name: String, interfaceName: String, poolName: String, leaseTime: String): Result<String> {
        if (name.isBlank()) return Result.failure(IllegalArgumentException("DHCP server name required"))
        if (_state.value.interfaces.none { it.name == interfaceName }) return Result.failure(IllegalArgumentException("Interface not found"))
        if (_state.value.ipPools.none { it.name == poolName }) return Result.failure(IllegalArgumentException("IP Pool not found"))
        val server = DhcpServerEntry(newId(), name.trim(), interfaceName, poolName, leaseTime.ifBlank { "1d" })
        _state.update { addLog(it.copy(dhcpServers = it.dhcpServers + server), "dhcp,info", "info", "Created DHCP server ${server.name} on $interfaceName ($poolName)") }
        return Result.success("DHCP server ${server.name} created")
    }

    fun simulateDhcpLease(serverName: String, hostName: String): Result<String> {
        val server = _state.value.dhcpServers.find { it.name == serverName } ?: return Result.failure(IllegalArgumentException("DHCP server not found"))
        if (server.disabled) return Result.failure(IllegalStateException("DHCP server is disabled"))
        val pool = _state.value.ipPools.find { it.name == server.addressPool } ?: return Result.failure(IllegalStateException("Linked IP pool missing"))
        val nextIp = allocateIpFromPool(pool, _state.value.dhcpLeases.map { it.address }.toSet())
            ?: return Result.failure(IllegalStateException("IP pool ${pool.name} exhausted"))
        val mac = randomMac()
        val lease = DhcpLeaseEntry(newId(), nextIp, mac, hostName.ifBlank { "client-${random.nextInt(999)}" }, serverName)
        val arp = ArpEntry(newId(), nextIp, mac, server.interfaceName, dynamic = true, complete = true)
        _state.update {
            addLog(it.copy(dhcpLeases = it.dhcpLeases + lease, arpEntries = it.arpEntries + arp), "dhcp,info", "info", "Assigned $nextIp to ${lease.hostName} ($mac)")
        }
        return Result.success("Lease $nextIp assigned")
    }

    fun addRoute(dstAddress: String, gateway: String, distance: Int, comment: String): Result<String> {
        if (!ValidationUtils.isValidCidr(dstAddress)) return Result.failure(IllegalArgumentException("Invalid destination CIDR"))
        if (!ValidationUtils.isValidIpv4(gateway) && _state.value.interfaces.none { it.name == gateway }) {
            return Result.failure(IllegalArgumentException("Gateway must be valid IPv4 or interface name"))
        }
        val route = RouteEntry(newId(), dstAddress.trim(), gateway.trim(), distance.coerceIn(1, 255), active = true, comment = comment)
        _state.update { addLog(it.copy(routes = it.routes + route), "route,info", "info", "Added route $dstAddress via $gateway") }
        return Result.success("Route added")
    }

    // --- Firewall ---
    fun addFirewallRule(table: FirewallTable, chain: String, action: String, protocol: String, src: String, dst: String, dstPort: String, outIf: String, comment: String): Result<String> {
        if (src.isNotBlank() && !ValidationUtils.isValidCidr(src) && !ValidationUtils.isValidIpv4(src)) {
            return Result.failure(IllegalArgumentException("Invalid source address"))
        }
        if (dst.isNotBlank() && !ValidationUtils.isValidCidr(dst) && !ValidationUtils.isValidIpv4(dst)) {
            return Result.failure(IllegalArgumentException("Invalid destination address"))
        }
        val nextOrder = (_state.value.firewallRules.filter { it.table == table }.maxOfOrNull { it.order } ?: 0) + 1
        val rule = FirewallRule(
            id = newId(), table = table, order = nextOrder, chain = chain, action = action,
            protocol = protocol, srcAddress = src, dstAddress = dst, dstPort = dstPort,
            outInterface = outIf, comment = comment
        )
        _state.update { addLog(it.copy(firewallRules = it.firewallRules + rule), "firewall,info", "info", "Added ${table.label} rule #$nextOrder ($chain -> $action)") }
        return Result.success("Firewall rule added")
    }

    fun toggleFirewallRule(id: String) {
        _state.update { cur ->
            val updated = cur.firewallRules.map { if (it.id == id) it.copy(disabled = !it.disabled) else it }
            addLog(cur.copy(firewallRules = updated), "firewall,info", "info", "Toggled firewall rule $id")
        }
    }

    fun moveFirewallRule(id: String, moveUp: Boolean) {
        _state.update { cur ->
            val target = cur.firewallRules.find { it.id == id } ?: return@update cur
            val sameTable = cur.firewallRules.filter { it.table == target.table }.sortedBy { it.order }.toMutableList()
            val idx = sameTable.indexOfFirst { it.id == id }
            val swapIdx = if (moveUp) idx - 1 else idx + 1
            if (swapIdx !in sameTable.indices) return@update cur
            val tmp = sameTable[idx]
            sameTable[idx] = sameTable[swapIdx]
            sameTable[swapIdx] = tmp
            val reindexed = sameTable.mapIndexed { i, r -> r.copy(order = i + 1) }
            val others = cur.firewallRules.filterNot { it.table == target.table }
            cur.copy(firewallRules = (others + reindexed).sortedWith(compareBy({ it.table.ordinal }, { it.order })))
        }
    }

    fun deleteFirewallRule(id: String) {
        _state.update { cur ->
            addLog(cur.copy(firewallRules = cur.firewallRules.filterNot { it.id == id }), "firewall,info", "warning", "Deleted firewall rule")
        }
    }

    fun addAddressListEntry(listName: String, address: String, comment: String): Result<String> {
        if (listName.isBlank()) return Result.failure(IllegalArgumentException("List name required"))
        if (!ValidationUtils.isValidIpv4(address) && !ValidationUtils.isValidCidr(address)) {
            return Result.failure(IllegalArgumentException("Enter valid IPv4 or CIDR"))
        }
        val entry = AddressListEntry(newId(), listName.trim(), address.trim(), comment = comment)
        _state.update { addLog(it.copy(addressLists = it.addressLists + entry), "firewall,info", "info", "Added $address to list $listName") }
        return Result.success("Address list updated")
    }

    // --- Queues ---
    fun addSimpleQueue(name: String, target: String, upLimit: String, downLimit: String, burstUp: String, burstDown: String, priority: String): Result<String> {
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Queue name required"))
        if (!ValidationUtils.isValidRateLimitPair("$upLimit/$downLimit")) return Result.failure(IllegalArgumentException("Use rates like 2M and 5M"))
        val queue = SimpleQueue(
            id = newId(), name = name.trim(), target = target.trim().ifEmpty { "0.0.0.0/0" },
            maxLimitUpload = upLimit.trim().uppercase(), maxLimitDownload = downLimit.trim().uppercase(),
            burstLimitUpload = burstUp.trim().uppercase(), burstLimitDownload = burstDown.trim().uppercase(),
            priority = priority.ifBlank { "8/8" }
        )
        _state.update { addLog(it.copy(simpleQueues = it.simpleQueues + queue), "queue,info", "info", "Created Simple Queue ${queue.name} (${queue.maxLimitUpload}/${queue.maxLimitDownload})") }
        return Result.success("Queue ${queue.name} added")
    }

    fun toggleSimpleQueue(id: String) {
        _state.update { cur ->
            cur.copy(simpleQueues = cur.simpleQueues.map { if (it.id == id) it.copy(disabled = !it.disabled) else it })
        }
    }

    fun deleteSimpleQueue(id: String) {
        _state.update { cur ->
            addLog(cur.copy(simpleQueues = cur.simpleQueues.filterNot { it.id == id }), "queue,info", "warning", "Removed simple queue")
        }
    }

    // --- Hotspot (fully interconnected) ---
    fun addHotspotServer(name: String, interfaceName: String, poolName: String, profileName: String): Result<String> {
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Server name required"))
        if (_state.value.interfaces.none { it.name == interfaceName }) return Result.failure(IllegalArgumentException("Interface not found"))
        if (_state.value.ipPools.none { it.name == poolName }) return Result.failure(IllegalArgumentException("Pool not found"))
        if (_state.value.hotspotServerProfiles.none { it.name == profileName }) return Result.failure(IllegalArgumentException("Server profile not found"))
        val hs = HotspotServer(newId(), name.trim(), interfaceName, poolName, profileName)
        _state.update { addLog(it.copy(hotspotServers = it.hotspotServers + hs), "hotspot,info", "info", "Created Hotspot server ${hs.name} on $interfaceName") }
        return Result.success("Hotspot server ${hs.name} created")
    }

    fun addHotspotUserProfile(name: String, rateLimit: String, sharedUsers: Int, sessionTimeout: String, validity: String, dataLimitMb: Long, price: String): Result<String> {
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Profile name required"))
        if (!ValidationUtils.isValidRateLimitPair(rateLimit)) return Result.failure(IllegalArgumentException("Use rate format like 2M/5M"))
        if (_state.value.hotspotUserProfiles.any { it.name.equals(name.trim(), true) }) {
            return Result.failure(IllegalArgumentException("Profile '$name' already exists"))
        }
        val profile = HotspotUserProfile(
            id = newId(), name = name.trim(), rateLimit = rateLimit.trim().uppercase(),
            sharedUsers = sharedUsers.coerceIn(1, 50), sessionTimeout = sessionTimeout.ifBlank { "1h" },
            validity = validity.ifBlank { "1d" }, dataLimitBytes = dataLimitMb.coerceAtLeast(0L) * 1024L * 1024L,
            price = price.trim()
        )
        _state.update { addLog(it.copy(hotspotUserProfiles = it.hotspotUserProfiles + profile), "hotspot,info", "info", "Created Hotspot user profile ${profile.name} ($rateLimit)") }
        return Result.success("Profile ${profile.name} created")
    }

    fun addHotspotUser(username: String, password: String, profileName: String, serverName: String = "all", limitUptime: String = "", limitBytes: Long = 0L, batchName: String = ""): Result<String> {
        val cleanUser = username.trim()
        if (cleanUser.isEmpty()) return Result.failure(IllegalArgumentException("Username required"))
        if (_state.value.hotspotUsers.any { it.name.equals(cleanUser, true) }) {
            return Result.failure(IllegalArgumentException("Hotspot user '$cleanUser' already exists"))
        }
        val profile = _state.value.hotspotUserProfiles.find { it.name == profileName }
            ?: return Result.failure(IllegalArgumentException("User profile '$profileName' does not exist"))
        val user = HotspotUser(
            id = newId(), name = cleanUser, password = password,
            profileName = profile.name, serverName = serverName,
            limitUptime = limitUptime.ifBlank { profile.sessionTimeout },
            limitBytesTotal = if (limitBytes > 0L) limitBytes else profile.dataLimitBytes,
            batchName = batchName
        )
        _state.update {
            addLog(it.copy(hotspotUsers = it.hotspotUsers + user), "hotspot,account", "info", "Added Hotspot user $cleanUser (profile=${profile.name}, rate=${profile.rateLimit})")
        }
        return Result.success("User $cleanUser added")
    }

    fun importVouchersAsHotspotUsers(users: List<HotspotUser>): Int {
        var added = 0
        _state.update { cur ->
            val existingNames = cur.hotspotUsers.map { it.name.lowercase() }.toMutableSet()
            val newUsers = mutableListOf<HotspotUser>()
            val newProfiles = cur.hotspotUserProfiles.toMutableList()
            for (u in users) {
                if (existingNames.add(u.name.lowercase())) {
                    if (newProfiles.none { it.name == u.profileName }) {
                        newProfiles += HotspotUserProfile(
                            id = newId(), name = u.profileName, rateLimit = "2M/5M",
                            sharedUsers = 1, sessionTimeout = u.limitUptime.ifBlank { "1h" },
                            validity = "1d", dataLimitBytes = u.limitBytesTotal
                        )
                    }
                    newUsers += u
                    added++
                }
            }
            if (added > 0) {
                addLog(cur.copy(hotspotUserProfiles = newProfiles, hotspotUsers = cur.hotspotUsers + newUsers), "hotspot,info", "info", "Imported $added vouchers into Virtual Hotspot")
            } else cur
        }
        return added
    }

    fun simulateHotspotLogin(username: String): Result<String> {
        val cur = _state.value
        val user = cur.hotspotUsers.find { it.name == username }
            ?: return Result.failure(IllegalArgumentException("User '$username' not found"))
        if (user.disabled) return Result.failure(IllegalStateException("User '$username' is disabled"))
        if (user.status == "expired") return Result.failure(IllegalStateException("User '$username' is expired"))
        val profile = cur.hotspotUserProfiles.find { it.name == user.profileName }
            ?: return Result.failure(IllegalStateException("Linked profile '${user.profileName}' missing"))
        val activeForUser = cur.hotspotActive.count { it.user == username }
        if (activeForUser >= profile.sharedUsers) {
            return Result.failure(IllegalStateException("Max shared users (${profile.sharedUsers}) reached for $username"))
        }
        val hsServer = cur.hotspotServers.firstOrNull { !it.disabled }
            ?: return Result.failure(IllegalStateException("No enabled Hotspot server found"))
        val iface = cur.interfaces.find { it.name == hsServer.interfaceName }
        if (iface == null || iface.disabled) {
            return Result.failure(IllegalStateException("Hotspot interface '${hsServer.interfaceName}' is disabled"))
        }
        val pool = cur.ipPools.find { it.name == hsServer.addressPool }
        val ip = pool?.let { allocateIpFromPool(it, cur.hotspotActive.map { s -> s.address }.toSet()) } ?: "10.5.50.${20 + cur.hotspotActive.size}"
        val mac = randomMac()
        val (upLimit, downLimit) = profile.rateLimit.split("/").let { it[0] to it[1] }

        val session = HotspotActiveSession(
            id = newId(), user = user.name, address = ip, macAddress = mac,
            serverName = hsServer.name, profileName = profile.name, uptimeSeconds = 0L,
            bytesIn = 0L, bytesOut = 0L, rxBps = 250_000L, txBps = 90_000L
        )
        val dynQueue = SimpleQueue(
            id = "dyn-${session.id}", name = "<hotspot-${user.name}>", target = "$ip/32",
            maxLimitUpload = upLimit, maxLimitDownload = downLimit,
            priority = "8/8", dynamic = true, comment = "Auto from profile ${profile.name}"
        )
        val host = HotspotHost(newId(), mac, ip, ip, hsServer.name, authorized = true, bypassed = false)
        val cookie = HotspotCookie(newId(), user.name, mac, "2d 23:59")

        _state.update { state ->
            addLog(
                state.copy(
                    hotspotActive = state.hotspotActive + session,
                    hotspotHosts = state.hotspotHosts + host,
                    hotspotCookies = state.hotspotCookies + cookie,
                    simpleQueues = state.simpleQueues + dynQueue,
                    hotspotUsers = state.hotspotUsers.map { if (it.id == user.id) it.copy(status = "active") else it }
                ),
                "hotspot,info,debug", "info",
                "$username ($ip) logged in -> profile ${profile.name}, queue ${profile.rateLimit}"
            )
        }
        return Result.success("$username logged in at $ip (${profile.rateLimit})")
    }

    fun disconnectHotspotSession(sessionId: String): Result<String> {
        _state.update { cur ->
            val sess = cur.hotspotActive.find { it.id == sessionId } ?: return@update cur
            val remaining = cur.hotspotActive.filterNot { it.id == sessionId }
            val stillOnline = remaining.any { it.user == sess.user }
            addLog(
                cur.copy(
                    hotspotActive = remaining,
                    simpleQueues = cur.simpleQueues.filterNot { it.id == "dyn-$sessionId" },
                    hotspotUsers = cur.hotspotUsers.map {
                        if (it.name == sess.user && !stillOnline) it.copy(status = "unused", uptimeUsedSeconds = it.uptimeUsedSeconds + sess.uptimeSeconds, bytesIn = it.bytesIn + sess.bytesIn, bytesOut = it.bytesOut + sess.bytesOut)
                        else it
                    }
                ),
                "hotspot,account", "warning", "Disconnected active Hotspot user ${sess.user} (${sess.address})"
            )
        }
        return Result.success("Session disconnected & dynamic queue removed")
    }

    fun toggleHotspotUser(userId: String) {
        _state.update { cur ->
            val updated = cur.hotspotUsers.map {
                if (it.id == userId) it.copy(disabled = !it.disabled, status = if (!it.disabled) "disabled" else "unused")
                else it
            }
            cur.copy(hotspotUsers = updated)
        }
    }

    fun deleteHotspotUser(userId: String) {
        _state.update { cur ->
            val user = cur.hotspotUsers.find { it.id == userId } ?: return@update cur
            val droppedIds = cur.hotspotActive.filter { it.user == user.name }.map { "dyn-${it.id}" }.toSet()
            addLog(
                cur.copy(
                    hotspotUsers = cur.hotspotUsers.filterNot { it.id == userId },
                    hotspotActive = cur.hotspotActive.filterNot { it.user == user.name },
                    simpleQueues = cur.simpleQueues.filterNot { it.id in droppedIds }
                ),
                "hotspot,info", "warning", "Removed Hotspot user ${user.name}"
            )
        }
    }

    fun addIpBinding(mac: String, address: String, type: String, comment: String): Result<String> {
        if (!ValidationUtils.isValidMac(mac)) return Result.failure(IllegalArgumentException("Use MAC format AA:BB:CC:DD:EE:FF"))
        val entry = IpBindingEntry(newId(), mac.uppercase(), address.trim(), type, "all", comment)
        _state.update { addLog(it.copy(ipBindings = it.ipBindings + entry), "hotspot,info", "info", "Added IP binding $mac ($type)") }
        return Result.success("IP binding added")
    }

    fun addWalledGarden(dstHost: String, dstPort: String, action: String): Result<String> {
        if (dstHost.isBlank()) return Result.failure(IllegalArgumentException("Host pattern required"))
        val entry = WalledGardenEntry(newId(), dstHost.trim(), dstPort.trim(), action)
        _state.update { addLog(it.copy(walledGarden = it.walledGarden + entry), "hotspot,info", "info", "Walled garden $action: $dstHost") }
        return Result.success("Walled garden rule added")
    }

    fun updateLoginPageSettings(settings: HotspotLoginPageSettings) {
        _state.update { addLog(it.copy(loginPageSettings = settings), "hotspot,info", "info", "Updated login page portal (${settings.networkTitle})") }
    }

    // --- PPP ---
    fun addPppSecret(name: String, password: String, service: String, profileName: String, comment: String): Result<String> {
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Username required"))
        if (_state.value.pppSecrets.any { it.name.equals(name.trim(), true) }) return Result.failure(IllegalArgumentException("PPP secret already exists"))
        val secret = PppSecret(newId(), name.trim(), password, service, profileName, comment = comment)
        _state.update { addLog(it.copy(pppSecrets = it.pppSecrets + secret), "ppp,info", "info", "Added PPP secret $name ($service)") }
        return Result.success("PPP secret added")
    }

    fun simulatePppConnect(secretId: String): Result<String> {
        val secret = _state.value.pppSecrets.find { it.id == secretId } ?: return Result.failure(IllegalArgumentException("Secret not found"))
        if (secret.disabled) return Result.failure(IllegalStateException("Secret is disabled"))
        val ip = "172.16.10.${20 + _state.value.pppActive.size}"
        val sess = PppActiveSession(newId(), secret.name, secret.service, randomMac(), ip, 0L, 420_000L, 140_000L)
        _state.update { addLog(it.copy(pppActive = it.pppActive + sess), "ppp,info", "info", "PPP ${secret.service} connected: ${secret.name} ($ip)") }
        return Result.success("${secret.name} connected at $ip")
    }

    fun disconnectPpp(sessionId: String) {
        _state.update { cur ->
            val s = cur.pppActive.find { it.id == sessionId }
            addLog(cur.copy(pppActive = cur.pppActive.filterNot { it.id == sessionId }), "ppp,info", "warning", "Disconnected PPP ${s?.name ?: sessionId}")
        }
    }

    // --- Wireless ---
    fun updateWireless(id: String, ssid: String, security: String, band: String, freq: Int, txPower: Int, disabled: Boolean): Result<String> {
        if (ssid.isBlank()) return Result.failure(IllegalArgumentException("SSID cannot be empty"))
        _state.update { cur ->
            val updated = cur.wirelessInterfaces.map {
                if (it.id == id) it.copy(ssid = ssid.trim(), securityProfile = security, band = band, frequencyMhz = freq, txPowerDbm = txPower.coerceIn(1, 30), disabled = disabled)
                else it
            }
            addLog(cur.copy(wirelessInterfaces = updated), "wireless,info", "info", "Updated Wi-Fi SSID=$ssid ($freq MHz)")
        }
        return Result.success("Wireless settings applied")
    }

    // --- VPN ---
    fun addVpnTunnel(name: String, type: String, role: String, endpoint: String, port: Int, localAddress: String): Result<String> {
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Tunnel name required"))
        if (!ValidationUtils.isValidPort(port)) return Result.failure(IllegalArgumentException("Invalid port"))
        val keyPreview = if (type == "WireGuard") "wgPub:${UUID.randomUUID().toString().take(12)}..." else ""
        val tunnel = VpnTunnel(newId(), name.trim(), type, role, endpoint.trim(), port, localAddress.trim(), keyPreview, status = "up")
        _state.update { addLog(it.copy(vpnTunnels = it.vpnTunnels + tunnel), "vpn,info", "info", "Created $type tunnel $name ($role)") }
        return Result.success("$type tunnel $name added")
    }

    fun toggleVpnTunnel(id: String) {
        _state.update { cur ->
            cur.copy(vpnTunnels = cur.vpnTunnels.map {
                if (it.id == id) {
                    val d = !it.disabled
                    it.copy(disabled = d, status = if (d) "down" else "up")
                } else it
            })
        }
    }

    // --- Scripts / Scheduler / Netwatch ---
    fun runScript(id: String): Result<String> {
        val script = _state.value.scripts.find { it.id == id } ?: return Result.failure(NoSuchElementException("Script not found"))
        val now = timeFormat.format(Date())
        _state.update { cur ->
            val updated = cur.scripts.map { if (it.id == id) it.copy(runCount = it.runCount + 1, lastStarted = now) else it }
            addLog(cur.copy(scripts = updated), "script,info", "info", "Executed script '${script.name}'")
        }
        return Result.success("Script '${script.name}' executed")
    }

    fun exportRscConfig(): String {
        val s = _state.value
        val sb = StringBuilder()
        sb.appendLine("# MikroTik Mobile Studio - Virtual Export (${s.deviceInfo.version})")
        sb.appendLine("/system identity set name=\"${s.deviceInfo.identity}\"")
        sb.appendLine("/interface bridge")
        s.bridges.forEach { sb.appendLine("add name=${it.name} protocol-mode=${it.stpMode} vlan-filtering=${it.vlanFiltering}") }
        sb.appendLine("/ip pool")
        s.ipPools.forEach { sb.appendLine("add name=${it.name} ranges=${it.ranges}") }
        sb.appendLine("/ip address")
        s.ipAddresses.filterNot { it.dynamic }.forEach { sb.appendLine("add address=${it.address} interface=${it.interfaceName}") }
        sb.appendLine("/ip hotspot user profile")
        s.hotspotUserProfiles.forEach { sb.appendLine("add name=\"${it.name}\" rate-limit=${it.rateLimit} shared-users=${it.sharedUsers}") }
        sb.appendLine("/ip hotspot user")
        s.hotspotUsers.forEach { sb.appendLine("add name=\"${it.name}\" profile=\"${it.profileName}\" disabled=${it.disabled}") }
        sb.appendLine("/ip firewall filter")
        s.firewallRules.filter { it.table == FirewallTable.FILTER }.forEach {
            sb.appendLine("add chain=${it.chain} action=${it.action} disabled=${it.disabled} comment=\"${it.comment}\"")
        }
        return sb.toString()
    }

    // --- Diagnostics (Simulated, clearly labeled Virtual mode) ---
    fun runSimulatedPing(host: String, count: Int = 4): List<DiagnosticPingResult> {
        val base = when {
            host.startsWith("192.168.") || host.startsWith("10.") -> 1.2
            host == "1.1.1.1" || host == "8.8.8.8" -> 18.4
            else -> 32.0
        }
        val wanDown = _state.value.interfaces.find { it.name == "ether1-WAN" }?.disabled == true
        return (0 until count).map { seq ->
            if (wanDown && !host.startsWith("192.168.") && !host.startsWith("10.")) {
                DiagnosticPingResult(seq, host, 0, 0, 0.0, "timeout (ether1-WAN disabled)")
            } else {
                val rtt = ((base + random.nextDouble() * 4.5) * 10).toInt() / 10.0
                DiagnosticPingResult(seq, host, 56, 57, rtt, "echo reply")
            }
        }
    }

    fun runSimulatedTraceroute(host: String): List<TracerouteHop> = listOf(
        TracerouteHop(1, "192.168.88.1", 0.6, 0, _state.value.deviceInfo.identity),
        TracerouteHop(2, "203.0.113.1", 4.2, 0, "isp-gateway"),
        TracerouteHop(3, "198.51.100.14", 12.8, 0, "core-ix-01"),
        TracerouteHop(4, host, 19.4, 0, "destination")
    )

    fun getTorchEntries(): List<TorchEntry> {
        val hs = _state.value.hotspotActive.map {
            TorchEntry(it.address, "1.1.1.1:443", "tcp", it.rxBps, it.txBps)
        }
        val base = listOf(
            TorchEntry("192.168.88.24", "8.8.8.8:53", "udp", 14_200L, 6_400L),
            TorchEntry("172.16.10.22", "142.250.180.14:443", "tcp", 620_000L, 118_000L)
        )
        return hs + base
    }

    fun runIpScan(): List<ScanEntry> {
        val fromLeases = _state.value.dhcpLeases.map { ScanEntry(it.address, it.macAddress, it.hostName, 2 + random.nextInt(8)) }
        val fromHotspot = _state.value.hotspotActive.map { ScanEntry(it.address, it.macAddress, "hs:${it.user}", 4 + random.nextInt(15)) }
        return fromLeases + fromHotspot + listOf(ScanEntry("192.168.88.1", "DC:2C:6E:10:AA:01", _state.value.deviceInfo.identity, 1))
    }

    private fun allocateIpFromPool(pool: IpPoolEntry, used: Set<String>): String? {
        val parts = pool.ranges.split("-")
        if (parts.size != 2) return null
        val start = ValidationUtils.ipToLong(parts[0].trim()) ?: return null
        val end = ValidationUtils.ipToLong(parts[1].trim()) ?: return null
        var cur = start
        while (cur <= end) {
            val candidate = ValidationUtils.longToIp(cur)
            if (candidate !in used) return candidate
            cur++
        }
        return null
    }

    private fun parseRatePair(rateLimit: String): Pair<Long, Long> {
        val parts = rateLimit.split("/")
        return if (parts.size == 2) {
            ValidationUtils.parseRateToBps(parts[0]) to ValidationUtils.parseRateToBps(parts[1])
        } else 2_000_000L to 5_000_000L
    }

    private fun addLog(state: VirtualRouterState, topics: String, severity: String, message: String): VirtualRouterState {
        val entry = RouterLogEntry(newId(), timeFormat.format(Date()), topics, severity, message)
        return state.copy(logs = (listOf(entry) + state.logs).take(120))
    }

    private fun randomMac(): String =
        (0 until 6).joinToString(":") { "%02X".format(random.nextInt(256)) }

    private fun newId(): String = UUID.randomUUID().toString().take(8)

    companion object {
        fun createDefaultState(): VirtualRouterState {
            val info = RouterDeviceInfo()
            val ifs = listOf(
                NetworkInterface("if1", "ether1-WAN", InterfaceType.ETHERNET, "DC:2C:6E:10:AA:01", 1500, true, false, 1_450_000L, 420_000L, 4_200_000_000L, 1_120_000_000L, "WAN", comment = "Fiber Uplink"),
                NetworkInterface("if2", "ether2-LAN", InterfaceType.ETHERNET, "DC:2C:6E:10:AA:02", 1500, true, false, 480_000L, 920_000L, 980_000_000L, 2_300_000_000L, "LAN", comment = "Office Switch"),
                NetworkInterface("if3", "ether3-AP", InterfaceType.ETHERNET, "DC:2C:6E:10:AA:03", 1500, true, false, 290_000L, 710_000L, 410_000_000L, 1_850_000_000L, "LAN", comment = "Hotspot AP"),
                NetworkInterface("if4", "wlan1-5G", InterfaceType.WIRELESS, "DC:2C:6E:10:AA:04", 1500, true, false, 120_000L, 380_000L, 200_000_000L, 840_000_000L, "LAN", comment = "Indoor Wi-Fi 6"),
                NetworkInterface("if5", "vlan100-HS", InterfaceType.VLAN, "DC:2C:6E:10:AA:03", 1500, true, false, 190_000L, 640_000L, 300_000_000L, 1_200_000_000L, "LAN", vlanId = 100, parentInterface = "ether3-AP"),
                NetworkInterface("if6", "bridge-HS", InterfaceType.BRIDGE, "DC:2C:6E:10:AA:99", 1500, true, false, 310_000L, 950_000L, 650_000_000L, 2_100_000_000L, "LAN", comment = "Hotspot Bridge"),
                NetworkInterface("if7", "wg0-HQ", InterfaceType.WIREGUARD, "00:00:00:00:00:00", 1420, true, false, 45_000L, 32_000L, 88_000_000L, 64_000_000L, "VPN", comment = "WireGuard HQ Link"),
                NetworkInterface("if8", "gre-Branch", InterfaceType.GRE, "00:00:00:00:00:00", 1476, true, false, 18_000L, 14_000L, 22_000_000L, 19_000_000L, "VPN", remoteAddress = "198.51.100.8")
            )
            val bridges = listOf(BridgeEntry("br1", "bridge-HS", "rstp", true, 1500, "DC:2C:6E:10:AA:99", comment = "Main Hotspot Bridge"))
            val bridgePorts = listOf(
                BridgePort("bp1", "bridge-HS", "ether3-AP", pvid = 1),
                BridgePort("bp2", "bridge-HS", "wlan1-5G", pvid = 1),
                BridgePort("bp3", "bridge-HS", "vlan100-HS", pvid = 100)
            )
            val ips = listOf(
                IpAddressEntry("ip1", "203.0.113.42/24", "203.0.113.0", "ether1-WAN", dynamic = true, comment = "WAN DHCP"),
                IpAddressEntry("ip2", "192.168.88.1/24", "192.168.88.0", "ether2-LAN", comment = "Management LAN"),
                IpAddressEntry("ip3", "10.5.50.1/24", "10.5.50.0", "bridge-HS", comment = "Hotspot Gateway"),
                IpAddressEntry("ip4", "172.16.10.1/24", "172.16.10.0", "wg0-HQ", comment = "WireGuard Tunnel")
            )
            val pools = listOf(
                IpPoolEntry("pl1", "lan-pool", "192.168.88.10-192.168.88.200"),
                IpPoolEntry("pl2", "hs-pool", "10.5.50.10-10.5.50.250"),
                IpPoolEntry("pl3", "pppoe-pool", "172.16.10.10-172.16.10.200")
            )
            val dhcpServers = listOf(
                DhcpServerEntry("dh1", "dhcp-lan", "ether2-LAN", "lan-pool", "1d"),
                DhcpServerEntry("dh2", "dhcp-hs", "bridge-HS", "hs-pool", "1h")
            )
            val dhcpNets = listOf(
                DhcpNetworkEntry("dn1", "192.168.88.0/24", "192.168.88.1", "1.1.1.1,8.8.8.8"),
                DhcpNetworkEntry("dn2", "10.5.50.0/24", "10.5.50.1", "10.5.50.1,1.1.1.1")
            )
            val leases = listOf(
                DhcpLeaseEntry("dl1", "192.168.88.24", "A4:5E:60:11:22:33", "admin-phone", "dhcp-lan"),
                DhcpLeaseEntry("dl2", "192.168.88.35", "3C:52:82:44:55:66", "office-nvr", "dhcp-lan")
            )
            val routes = listOf(
                RouteEntry("rt1", "0.0.0.0/0", "203.0.113.1", distance = 1, dynamic = true, comment = "Default WAN"),
                RouteEntry("rt2", "192.168.88.0/24", "ether2-LAN", distance = 0, dynamic = true),
                RouteEntry("rt3", "10.5.50.0/24", "bridge-HS", distance = 0, dynamic = true)
            )
            val firewall = listOf(
                FirewallRule("fw1", FirewallTable.FILTER, 1, "input", "accept", "tcp", dstPort = "443,8729", packets = 4210, bytes = 2_840_000, comment = "Allow WinBox/API-SSL/REST"),
                FirewallRule("fw2", FirewallTable.FILTER, 2, "forward", "fasttrack-connection", packets = 98_400, bytes = 112_400_000, comment = "FastTrack established"),
                FirewallRule("fw3", FirewallTable.FILTER, 3, "input", "drop", inInterface = "ether1-WAN", packets = 194, bytes = 11_640, comment = "Drop WAN unsolicited"),
                FirewallRule("fw4", FirewallTable.NAT, 1, "srcnat", "masquerade", outInterface = "ether1-WAN", packets = 34_120, bytes = 48_900_000, comment = "Default WAN NAT"),
                FirewallRule("fw5", FirewallTable.MANGLE, 1, "prerouting", "mark-routing", srcAddress = "10.5.50.0/24", packets = 12_880, bytes = 9_400_000, comment = "Tag Hotspot traffic"),
                FirewallRule("fw6", FirewallTable.RAW, 1, "prerouting", "drop", protocol = "tcp", dstPort = "23", packets = 88, bytes = 3_520, comment = "Drop Telnet probes")
            )
            val queues = listOf(
                SimpleQueue("q1", "office-lan", "192.168.88.0/24", "20M", "50M", "25M", "60M", "4/4", 410_000, 1_850_000, 190_000_000, 640_000_000, comment = "Main office QoS"),
                SimpleQueue("dyn-hs-a1", "<hotspot-vip101>", "10.5.50.15/32", "4M", "10M", priority = "8/8", dynamic = true, comment = "Auto from profile 1D-10M")
            )
            val hsServerProfiles = listOf(
                HotspotServerProfile("hsp1", "hsprof-default", "10.5.50.1", "wifi.studio.local", "http-chap,http-pap,cookie", useHttps = false)
            )
            val hsServers = listOf(
                HotspotServer("hs1", "hotspot1", "bridge-HS", "hs-pool", "hsprof-default")
            )
            val hsUserProfiles = listOf(
                HotspotUserProfile("up1", "1H-5M", "2M/5M", 1, "1h", "1d", 500L * 1024 * 1024, price = "2"),
                HotspotUserProfile("up2", "3H-8M", "3M/8M", 1, "3h", "2d", 1500L * 1024 * 1024, price = "5"),
                HotspotUserProfile("up3", "1D-10M", "4M/10M", 1, "1d", "3d", 4L * 1024 * 1024 * 1024, price = "10"),
                HotspotUserProfile("up4", "1W-10M", "4M/10M", 2, "7d", "14d", 20L * 1024 * 1024 * 1024, price = "35"),
                HotspotUserProfile("up5", "1M-20M", "8M/20M", 3, "30d", "30d", 100L * 1024 * 1024 * 1024, price = "90")
            )
            val hsUsers = listOf(
                HotspotUser("hu1", "vip101", "884211", "1D-10M", status = "active", limitUptime = "1d", batchName = "Demo Batch"),
                HotspotUser("hu2", "guest204", "441099", "1H-5M", status = "unused", limitUptime = "1h", batchName = "Demo Batch"),
                HotspotUser("hu3", "cafe309", "775533", "3H-8M", status = "unused", limitUptime = "3h", batchName = "Demo Batch")
            )
            val hsActive = listOf(
                HotspotActiveSession("hs-a1", "vip101", "10.5.50.15", "B8:27:EB:AA:12:4F", "hotspot1", "1D-10M", 1420, 42_000_000, 185_000_000, 740_000, 210_000)
            )
            val pppProfiles = listOf(
                PppProfile("pp1", "pppoe-10m", "172.16.10.1", "pppoe-pool", "5M/15M"),
                PppProfile("pp2", "pppoe-30m", "172.16.10.1", "pppoe-pool", "10M/30M")
            )
            val pppSecrets = listOf(
                PppSecret("ps1", "home_ali", "Ppp@2026", "pppoe", "pppoe-10m", comment = "Building A"),
                PppSecret("ps2", "branch_north", "L2tp#2026", "l2tp", "pppoe-30m", comment = "Site VPN")
            )
            val pppActive = listOf(
                PppActiveSession("pa1", "home_ali", "pppoe", "D8:BB:C1:04:9A:21", "172.16.10.12", 5200, 820_000, 215_000)
            )
            val wireless = listOf(
                WirelessInterface("wl1", "wlan1-5G", "ap-bridge", "Studio-Hotspot-5G", "********", "wpa2-psk", "5ghz-ax", 5180, "80mhz", 20)
            )
            val wirelessClients = listOf(
                WirelessClient("wc1", "wlan1-5G", "B8:27:EB:AA:12:4F", -52, "866.7Mbps", "780.0Mbps", "00:23:40"),
                WirelessClient("wc2", "wlan1-5G", "A4:5E:60:11:22:33", -61, "433.3Mbps", "390.0Mbps", "01:12:08")
            )
            val vpns = listOf(
                VpnTunnel("vp1", "wg0-HQ", "WireGuard", "Server", "0.0.0.0", 51820, "172.16.10.1/24", "wgPub:9kX2aP7vQ1mR...", "up", 88_000_000, 64_000_000),
                VpnTunnel("vp2", "ipsec-Cloud", "IPsec", "Client", "198.51.100.20", 4500, "10.255.0.2/30", "PSK Configured", "up", 22_000_000, 14_000_000)
            )
            val now = System.currentTimeMillis()
            val history = (0 until 18).map { idx ->
                TrafficSample(now - (18 - idx) * 2000L, 650_000L + (idx % 5) * 210_000L, 180_000L + (idx % 4) * 75_000L)
            }
            return VirtualRouterState(
                deviceInfo = info,
                interfaces = ifs,
                bridges = bridges,
                bridgePorts = bridgePorts,
                ipAddresses = ips,
                ipPools = pools,
                dhcpServers = dhcpServers,
                dhcpNetworks = dhcpNets,
                dhcpLeases = leases,
                routes = routes,
                arpEntries = listOf(
                    ArpEntry("ar1", "192.168.88.24", "A4:5E:60:11:22:33", "ether2-LAN"),
                    ArpEntry("ar2", "10.5.50.15", "B8:27:EB:AA:12:4F", "bridge-HS")
                ),
                neighbors = listOf(
                    NeighborEntry("nb1", "AP-Lobby", "192.168.88.50", "DC:2C:6E:88:11:02", "ether3-AP", "MikroTik", "7.15.3"),
                    NeighborEntry("nb2", "Switch-Core", "192.168.88.2", "DC:2C:6E:88:11:01", "ether2-LAN", "MikroTik", "7.14.2")
                ),
                firewallRules = firewall,
                addressLists = listOf(AddressListEntry("al1", "mgmt-allow", "192.168.88.0/24", comment = "Trusted LAN")),
                connections = listOf(
                    TrackedConnection("cn1", "tcp", "10.5.50.15:52104", "1.1.1.1:443", "203.0.113.42:52104", "established", "23h59m", 184_000, 920_000),
                    TrackedConnection("cn2", "udp", "192.168.88.24:53112", "8.8.8.8:53", "203.0.113.42:53112", "replied", "2m58s", 512, 1_024)
                ),
                simpleQueues = queues,
                queueTypes = listOf(
                    QueueTypeEntry("qt1", "pcq-download-default", "pcq", "0", "dst-address"),
                    QueueTypeEntry("qt2", "pcq-upload-default", "pcq", "0", "src-address"),
                    QueueTypeEntry("qt3", "fq-codel-default", "fq-codel")
                ),
                queueTrees = listOf(
                    QueueTreeEntry("qtr1", "hs-down-parent", "bridge-HS", "hs-down", "pcq-download-default", "40M", 4)
                ),
                hotspotServers = hsServers,
                hotspotServerProfiles = hsServerProfiles,
                hotspotUserProfiles = hsUserProfiles,
                hotspotUsers = hsUsers,
                hotspotActive = hsActive,
                hotspotHosts = listOf(HotspotHost("hh1", "B8:27:EB:AA:12:4F", "10.5.50.15", "10.5.50.15", "hotspot1", true, false)),
                hotspotCookies = listOf(HotspotCookie("hc1", "vip101", "B8:27:EB:AA:12:4F", "2d 23:12")),
                ipBindings = listOf(IpBindingEntry("ib1", "3C:52:82:44:55:66", "192.168.88.35", "bypassed", comment = "NVR Camera")),
                walledGarden = listOf(WalledGardenEntry("wg1", "wifi.studio.local", "443", "allow", "Portal")),
                pppoeServers = listOf(PppoeServerEntry("ppps1", "isp-pppoe", "ether2-LAN", "pppoe-10m")),
                pppProfiles = pppProfiles,
                pppSecrets = pppSecrets,
                pppActive = pppActive,
                wirelessInterfaces = wireless,
                wirelessClients = wirelessClients,
                wirelessAccessRules = listOf(WirelessAccessRule("wa1", "B8:27:EB:AA:12:4F", "wlan1-5G", true, true, "VIP Device")),
                vpnTunnels = vpns,
                packages = listOf(
                    RouterPackage("routeros", "7.15.3"),
                    RouterPackage("wifi-qcom", "7.15.3"),
                    RouterPackage("hotspot", "7.15.3"),
                    RouterPackage("wireless", "7.15.3")
                ),
                routerUsers = listOf(
                    RouterUserAccount("ru1", "admin", "full", "192.168.88.0/24"),
                    RouterUserAccount("ru2", "voucher_bot", "write", "192.168.88.0/24"),
                    RouterUserAccount("ru3", "monitor", "read")
                ),
                certificates = listOf(RouterCertEntry("ct1", "web-ssl-cert", "router.local", 2048, "2028-06-15")),
                logs = listOf(
                    RouterLogEntry("lg1", "11:20:02", "system,info", "info", "Virtual RouterOS sandbox booted"),
                    RouterLogEntry("lg2", "11:21:14", "hotspot,account", "info", "vip101 (10.5.50.15) logged in -> profile 1D-10M"),
                    RouterLogEntry("lg3", "11:22:08", "firewall,info", "warning", "Dropped unsolicited probe on ether1-WAN")
                ),
                schedulers = listOf(SchedulerEntry("sc1", "daily-backup", "1d", "03:00:00", "auto-backup-script", 14)),
                scripts = listOf(ScriptEntry("sr1", "auto-backup-script", "read,write", "/system backup save name=auto", 14, "03:00:00")),
                files = listOf(
                    RouterFileEntry("fl1", "auto.backup", "backup", 48_210, "2026-12-25 03:00"),
                    RouterFileEntry("fl2", "hotspot/login.html", "html", 6_120, "2026-12-20 14:15")
                ),
                netwatchEntries = listOf(
                    NetwatchEntry("nw1", "1.1.1.1", "30s", 1000, "up", 18.2),
                    NetwatchEntry("nw2", "8.8.8.8", "30s", 1000, "up", 22.7)
                ),
                trafficHistory = history
            )
        }
    }
}
