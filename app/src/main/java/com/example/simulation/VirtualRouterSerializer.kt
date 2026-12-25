package com.example.simulation

import com.example.domain.model.*
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure org.json serializer/deserializer for persisting VirtualRouterState snapshots in Room.
 */
object VirtualRouterSerializer {

    fun toJson(state: VirtualRouterState): String {
        val root = JSONObject()
        val info = JSONObject().apply {
            put("identity", state.deviceInfo.identity)
            put("boardName", state.deviceInfo.boardName)
            put("version", state.deviceInfo.version)
            put("uptimeSeconds", state.deviceInfo.uptimeSeconds)
            put("cpuLoadPercent", state.deviceInfo.cpuLoadPercent)
            put("licenseLevel", state.deviceInfo.licenseLevel)
        }
        root.put("deviceInfo", info)
        root.put("clockTimezone", state.clockTimezone)
        root.put("ddnsEnabled", state.ddnsEnabled)
        root.put("ddnsHostname", state.ddnsHostname)

        root.put("interfaces", JSONArray().apply {
            state.interfaces.forEach { i ->
                put(JSONObject().apply {
                    put("id", i.id); put("name", i.name); put("type", i.type.name)
                    put("mac", i.macAddress); put("mtu", i.mtu); put("running", i.running)
                    put("disabled", i.disabled); put("list", i.interfaceList)
                    put("vlanId", i.vlanId ?: -1); put("parent", i.parentInterface ?: "")
                    put("remote", i.remoteAddress ?: ""); put("comment", i.comment)
                })
            }
        })

        root.put("bridges", JSONArray().apply {
            state.bridges.forEach { b ->
                put(JSONObject().apply {
                    put("id", b.id); put("name", b.name); put("stp", b.stpMode)
                    put("vlan", b.vlanFiltering); put("mtu", b.mtu); put("mac", b.macAddress)
                    put("disabled", b.disabled); put("comment", b.comment)
                })
            }
        })

        root.put("bridgePorts", JSONArray().apply {
            state.bridgePorts.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id); put("bridge", p.bridgeName); put("iface", p.interfaceName)
                    put("pvid", p.pvid); put("cost", p.pathCost); put("disabled", p.disabled)
                })
            }
        })

        root.put("ipAddresses", JSONArray().apply {
            state.ipAddresses.forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id); put("address", a.address); put("network", a.network)
                    put("iface", a.interfaceName); put("dynamic", a.dynamic)
                    put("disabled", a.disabled); put("comment", a.comment)
                })
            }
        })

        root.put("ipPools", JSONArray().apply {
            state.ipPools.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id); put("name", p.name); put("ranges", p.ranges); put("next", p.nextPool)
                })
            }
        })

        root.put("dhcpServers", JSONArray().apply {
            state.dhcpServers.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id); put("name", s.name); put("iface", s.interfaceName)
                    put("pool", s.addressPool); put("lease", s.leaseTime); put("disabled", s.disabled)
                })
            }
        })

        root.put("firewallRules", JSONArray().apply {
            state.firewallRules.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id); put("table", r.table.name); put("order", r.order)
                    put("chain", r.chain); put("action", r.action); put("protocol", r.protocol)
                    put("src", r.srcAddress); put("dst", r.dstAddress); put("dstPort", r.dstPort)
                    put("inIf", r.inInterface); put("outIf", r.outInterface)
                    put("packets", r.packets); put("bytes", r.bytes)
                    put("disabled", r.disabled); put("comment", r.comment)
                })
            }
        })

        root.put("simpleQueues", JSONArray().apply {
            state.simpleQueues.forEach { q ->
                put(JSONObject().apply {
                    put("id", q.id); put("name", q.name); put("target", q.target)
                    put("up", q.maxLimitUpload); put("down", q.maxLimitDownload)
                    put("burstUp", q.burstLimitUpload); put("burstDown", q.burstLimitDownload)
                    put("priority", q.priority); put("dynamic", q.dynamic)
                    put("disabled", q.disabled); put("comment", q.comment)
                })
            }
        })

        root.put("hotspotServers", JSONArray().apply {
            state.hotspotServers.forEach { hs ->
                put(JSONObject().apply {
                    put("id", hs.id); put("name", hs.name); put("iface", hs.interfaceName)
                    put("pool", hs.addressPool); put("profile", hs.profileName)
                    put("disabled", hs.disabled)
                })
            }
        })

        root.put("hotspotUserProfiles", JSONArray().apply {
            state.hotspotUserProfiles.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id); put("name", p.name); put("rateLimit", p.rateLimit)
                    put("sharedUsers", p.sharedUsers); put("sessionTimeout", p.sessionTimeout)
                    put("validity", p.validity); put("dataLimitBytes", p.dataLimitBytes)
                    put("price", p.price); put("comment", p.comment)
                })
            }
        })

        root.put("hotspotUsers", JSONArray().apply {
            state.hotspotUsers.forEach { u ->
                put(JSONObject().apply {
                    put("id", u.id); put("name", u.name); put("password", u.password)
                    put("profile", u.profileName); put("server", u.serverName)
                    put("limitUptime", u.limitUptime); put("limitBytes", u.limitBytesTotal)
                    put("status", u.status); put("batch", u.batchName)
                    put("disabled", u.disabled); put("comment", u.comment)
                })
            }
        })

        root.put("pppSecrets", JSONArray().apply {
            state.pppSecrets.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id); put("name", s.name); put("password", s.password)
                    put("service", s.service); put("profile", s.profileName)
                    put("remote", s.remoteAddress); put("disabled", s.disabled); put("comment", s.comment)
                })
            }
        })

        root.put("wireless", JSONArray().apply {
            state.wirelessInterfaces.forEach { w ->
                put(JSONObject().apply {
                    put("id", w.id); put("name", w.name); put("ssid", w.ssid)
                    put("security", w.securityProfile); put("band", w.band)
                    put("freq", w.frequencyMhz); put("disabled", w.disabled)
                })
            }
        })

        root.put("vpnTunnels", JSONArray().apply {
            state.vpnTunnels.forEach { v ->
                put(JSONObject().apply {
                    put("id", v.id); put("name", v.name); put("type", v.type)
                    put("role", v.role); put("endpoint", v.endpoint); put("port", v.listenPort)
                    put("local", v.localAddress); put("key", v.publicKeyPreview)
                    put("status", v.status); put("disabled", v.disabled)
                })
            }
        })

        root.put("dnsServers", state.dnsConfig.servers)
        root.put("dnsAllowRemote", state.dnsConfig.allowRemoteRequests)
        return root.toString()
    }

    fun applyJson(base: VirtualRouterState, json: String): VirtualRouterState {
        return runCatching {
            val root = JSONObject(json)
            val infoObj = root.optJSONObject("deviceInfo")
            val updatedInfo = if (infoObj != null) base.deviceInfo.copy(
                identity = infoObj.optString("identity", base.deviceInfo.identity),
                boardName = infoObj.optString("boardName", base.deviceInfo.boardName),
                version = infoObj.optString("version", base.deviceInfo.version),
                uptimeSeconds = infoObj.optLong("uptimeSeconds", base.deviceInfo.uptimeSeconds)
            ) else base.deviceInfo

            val interfaces = root.optJSONArray("interfaces")?.let { arr ->
                (0 until arr.length()).map { idx ->
                    val o = arr.getJSONObject(idx)
                    NetworkInterface(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        type = runCatching { InterfaceType.valueOf(o.getString("type")) }.getOrDefault(InterfaceType.ETHERNET),
                        macAddress = o.optString("mac", "00:00:00:00:00:00"),
                        mtu = o.optInt("mtu", 1500),
                        running = o.optBoolean("running", true),
                        disabled = o.optBoolean("disabled", false),
                        interfaceList = o.optString("list", "LAN"),
                        vlanId = o.optInt("vlanId", -1).takeIf { it > 0 },
                        parentInterface = o.optString("parent", "").ifEmpty { null },
                        remoteAddress = o.optString("remote", "").ifEmpty { null },
                        comment = o.optString("comment", "")
                    )
                }
            } ?: base.interfaces

            val ipAddresses = root.optJSONArray("ipAddresses")?.let { arr ->
                (0 until arr.length()).map { idx ->
                    val o = arr.getJSONObject(idx)
                    IpAddressEntry(
                        id = o.getString("id"),
                        address = o.getString("address"),
                        network = o.optString("network", ""),
                        interfaceName = o.getString("iface"),
                        dynamic = o.optBoolean("dynamic", false),
                        disabled = o.optBoolean("disabled", false),
                        comment = o.optString("comment", "")
                    )
                }
            } ?: base.ipAddresses

            val ipPools = root.optJSONArray("ipPools")?.let { arr ->
                (0 until arr.length()).map { idx ->
                    val o = arr.getJSONObject(idx)
                    IpPoolEntry(o.getString("id"), o.getString("name"), o.getString("ranges"), o.optString("next", ""))
                }
            } ?: base.ipPools

            val dhcpServers = root.optJSONArray("dhcpServers")?.let { arr ->
                (0 until arr.length()).map { idx ->
                    val o = arr.getJSONObject(idx)
                    DhcpServerEntry(o.getString("id"), o.getString("name"), o.getString("iface"), o.getString("pool"), o.optString("lease", "1d"), o.optBoolean("disabled", false))
                }
            } ?: base.dhcpServers

            val firewallRules = root.optJSONArray("firewallRules")?.let { arr ->
                (0 until arr.length()).map { idx ->
                    val o = arr.getJSONObject(idx)
                    FirewallRule(
                        id = o.getString("id"),
                        table = runCatching { FirewallTable.valueOf(o.getString("table")) }.getOrDefault(FirewallTable.FILTER),
                        order = o.optInt("order", idx + 1),
                        chain = o.getString("chain"),
                        action = o.getString("action"),
                        protocol = o.optString("protocol", ""),
                        srcAddress = o.optString("src", ""),
                        dstAddress = o.optString("dst", ""),
                        dstPort = o.optString("dstPort", ""),
                        inInterface = o.optString("inIf", ""),
                        outInterface = o.optString("outIf", ""),
                        packets = o.optLong("packets", 0L),
                        bytes = o.optLong("bytes", 0L),
                        disabled = o.optBoolean("disabled", false),
                        comment = o.optString("comment", "")
                    )
                }
            } ?: base.firewallRules

            val simpleQueues = root.optJSONArray("simpleQueues")?.let { arr ->
                (0 until arr.length()).map { idx ->
                    val o = arr.getJSONObject(idx)
                    SimpleQueue(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        target = o.getString("target"),
                        maxLimitUpload = o.getString("up"),
                        maxLimitDownload = o.getString("down"),
                        burstLimitUpload = o.optString("burstUp", ""),
                        burstLimitDownload = o.optString("burstDown", ""),
                        priority = o.optString("priority", "8/8"),
                        dynamic = o.optBoolean("dynamic", false),
                        disabled = o.optBoolean("disabled", false),
                        comment = o.optString("comment", "")
                    )
                }
            } ?: base.simpleQueues

            val hotspotServers = root.optJSONArray("hotspotServers")?.let { arr ->
                (0 until arr.length()).map { idx ->
                    val o = arr.getJSONObject(idx)
                    HotspotServer(o.getString("id"), o.getString("name"), o.getString("iface"), o.getString("pool"), o.getString("profile"), disabled = o.optBoolean("disabled", false))
                }
            } ?: base.hotspotServers

            val userProfiles = root.optJSONArray("hotspotUserProfiles")?.let { arr ->
                (0 until arr.length()).map { idx ->
                    val o = arr.getJSONObject(idx)
                    HotspotUserProfile(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        rateLimit = o.getString("rateLimit"),
                        sharedUsers = o.optInt("sharedUsers", 1),
                        sessionTimeout = o.optString("sessionTimeout", "1h"),
                        validity = o.optString("validity", "1d"),
                        dataLimitBytes = o.optLong("dataLimitBytes", 0L),
                        price = o.optString("price", ""),
                        comment = o.optString("comment", "")
                    )
                }
            } ?: base.hotspotUserProfiles

            val hotspotUsers = root.optJSONArray("hotspotUsers")?.let { arr ->
                (0 until arr.length()).map { idx ->
                    val o = arr.getJSONObject(idx)
                    HotspotUser(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        password = o.optString("password", ""),
                        profileName = o.getString("profile"),
                        serverName = o.optString("server", "all"),
                        limitUptime = o.optString("limitUptime", ""),
                        limitBytesTotal = o.optLong("limitBytes", 0L),
                        status = o.optString("status", "unused"),
                        batchName = o.optString("batch", ""),
                        disabled = o.optBoolean("disabled", false),
                        comment = o.optString("comment", "")
                    )
                }
            } ?: base.hotspotUsers

            val pppSecrets = root.optJSONArray("pppSecrets")?.let { arr ->
                (0 until arr.length()).map { idx ->
                    val o = arr.getJSONObject(idx)
                    PppSecret(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        password = o.optString("password", ""),
                        service = o.optString("service", "pppoe"),
                        profileName = o.getString("profile"),
                        remoteAddress = o.optString("remote", ""),
                        disabled = o.optBoolean("disabled", false),
                        comment = o.optString("comment", "")
                    )
                }
            } ?: base.pppSecrets

            val vpnTunnels = root.optJSONArray("vpnTunnels")?.let { arr ->
                (0 until arr.length()).map { idx ->
                    val o = arr.getJSONObject(idx)
                    VpnTunnel(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        type = o.getString("type"),
                        role = o.getString("role"),
                        endpoint = o.optString("endpoint", ""),
                        listenPort = o.optInt("port", 51820),
                        localAddress = o.optString("local", ""),
                        publicKeyPreview = o.optString("key", ""),
                        status = o.optString("status", "up"),
                        disabled = o.optBoolean("disabled", false)
                    )
                }
            } ?: base.vpnTunnels

            base.copy(
                deviceInfo = updatedInfo,
                interfaces = interfaces,
                ipAddresses = ipAddresses,
                ipPools = ipPools,
                dhcpServers = dhcpServers,
                firewallRules = firewallRules,
                simpleQueues = simpleQueues,
                hotspotServers = hotspotServers,
                hotspotUserProfiles = userProfiles,
                hotspotUsers = hotspotUsers,
                pppSecrets = pppSecrets,
                vpnTunnels = vpnTunnels,
                clockTimezone = root.optString("clockTimezone", base.clockTimezone),
                ddnsEnabled = root.optBoolean("ddnsEnabled", base.ddnsEnabled),
                ddnsHostname = root.optString("ddnsHostname", base.ddnsHostname),
                dnsConfig = base.dnsConfig.copy(
                    servers = root.optString("dnsServers", base.dnsConfig.servers),
                    allowRemoteRequests = root.optBoolean("dnsAllowRemote", base.dnsConfig.allowRemoteRequests)
                )
            )
        }.getOrDefault(base)
    }
}
