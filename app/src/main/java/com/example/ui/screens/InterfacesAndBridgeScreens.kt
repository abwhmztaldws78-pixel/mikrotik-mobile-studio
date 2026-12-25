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
fun InterfacesScreen(
    lang: AppLanguage,
    mode: OperatingMode,
    virtualState: VirtualRouterState,
    realState: RealRouterRuntimeState,
    onToggleVirtual: (String) -> Unit,
    onToggleReal: (NetworkInterface) -> Unit,
    onAddVirtual: (String, InterfaceType, Int, String, Int?, String?, String) -> Unit
) {
    val isReal = mode == OperatingMode.REAL
    val allInterfaces = if (isReal) realState.interfaces else virtualState.interfaces
    var selectedTab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }

    val tabs = listOf(
        tr(lang, "الكل", "All"),
        "Ethernet",
        "Wi-Fi",
        "VLAN",
        "Bridge",
        "Tunnel/VPN",
        tr(lang, "القوائم", "Lists")
    )

    val filtered = remember(allInterfaces, selectedTab, search) {
        allInterfaces.filter { iface ->
            val tabOk = when (selectedTab) {
                1 -> iface.type == InterfaceType.ETHERNET
                2 -> iface.type == InterfaceType.WIRELESS
                3 -> iface.type == InterfaceType.VLAN
                4 -> iface.type == InterfaceType.BRIDGE
                5 -> iface.type == InterfaceType.GRE || iface.type == InterfaceType.WIREGUARD || iface.type == InterfaceType.BONDING || iface.type == InterfaceType.PPPOE
                else -> true
            }
            val qOk = search.isBlank() || iface.name.contains(search, true) || iface.macAddress.contains(search, true) || iface.comment.contains(search, true)
            tabOk && qOk
        }
    }

    Scaffold(
        floatingActionButton = {
            if (!isReal) {
                FloatingActionButton(onClick = { showAdd = true }, modifier = Modifier.testTag("add_interface_fab")) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add interface")
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))
            ScrollableFilterTabs(tabs, selectedTab, onSelect = { selectedTab = it })
            Spacer(Modifier.height(8.dp))
            SearchInputBar(search, { search = it }, tr(lang, "ابحث باسم الواجهة أو MAC...", "Search interface or MAC..."))
            Spacer(Modifier.height(8.dp))

            if (isReal && !realState.isConnected) {
                ModeNoticeBanner(tr(lang, "اتصل براوتر حقيقي لعرض الواجهات الحقيقية.", "Connect a real router to view live interfaces."))
            } else if (selectedTab == 6) {
                val grouped = allInterfaces.groupBy { it.interfaceList.ifBlank { "LAN" } }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
                    grouped.forEach { (listName, itemsList) ->
                        item {
                            WinBoxPanel(title = "List: $listName", icon = Icons.Outlined.List, countBadge = itemsList.size) {
                                Text(itemsList.joinToString(", ") { it.name }, fontFamily = JetBrainsMonoFamily)
                            }
                        }
                    }
                }
            } else if (filtered.isEmpty()) {
                EmptyPlaceholder(Icons.Outlined.SettingsEthernet, tr(lang, "لا توجد واجهات مطابقة", "No matching interfaces"))
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(filtered, key = { it.id }) { iface ->
                        WinBoxPanel(
                            title = iface.name,
                            icon = Icons.Outlined.SettingsEthernet,
                            trailing = {
                                if (iface.disabled) StatusFlagBadge("X", StatusError)
                                else if (iface.running) StatusFlagBadge("R", StatusRunning)
                                else StatusFlagBadge("I", StatusWarning)
                                Switch(
                                    checked = !iface.disabled,
                                    onCheckedChange = {
                                        if (isReal) onToggleReal(iface) else onToggleVirtual(iface.id)
                                    },
                                    modifier = Modifier.padding(start = 6.dp)
                                )
                            }
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text("${iface.type.label}  •  MTU ${iface.mtu}  •  List: ${iface.interfaceList}", style = MaterialTheme.typography.bodySmall)
                                    Text("MAC: ${iface.macAddress}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (iface.vlanId != null) {
                                        Text("VLAN ID ${iface.vlanId} -> ${iface.parentInterface}", style = MaterialTheme.typography.labelSmall, color = StatusInfo)
                                    }
                                    if (iface.comment.isNotBlank()) {
                                        Text(iface.comment, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("↓ ${ValidationUtils.formatBps(iface.rxBps)}", style = MaterialTheme.typography.labelSmall, color = StatusRunning)
                                    Text("↑ ${ValidationUtils.formatBps(iface.txBps)}", style = MaterialTheme.typography.labelSmall, color = DarkPrimary)
                                    Text("Rx ${ValidationUtils.formatBytes(iface.rxBytes)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        AddInterfaceDialog(
            lang = lang,
            existingNames = allInterfaces.map { it.name },
            onDismiss = { showAdd = false },
            onAdd = { name, type, mtu, listName, vlanId, parent, comment ->
                onAddVirtual(name, type, mtu, listName, vlanId, parent, comment)
                showAdd = false
            }
        )
    }
}

@Composable
private fun AddInterfaceDialog(
    lang: AppLanguage,
    existingNames: List<String>,
    onDismiss: () -> Unit,
    onAdd: (String, InterfaceType, Int, String, Int?, String?, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(InterfaceType.VLAN) }
    var mtu by remember { mutableStateOf("1500") }
    var listName by remember { mutableStateOf("LAN") }
    var vlanId by remember { mutableStateOf("200") }
    var parent by remember { mutableStateOf(existingNames.firstOrNull() ?: "ether2-LAN") }
    var comment by remember { mutableStateOf("") }

    val types = listOf(InterfaceType.VLAN, InterfaceType.BONDING, InterfaceType.GRE, InterfaceType.ETHERNET, InterfaceType.WIREGUARD)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(lang, "إضافة واجهة افتراضية", "Add Virtual Interface")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ScrollableFilterTabs(types.map { it.label }, types.indexOf(type).coerceAtLeast(0)) { type = types[it] }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(tr(lang, "اسم الواجهة", "Interface Name")) }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = mtu, onValueChange = { mtu = it.filter(Char::isDigit) }, label = { Text("MTU") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = listName, onValueChange = { listName = it }, label = { Text("List") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                if (type == InterfaceType.VLAN) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = vlanId, onValueChange = { vlanId = it.filter(Char::isDigit) }, label = { Text("VLAN ID") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = parent, onValueChange = { parent = it }, label = { Text("Parent") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                }
                OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text(tr(lang, "ملاحظة", "Comment")) }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = {
                onAdd(name, type, mtu.toIntOrNull() ?: 1500, listName, if (type == InterfaceType.VLAN) vlanId.toIntOrNull() else null, if (type == InterfaceType.VLAN) parent else null, comment)
            }) { Text(tr(lang, "إضافة", "Add")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(lang, "إلغاء", "Cancel")) } }
    )
}

@Composable
fun BridgeScreen(
    lang: AppLanguage,
    virtualState: VirtualRouterState,
    isReal: Boolean,
    onAddBridge: (String, String, Boolean) -> Unit,
    onAddPort: (String, String, Int) -> Unit,
    onRemovePort: (String) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var showAddBridge by remember { mutableStateOf(false) }
    var showAddPort by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            if (!isReal) {
                FloatingActionButton(onClick = { if (tab == 0) showAddBridge = true else showAddPort = true }) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add bridge item")
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))
            ScrollableFilterTabs(listOf(tr(lang, "الجسور", "Bridges"), tr(lang, "المنافذ", "Ports")), tab) { tab = it }
            Spacer(Modifier.height(10.dp))
            if (isReal) {
                ModeNoticeBanner(tr(lang, "تتوفر إدارة Bridge الكاملة حالياً في الوضع الافتراضي. في الوضع الحقيقي استخدم الواجهات لمراقبة الجسر.", "Full Bridge editor runs in Virtual Mode. In Real Mode, monitor bridge interfaces under Interfaces."))
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                    if (tab == 0) {
                        items(virtualState.bridges, key = { it.id }) { b ->
                            WinBoxPanel(
                                title = b.name,
                                icon = Icons.Outlined.Hub,
                                trailing = {
                                    StatusFlagBadge(b.stpMode.uppercase(), StatusInfo)
                                    if (b.vlanFiltering) {
                                        Spacer(Modifier.width(4.dp))
                                        StatusFlagBadge("VLAN-F", StatusRunning)
                                    }
                                }
                            ) {
                                Text("MAC: ${b.macAddress}  •  MTU: ${b.mtu}", style = MaterialTheme.typography.labelSmall)
                                Text("${tr(lang, "عدد المنافذ المرتبطة", "Bound ports")}: ${virtualState.bridgePorts.count { it.bridgeName == b.name }}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    } else {
                        items(virtualState.bridgePorts, key = { it.id }) { p ->
                            WinBoxPanel(
                                title = "${p.interfaceName}  →  ${p.bridgeName}",
                                icon = Icons.Outlined.Cable,
                                trailing = {
                                    StatusFlagBadge(if (p.forwarding && !p.disabled) "FWD" else "BLK", if (p.forwarding && !p.disabled) StatusRunning else StatusError)
                                    IconButton(onClick = { onRemovePort(p.id) }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove port", tint = StatusError)
                                    }
                                }
                            ) {
                                Text("PVID: ${p.pvid}  •  Cost: ${p.pathCost}  •  Role: ${p.role}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddBridge) {
        var name by remember { mutableStateOf("") }
        var stp by remember { mutableStateOf("rstp") }
        var vlanFilter by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showAddBridge = false },
            title = { Text(tr(lang, "إنشاء جسر (Bridge)", "Create Bridge")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Bridge Name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("none", "stp", "rstp").forEach { mode ->
                            FilterChip(selected = stp == mode, onClick = { stp = mode }, label = { Text(mode.uppercase()) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = vlanFilter, onCheckedChange = { vlanFilter = it })
                        Text(tr(lang, "تفعيل VLAN Filtering", "Enable VLAN Filtering"))
                    }
                }
            },
            confirmButton = { Button(onClick = { onAddBridge(name, stp, vlanFilter); showAddBridge = false }) { Text(tr(lang, "إنشاء", "Create")) } },
            dismissButton = { TextButton(onClick = { showAddBridge = false }) { Text(tr(lang, "إلغاء", "Cancel")) } }
        )
    }

    if (showAddPort) {
        var bridge by remember { mutableStateOf(virtualState.bridges.firstOrNull()?.name ?: "") }
        var iface by remember { mutableStateOf(virtualState.interfaces.firstOrNull()?.name ?: "") }
        var pvid by remember { mutableStateOf("1") }
        AlertDialog(
            onDismissRequest = { showAddPort = false },
            title = { Text(tr(lang, "إضافة منفذ إلى جسر", "Add Port to Bridge")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = bridge, onValueChange = { bridge = it }, label = { Text("Bridge") }, singleLine = true)
                    OutlinedTextField(value = iface, onValueChange = { iface = it }, label = { Text("Interface") }, singleLine = true)
                    OutlinedTextField(value = pvid, onValueChange = { pvid = it.filter(Char::isDigit) }, label = { Text("PVID") }, singleLine = true)
                }
            },
            confirmButton = { Button(onClick = { onAddPort(bridge, iface, pvid.toIntOrNull() ?: 1); showAddPort = false }) { Text(tr(lang, "إضافة", "Add")) } },
            dismissButton = { TextButton(onClick = { showAddPort = false }) { Text(tr(lang, "إلغاء", "Cancel")) } }
        )
    }
}
