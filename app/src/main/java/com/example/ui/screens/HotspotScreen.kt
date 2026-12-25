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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.*
import com.example.domain.validation.ValidationUtils
import com.example.simulation.VirtualRouterState
import com.example.ui.RealRouterRuntimeState
import com.example.ui.components.*
import com.example.ui.i18n.tr
import com.example.ui.theme.*

@Composable
fun HotspotScreen(
    lang: AppLanguage,
    mode: OperatingMode,
    virtualState: VirtualRouterState,
    realState: RealRouterRuntimeState,
    onAddServer: (String, String, String, String) -> Unit,
    onAddProfile: (String, String, Int, String, String, Long, String) -> Unit,
    onAddUser: (String, String, String, String) -> Unit,
    onSimLogin: (String) -> Unit,
    onDisconnectVirtual: (String) -> Unit,
    onDisconnectReal: (HotspotActiveSession) -> Unit,
    onToggleUser: (String) -> Unit,
    onDeleteUser: (String) -> Unit,
    onAddBinding: (String, String, String, String) -> Unit,
    onAddWalledGarden: (String, String, String) -> Unit,
    onSaveLoginPage: (HotspotLoginPageSettings) -> Unit
) {
    val isReal = mode == OperatingMode.REAL
    var tab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var showAddProfile by remember { mutableStateOf(false) }
    var showAddUser by remember { mutableStateOf(false) }
    var showAddServer by remember { mutableStateOf(false) }
    var showAddBinding by remember { mutableStateOf(false) }
    var showAddGarden by remember { mutableStateOf(false) }

    val tabs = listOf(
        "Users", "Active", "Profiles", "Servers", "Srv Prof", "Hosts", "Cookies", "Bindings", "Garden", "Login UI"
    )
    val userList = if (isReal) realState.hotspotUsers else virtualState.hotspotUsers
    val activeList = if (isReal) realState.hotspotActive else virtualState.hotspotActive
    val profileList = if (isReal) realState.hotspotProfiles else virtualState.hotspotUserProfiles

    Scaffold(
        floatingActionButton = {
            if (!isReal && tab in listOf(0, 2, 3, 7, 8)) {
                FloatingActionButton(
                    onClick = {
                        when (tab) {
                            0 -> showAddUser = true
                            2 -> showAddProfile = true
                            3 -> showAddServer = true
                            7 -> showAddBinding = true
                            8 -> showAddGarden = true
                        }
                    },
                    modifier = Modifier.testTag("hotspot_add_fab")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add hotspot item")
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))
            ScrollableFilterTabs(tabs, tab) { tab = it }
            Spacer(Modifier.height(8.dp))

            when (tab) {
                0 -> {
                    SearchInputBar(search, { search = it }, tr(lang, "ابحث عن مستخدم أو ملف...", "Search user or profile..."))
                    Spacer(Modifier.height(8.dp))
                    val filtered = userList.filter { search.isBlank() || it.name.contains(search, true) || it.profileName.contains(search, true) }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                        if (filtered.isEmpty()) item { EmptyPlaceholder(Icons.Outlined.PeopleOutline, tr(lang, "لا يوجد مستخدمون", "No Hotspot users")) }
                        items(filtered, key = { it.id }) { u ->
                            val statusColor = when (u.status) {
                                "active" -> StatusRunning
                                "disabled" -> StatusError
                                "expired" -> StatusWarning
                                else -> StatusInfo
                            }
                            WinBoxPanel(
                                title = u.name,
                                icon = Icons.Outlined.PersonOutline,
                                trailing = {
                                    StatusFlagBadge(u.status.uppercase(), statusColor)
                                }
                            ) {
                                Text(
                                    "Profile: ${u.profileName}  •  Limit: ${u.limitUptime.ifBlank { "none" }}  •  Server: ${u.serverName}",
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (u.batchName.isNotBlank()) {
                                    Text("Batch: ${u.batchName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (!isReal) {
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        FilledTonalButton(
                                            onClick = { onSimLogin(u.name) },
                                            enabled = !u.disabled,
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Outlined.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(tr(lang, "محاكاة دخول", "Sim Login"))
                                        }
                                        Spacer(Modifier.weight(1f))
                                        IconButton(onClick = { onToggleUser(u.id) }) {
                                            Icon(if (u.disabled) Icons.Outlined.PlayArrow else Icons.Outlined.Block, contentDescription = "Toggle user")
                                        }
                                        IconButton(onClick = { onDeleteUser(u.id) }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete user", tint = StatusError)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                        if (activeList.isEmpty()) item { EmptyPlaceholder(Icons.Outlined.WifiTethering, tr(lang, "لا توجد جلسات نشطة", "No active sessions")) }
                        items(activeList, key = { it.id }) { s ->
                            WinBoxPanel(
                                title = "${s.user}  (${s.address})",
                                icon = Icons.Outlined.WifiTethering,
                                trailing = {
                                    StatusFlagBadge("ONLINE", StatusRunning)
                                    IconButton(onClick = { if (isReal) onDisconnectReal(s) else onDisconnectVirtual(s.id) }) {
                                        Icon(Icons.Outlined.Logout, contentDescription = "Disconnect user", tint = StatusError)
                                    }
                                }
                            ) {
                                Text("MAC: ${s.macAddress}  •  Uptime: ${ValidationUtils.formatUptime(s.uptimeSeconds)}", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    "Profile: ${s.profileName.ifBlank { "-" }}  •  ↓ ${ValidationUtils.formatBps(s.rxBps)}  ↑ ${ValidationUtils.formatBps(s.txBps)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusRunning
                                )
                                Text(
                                    "In: ${ValidationUtils.formatBytes(s.bytesIn)}  •  Out: ${ValidationUtils.formatBytes(s.bytesOut)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                2 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                        items(profileList, key = { it.id }) { p ->
                            WinBoxPanel(title = p.name, icon = Icons.Outlined.Badge, trailing = {
                                StatusFlagBadge(p.rateLimit, StatusInfo)
                            }) {
                                Text(
                                    "Shared: ${p.sharedUsers}  •  Session: ${p.sessionTimeout}  •  Validity: ${p.validity}  •  Data: ${if (p.dataLimitBytes > 0) ValidationUtils.formatBytes(p.dataLimitBytes) else "∞"}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (p.price.isNotBlank()) Text("Price: ${p.price}", style = MaterialTheme.typography.labelSmall, color = StatusRunning)
                            }
                        }
                    }
                }
                3 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                        items(virtualState.hotspotServers, key = { it.id }) { hs ->
                            WinBoxPanel(title = hs.name, icon = Icons.Outlined.Router, trailing = {
                                StatusFlagBadge(if (hs.disabled) "X" else "R", if (hs.disabled) StatusError else StatusRunning)
                            }) {
                                Text("Interface: ${hs.interfaceName} • Pool: ${hs.addressPool} • Profile: ${hs.profileName}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                4 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(virtualState.hotspotServerProfiles, key = { it.id }) { sp ->
                            WinBoxPanel(title = sp.name, icon = Icons.Outlined.Settings) {
                                Text("Address: ${sp.hotspotAddress} • DNS: ${sp.dnsName}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
                                Text("Login-by: ${sp.loginBy} • Cookie: ${sp.httpCookieLifetime}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                5 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(virtualState.hotspotHosts, key = { it.id }) { h ->
                            WinBoxPanel(title = h.macAddress, icon = Icons.Outlined.Devices) {
                                Text("IP: ${h.address} -> ${h.toAddress} • Auth: ${h.authorized}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                6 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(virtualState.hotspotCookies, key = { it.id }) { c ->
                            WinBoxPanel(title = c.user, icon = Icons.Outlined.Cookie) {
                                Text("MAC: ${c.macAddress} • Expires: ${c.expiresIn}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                7 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                        items(virtualState.ipBindings, key = { it.id }) { b ->
                            WinBoxPanel(title = b.macAddress, icon = Icons.Outlined.Link, trailing = {
                                StatusFlagBadge(b.type.uppercase(), if (b.type == "blocked") StatusError else StatusRunning)
                            }) {
                                Text("IP: ${b.address.ifBlank { "any" }} • ${b.comment}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                8 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                        items(virtualState.walledGarden, key = { it.id }) { wg ->
                            WinBoxPanel(title = wg.dstHost, icon = Icons.Outlined.Public, trailing = {
                                StatusFlagBadge(wg.action.uppercase(), StatusRunning)
                            }) {
                                Text("Port: ${wg.dstPort.ifBlank { "any" }} • ${wg.comment}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                9 -> {
                    val cur = virtualState.loginPageSettings
                    var title by remember(cur.networkTitle) { mutableStateOf(cur.networkTitle) }
                    var welcome by remember(cur.welcomeMessage) { mutableStateOf(cur.welcomeMessage) }
                    var phone by remember(cur.supportPhone) { mutableStateOf(cur.supportPhone) }
                    var trial by remember(cur.showTrialButton) { mutableStateOf(cur.showTrialButton) }
                    WinBoxPanel(title = tr(lang, "إعدادات صفحة تسجيل الدخول", "Captive Portal Login Settings"), icon = Icons.Outlined.Web) {
                        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Network Title") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(value = welcome, onValueChange = { welcome = it }, label = { Text("Welcome Message") }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Support Phone") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = trial, onCheckedChange = { trial = it })
                            Text(tr(lang, "عرض زر التجربة المجانية", "Show Free Trial Button"))
                        }
                        Button(
                            onClick = { onSaveLoginPage(cur.copy(networkTitle = title, welcomeMessage = welcome, supportPhone = phone, showTrialButton = trial)) },
                            enabled = !isReal,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) { Text(tr(lang, "حفظ إعدادات الصفحة", "Save Portal Settings")) }
                    }
                }
            }
        }
    }

    if (showAddProfile) {
        var name by remember { mutableStateOf("") }
        var rate by remember { mutableStateOf("2M/5M") }
        var shared by remember { mutableStateOf("1") }
        var session by remember { mutableStateOf("1h") }
        var validity by remember { mutableStateOf("1d") }
        var dataMb by remember { mutableStateOf("0") }
        var price by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddProfile = false },
            title = { Text(tr(lang, "إضافة ملف سرعة (User Profile)", "Add User Profile")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Profile Name") }, singleLine = true)
                    OutlinedTextField(value = rate, onValueChange = { rate = it }, label = { Text("Rate Limit (up/down)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = shared, onValueChange = { shared = it.filter(Char::isDigit) }, label = { Text("Shared") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = session, onValueChange = { session = it }, label = { Text("Session") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = validity, onValueChange = { validity = it }, label = { Text("Validity") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = dataMb, onValueChange = { dataMb = it.filter(Char::isDigit) }, label = { Text("Data MB") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text("Price (optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = { onAddProfile(name, rate, shared.toIntOrNull() ?: 1, session, validity, dataMb.toLongOrNull() ?: 0L, price); showAddProfile = false }) { Text(tr(lang, "حفظ", "Save")) }
            },
            dismissButton = { TextButton(onClick = { showAddProfile = false }) { Text(tr(lang, "إلغاء", "Cancel")) } }
        )
    }

    if (showAddUser) {
        var username by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var profile by remember { mutableStateOf(virtualState.hotspotUserProfiles.firstOrNull()?.name ?: "") }
        var uptime by remember { mutableStateOf("1h") }
        AlertDialog(
            onDismissRequest = { showAddUser = false },
            title = { Text(tr(lang, "إضافة مستخدم Hotspot", "Add Hotspot User")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, singleLine = true)
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, singleLine = true)
                    OutlinedTextField(value = profile, onValueChange = { profile = it }, label = { Text("User Profile") }, singleLine = true)
                    OutlinedTextField(value = uptime, onValueChange = { uptime = it }, label = { Text("Limit Uptime") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = { onAddUser(username, password, profile, uptime); showAddUser = false }) { Text(tr(lang, "إضافة", "Add")) }
            },
            dismissButton = { TextButton(onClick = { showAddUser = false }) { Text(tr(lang, "إلغاء", "Cancel")) } }
        )
    }

    if (showAddServer) {
        var name by remember { mutableStateOf("hotspot2") }
        var iface by remember { mutableStateOf(virtualState.interfaces.firstOrNull()?.name ?: "bridge-HS") }
        var pool by remember { mutableStateOf(virtualState.ipPools.firstOrNull()?.name ?: "hs-pool") }
        var sProf by remember { mutableStateOf(virtualState.hotspotServerProfiles.firstOrNull()?.name ?: "hsprof-default") }
        AlertDialog(
            onDismissRequest = { showAddServer = false },
            title = { Text(tr(lang, "إضافة خادم Hotspot", "Add Hotspot Server")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = iface, onValueChange = { iface = it }, label = { Text("Interface") }, singleLine = true)
                    OutlinedTextField(value = pool, onValueChange = { pool = it }, label = { Text("IP Pool") }, singleLine = true)
                    OutlinedTextField(value = sProf, onValueChange = { sProf = it }, label = { Text("Server Profile") }, singleLine = true)
                }
            },
            confirmButton = { Button(onClick = { onAddServer(name, iface, pool, sProf); showAddServer = false }) { Text(tr(lang, "إنشاء", "Create")) } },
            dismissButton = { TextButton(onClick = { showAddServer = false }) { Text(tr(lang, "إلغاء", "Cancel")) } }
        )
    }

    if (showAddBinding) {
        var mac by remember { mutableStateOf("") }
        var ip by remember { mutableStateOf("") }
        var type by remember { mutableStateOf("bypassed") }
        AlertDialog(
            onDismissRequest = { showAddBinding = false },
            title = { Text("Add IP Binding") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = mac, onValueChange = { mac = it }, label = { Text("MAC (AA:BB:CC:DD:EE:FF)") }, singleLine = true)
                    OutlinedTextField(value = ip, onValueChange = { ip = it }, label = { Text("Address (optional)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("bypassed", "blocked", "regular").forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t) })
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { onAddBinding(mac, ip, type, ""); showAddBinding = false }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { showAddBinding = false }) { Text("Cancel") } }
        )
    }

    if (showAddGarden) {
        var host by remember { mutableStateOf("") }
        var port by remember { mutableStateOf("443") }
        AlertDialog(
            onDismissRequest = { showAddGarden = false },
            title = { Text("Add Walled Garden") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Dst Host") }, singleLine = true)
                    OutlinedTextField(value = port, onValueChange = { port = it.filter(Char::isDigit) }, label = { Text("Dst Port") }, singleLine = true)
                }
            },
            confirmButton = { Button(onClick = { onAddWalledGarden(host, port, "allow"); showAddGarden = false }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { showAddGarden = false }) { Text("Cancel") } }
        )
    }
}
