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
import com.example.domain.validation.ValidationUtils
import com.example.simulation.VirtualRouterState
import com.example.ui.components.*
import com.example.ui.i18n.tr
import com.example.ui.theme.*

@Composable
fun PppScreen(
    lang: AppLanguage,
    virtualState: VirtualRouterState,
    isReal: Boolean,
    onAddSecret: (String, String, String, String, String) -> Unit,
    onSimConnect: (String) -> Unit,
    onDisconnect: (String) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            if (!isReal && tab == 0) {
                FloatingActionButton(onClick = { showAdd = true }) { Icon(Icons.Outlined.Add, contentDescription = "Add PPP secret") }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))
            ScrollableFilterTabs(listOf("Secrets", "Active", "PPPoE Servers", "Profiles"), tab) { tab = it }
            Spacer(Modifier.height(10.dp))

            if (isReal) {
                ModeNoticeBanner(tr(lang, "إدارة PPP متوفرة حالياً في الوضع الافتراضي.", "PPP editor runs in Virtual Mode."))
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                    when (tab) {
                        0 -> items(virtualState.pppSecrets, key = { it.id }) { s ->
                            WinBoxPanel(title = "${s.name}  (${s.service.uppercase()})", icon = Icons.Outlined.Key, trailing = {
                                FilledTonalButton(onClick = { onSimConnect(s.id) }) { Text(tr(lang, "اتصال", "Dial")) }
                            }) {
                                Text("Profile: ${s.profileName} • ${s.comment}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        1 -> items(virtualState.pppActive, key = { it.id }) { a ->
                            WinBoxPanel(title = "${a.name} (${a.address})", icon = Icons.Outlined.Cable, trailing = {
                                IconButton(onClick = { onDisconnect(a.id) }) { Icon(Icons.Outlined.Logout, contentDescription = "Disconnect", tint = StatusError) }
                            }) {
                                Text("${a.service.uppercase()} • ${a.callerId} • Uptime ${ValidationUtils.formatUptime(a.uptimeSeconds)}", style = MaterialTheme.typography.labelSmall)
                                Text("↓ ${ValidationUtils.formatBps(a.rxBps)}  ↑ ${ValidationUtils.formatBps(a.txBps)}", style = MaterialTheme.typography.labelSmall, color = StatusRunning)
                            }
                        }
                        2 -> items(virtualState.pppoeServers, key = { it.id }) { ps ->
                            WinBoxPanel(title = ps.serviceName, icon = Icons.Outlined.Router) {
                                Text("Interface: ${ps.interfaceName} • Profile: ${ps.defaultProfile} • Auth: ${ps.authMethods}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        3 -> items(virtualState.pppProfiles, key = { it.id }) { p ->
                            WinBoxPanel(title = p.name, icon = Icons.Outlined.Badge) {
                                Text("Local: ${p.localAddress} • Remote: ${p.remoteAddress} • Rate: ${p.rateLimit}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }
        var service by remember { mutableStateOf("pppoe") }
        var profile by remember { mutableStateOf(virtualState.pppProfiles.firstOrNull()?.name ?: "pppoe-10m") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Add PPP Secret") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Username") }, singleLine = true)
                    OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text("Password") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("pppoe", "l2tp", "sstp", "pptp").forEach { s ->
                            FilterChip(selected = service == s, onClick = { service = s }, label = { Text(s.uppercase()) })
                        }
                    }
                    OutlinedTextField(value = profile, onValueChange = { profile = it }, label = { Text("Profile") }, singleLine = true)
                }
            },
            confirmButton = { Button(onClick = { onAddSecret(name, pass, service, profile, ""); showAdd = false }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun WirelessScreen(
    lang: AppLanguage,
    virtualState: VirtualRouterState,
    onUpdateWireless: (String, String, String, String, Int, Int, Boolean) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Spacer(Modifier.height(8.dp))
        ScrollableFilterTabs(listOf("Interfaces", "Clients", "Access List"), tab) { tab = it }
        Spacer(Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            when (tab) {
                0 -> items(virtualState.wirelessInterfaces, key = { it.id }) { w ->
                    var ssid by remember(w.ssid) { mutableStateOf(w.ssid) }
                    var freq by remember(w.frequencyMhz) { mutableStateOf(w.frequencyMhz.toString()) }
                    var txPow by remember(w.txPowerDbm) { mutableStateOf(w.txPowerDbm.toString()) }
                    var sec by remember(w.securityProfile) { mutableStateOf(w.securityProfile) }
                    var enabled by remember(w.disabled) { mutableStateOf(!w.disabled) }
                    WinBoxPanel(title = "${w.name} (${w.band})", icon = Icons.Outlined.Wifi, trailing = {
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }) {
                        OutlinedTextField(value = ssid, onValueChange = { ssid = it }, label = { Text("SSID") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = freq, onValueChange = { freq = it.filter(Char::isDigit) }, label = { Text("Freq MHz") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = txPow, onValueChange = { txPow = it.filter(Char::isDigit) }, label = { Text("Tx dBm") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(value = sec, onValueChange = { sec = it }, label = { Text("Security") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { onUpdateWireless(w.id, ssid, sec, w.band, freq.toIntOrNull() ?: w.frequencyMhz, txPow.toIntOrNull() ?: w.txPowerDbm, !enabled) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) { Text(tr(lang, "تطبيق إعدادات Wi-Fi", "Apply Wi-Fi Settings")) }
                    }
                }
                1 -> items(virtualState.wirelessClients, key = { it.id }) { c ->
                    val sigColor = if (c.signalDbm > -60) StatusRunning else if (c.signalDbm > -75) StatusWarning else StatusError
                    WinBoxPanel(title = c.macAddress, icon = Icons.Outlined.SignalWifi4Bar, trailing = {
                        StatusFlagBadge("${c.signalDbm} dBm", sigColor)
                    }) {
                        Text("${c.interfaceName} • Tx ${c.txRate} / Rx ${c.rxRate} • Up ${c.uptime}", style = MaterialTheme.typography.labelSmall)
                    }
                }
                2 -> items(virtualState.wirelessAccessRules, key = { it.id }) { r ->
                    WinBoxPanel(title = r.macAddress, icon = Icons.Outlined.VerifiedUser) {
                        Text("If: ${r.interfaceName} • Auth: ${r.authentication} • Fwd: ${r.forwarding} • ${r.comment}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun VpnScreen(
    lang: AppLanguage,
    virtualState: VirtualRouterState,
    onAddVpn: (String, String, String, String, Int, String) -> Unit,
    onToggleVpn: (String) -> Unit
) {
    var showAdd by remember { mutableStateOf(false) }
    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { showAdd = true }) { Icon(Icons.Outlined.Add, contentDescription = "Add VPN tunnel") }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(virtualState.vpnTunnels, key = { it.id }) { v ->
                WinBoxPanel(
                    title = "${v.name}  •  ${v.type}",
                    icon = Icons.Outlined.VpnLock,
                    trailing = {
                        StatusFlagBadge(v.status.uppercase(), if (v.status == "up" && !v.disabled) StatusRunning else StatusError)
                        Switch(checked = !v.disabled, onCheckedChange = { onToggleVpn(v.id) }, modifier = Modifier.padding(start = 6.dp))
                    }
                ) {
                    Text("${v.role} • ${v.endpoint}:${v.listenPort} • Local: ${v.localAddress}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
                    if (v.publicKeyPreview.isNotBlank()) Text("Key: ${v.publicKeyPreview}", style = MaterialTheme.typography.labelSmall, color = StatusInfo)
                    Text("Rx ${ValidationUtils.formatBytes(v.rxBytes)} / Tx ${ValidationUtils.formatBytes(v.txBytes)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("wg-branch") }
        var type by remember { mutableStateOf("WireGuard") }
        var role by remember { mutableStateOf("Client") }
        var endpoint by remember { mutableStateOf("198.51.100.50") }
        var port by remember { mutableStateOf("51820") }
        var localAddr by remember { mutableStateOf("10.200.0.2/24") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(tr(lang, "إضافة نفق VPN", "Add VPN Tunnel")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScrollableFilterTabs(listOf("WireGuard", "IPsec", "L2TP", "SSTP", "OpenVPN"), listOf("WireGuard", "IPsec", "L2TP", "SSTP", "OpenVPN").indexOf(type)) {
                        type = listOf("WireGuard", "IPsec", "L2TP", "SSTP", "OpenVPN")[it]
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Server", "Client").forEach { r -> FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r) }) }
                    }
                    OutlinedTextField(value = endpoint, onValueChange = { endpoint = it }, label = { Text("Endpoint") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = port, onValueChange = { port = it.filter(Char::isDigit) }, label = { Text("Port") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = localAddr, onValueChange = { localAddr = it }, label = { Text("Tunnel IP") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                }
            },
            confirmButton = { Button(onClick = { onAddVpn(name, type, role, endpoint, port.toIntOrNull() ?: 51820, localAddr); showAdd = false }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}
