package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppLanguage
import com.example.domain.model.OperatingMode
import com.example.simulation.VirtualRouterState
import com.example.ui.RealRouterRuntimeState
import com.example.ui.components.*
import com.example.ui.i18n.tr
import com.example.ui.theme.*

@Composable
fun IpScreen(
    lang: AppLanguage,
    mode: OperatingMode,
    virtualState: VirtualRouterState,
    realState: RealRouterRuntimeState,
    onAddIp: (String, String, String) -> Unit,
    onDeleteIp: (String) -> Unit,
    onAddPool: (String, String) -> Unit,
    onAddDhcpServer: (String, String, String, String) -> Unit,
    onSimulateLease: (String, String) -> Unit,
    onUpdateDns: (String, Boolean) -> Unit,
    onAddRoute: (String, String, Int, String) -> Unit,
    onToggleDdns: (Boolean) -> Unit
) {
    val isReal = mode == OperatingMode.REAL
    var tab by remember { mutableIntStateOf(0) }
    var showAddIp by remember { mutableStateOf(false) }
    var showAddPool by remember { mutableStateOf(false) }
    var showAddDhcp by remember { mutableStateOf(false) }
    var showAddRoute by remember { mutableStateOf(false) }

    val tabs = listOf(
        "Addresses",
        "DHCP",
        "Pools",
        "DNS",
        "Routes",
        "ARP",
        "Neighbors",
        "Cloud"
    )

    Scaffold(
        floatingActionButton = {
            if (!isReal && tab in listOf(0, 1, 2, 4)) {
                FloatingActionButton(onClick = {
                    when (tab) {
                        0 -> showAddIp = true
                        1 -> showAddDhcp = true
                        2 -> showAddPool = true
                        4 -> showAddRoute = true
                    }
                }) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add IP config")
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))
            ScrollableFilterTabs(tabs, tab) { tab = it }
            Spacer(Modifier.height(10.dp))

            when (tab) {
                0 -> {
                    val list = if (isReal) realState.ipAddresses else virtualState.ipAddresses
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                        if (list.isEmpty()) item { EmptyPlaceholder(Icons.Outlined.Language, tr(lang, "لا توجد عناوين IP", "No IP addresses")) }
                        items(list, key = { it.id }) { ip ->
                            WinBoxPanel(
                                title = ip.address,
                                icon = Icons.Outlined.Language,
                                trailing = {
                                    if (ip.dynamic) StatusFlagBadge("D", StatusInfo)
                                    if (!isReal && !ip.dynamic) {
                                        IconButton(onClick = { onDeleteIp(ip.id) }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete IP", tint = StatusError)
                                        }
                                    }
                                }
                            ) {
                                Text("Interface: ${ip.interfaceName}  •  Network: ${ip.network}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
                                if (ip.comment.isNotBlank()) Text(ip.comment, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                1 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                        item {
                            WinBoxPanel(title = "DHCP Servers", icon = Icons.Outlined.Dns, countBadge = virtualState.dhcpServers.size) {
                                virtualState.dhcpServers.forEach { s ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(s.name, fontWeight = FontWeight.SemiBold)
                                            Text("${s.interfaceName} • pool=${s.addressPool} • lease=${s.leaseTime}", style = MaterialTheme.typography.labelSmall)
                                        }
                                        if (!isReal) {
                                            FilledTonalButton(onClick = { onSimulateLease(s.name, "dev-${System.currentTimeMillis() % 1000}") }) {
                                                Text(tr(lang, "محاكاة عقد", "Sim Lease"))
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                        item {
                            WinBoxPanel(title = "DHCP Leases", icon = Icons.Outlined.Devices, countBadge = virtualState.dhcpLeases.size) {
                                virtualState.dhcpLeases.forEach { l ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column {
                                            Text("${l.address}  (${l.hostName})", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
                                            Text("${l.macAddress} • ${l.serverName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        StatusFlagBadge(l.status.uppercase(), StatusRunning)
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                        items(virtualState.ipPools, key = { it.id }) { p ->
                            WinBoxPanel(title = p.name, icon = Icons.Outlined.GridOn) {
                                Text(p.ranges, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                3 -> {
                    var servers by remember(virtualState.dnsConfig.servers) { mutableStateOf(virtualState.dnsConfig.servers) }
                    var allowRemote by remember(virtualState.dnsConfig.allowRemoteRequests) { mutableStateOf(virtualState.dnsConfig.allowRemoteRequests) }
                    WinBoxPanel(title = "DNS Settings", icon = Icons.Outlined.TravelExplore) {
                        OutlinedTextField(value = servers, onValueChange = { servers = it }, label = { Text("DNS Servers (comma-separated)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = allowRemote, onCheckedChange = { allowRemote = it })
                            Text(tr(lang, "السماح بالاستعلامات البعيدة", "Allow Remote Requests"))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Cache: ${virtualState.dnsConfig.cacheUsedKb} / ${virtualState.dnsConfig.cacheSizeKb} KiB", style = MaterialTheme.typography.labelSmall)
                        Spacer(Modifier.height(10.dp))
                        if (!isReal) {
                            Button(onClick = { onUpdateDns(servers, allowRemote) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                Text(tr(lang, "تطبيق DNS", "Apply DNS"))
                            }
                        }
                    }
                }
                4 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                        items(virtualState.routes, key = { it.id }) { r ->
                            WinBoxPanel(
                                title = r.dstAddress,
                                icon = Icons.Outlined.AltRoute,
                                trailing = {
                                    StatusFlagBadge(if (r.active) "AS" else "I", if (r.active) StatusRunning else StatusWarning)
                                    if (r.dynamic) { Spacer(Modifier.width(4.dp)); StatusFlagBadge("D", StatusInfo) }
                                }
                            ) {
                                Text("Gateway: ${r.gateway}  •  Dist: ${r.distance}  •  Table: ${r.routingTable}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                5 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(virtualState.arpEntries, key = { it.id }) { a ->
                            WinBoxPanel(title = a.address, icon = Icons.Outlined.Link) {
                                Text("${a.macAddress}  •  ${a.interfaceName}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                6 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(virtualState.neighbors, key = { it.id }) { n ->
                            WinBoxPanel(title = "${n.identity} (${n.address})", icon = Icons.Outlined.Radar) {
                                Text("${n.platform} v${n.version} • ${n.interfaceName} • ${n.macAddress}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                7 -> {
                    WinBoxPanel(title = "Cloud / DDNS", icon = Icons.Outlined.Cloud) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(tr(lang, "تفعيل Cloud DDNS", "Enable Cloud DDNS"), fontWeight = FontWeight.SemiBold)
                                Text(virtualState.ddnsHostname, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = StatusInfo)
                            }
                            Switch(checked = virtualState.ddnsEnabled, onCheckedChange = onToggleDdns, enabled = !isReal)
                        }
                    }
                }
            }
        }
    }

    if (showAddIp) {
        var cidr by remember { mutableStateOf("192.168.50.1/24") }
        var iface by remember { mutableStateOf(virtualState.interfaces.firstOrNull()?.name ?: "ether2-LAN") }
        var comment by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddIp = false },
            title = { Text(tr(lang, "إضافة عنوان IP", "Add IP Address")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = cidr, onValueChange = { cidr = it }, label = { Text("Address (CIDR)") }, singleLine = true)
                    OutlinedTextField(value = iface, onValueChange = { iface = it }, label = { Text("Interface") }, singleLine = true)
                    OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text("Comment") }, singleLine = true)
                }
            },
            confirmButton = { Button(onClick = { onAddIp(cidr, iface, comment); showAddIp = false }) { Text(tr(lang, "إضافة", "Add")) } },
            dismissButton = { TextButton(onClick = { showAddIp = false }) { Text(tr(lang, "إلغاء", "Cancel")) } }
        )
    }

    if (showAddPool) {
        var name by remember { mutableStateOf("") }
        var ranges by remember { mutableStateOf("192.168.50.10-192.168.50.250") }
        AlertDialog(
            onDismissRequest = { showAddPool = false },
            title = { Text(tr(lang, "إضافة IP Pool", "Add IP Pool")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Pool Name") }, singleLine = true)
                    OutlinedTextField(value = ranges, onValueChange = { ranges = it }, label = { Text("Range (start-end)") }, singleLine = true)
                }
            },
            confirmButton = { Button(onClick = { onAddPool(name, ranges); showAddPool = false }) { Text(tr(lang, "حفظ", "Save")) } },
            dismissButton = { TextButton(onClick = { showAddPool = false }) { Text(tr(lang, "إلغاء", "Cancel")) } }
        )
    }

    if (showAddDhcp) {
        var name by remember { mutableStateOf("dhcp-new") }
        var iface by remember { mutableStateOf(virtualState.interfaces.firstOrNull()?.name ?: "ether2-LAN") }
        var pool by remember { mutableStateOf(virtualState.ipPools.firstOrNull()?.name ?: "") }
        var lease by remember { mutableStateOf("1d") }
        AlertDialog(
            onDismissRequest = { showAddDhcp = false },
            title = { Text(tr(lang, "إضافة خادم DHCP", "Add DHCP Server")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = iface, onValueChange = { iface = it }, label = { Text("Interface") }, singleLine = true)
                    OutlinedTextField(value = pool, onValueChange = { pool = it }, label = { Text("IP Pool") }, singleLine = true)
                    OutlinedTextField(value = lease, onValueChange = { lease = it }, label = { Text("Lease Time") }, singleLine = true)
                }
            },
            confirmButton = { Button(onClick = { onAddDhcpServer(name, iface, pool, lease); showAddDhcp = false }) { Text(tr(lang, "إضافة", "Add")) } },
            dismissButton = { TextButton(onClick = { showAddDhcp = false }) { Text(tr(lang, "إلغاء", "Cancel")) } }
        )
    }

    if (showAddRoute) {
        var dst by remember { mutableStateOf("10.20.0.0/16") }
        var gw by remember { mutableStateOf("203.0.113.1") }
        var dist by remember { mutableStateOf("1") }
        AlertDialog(
            onDismissRequest = { showAddRoute = false },
            title = { Text(tr(lang, "إضافة مسار Route", "Add Route")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = dst, onValueChange = { dst = it }, label = { Text("Dst Address") }, singleLine = true)
                    OutlinedTextField(value = gw, onValueChange = { gw = it }, label = { Text("Gateway") }, singleLine = true)
                    OutlinedTextField(value = dist, onValueChange = { dist = it.filter(Char::isDigit) }, label = { Text("Distance") }, singleLine = true)
                }
            },
            confirmButton = { Button(onClick = { onAddRoute(dst, gw, dist.toIntOrNull() ?: 1, ""); showAddRoute = false }) { Text(tr(lang, "إضافة", "Add")) } },
            dismissButton = { TextButton(onClick = { showAddRoute = false }) { Text(tr(lang, "إلغاء", "Cancel")) } }
        )
    }
}
