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
import com.example.domain.model.*
import com.example.domain.validation.ValidationUtils
import com.example.simulation.VirtualRouterState
import com.example.ui.RealRouterRuntimeState
import com.example.ui.components.*
import com.example.ui.i18n.tr
import com.example.ui.theme.*

@Composable
fun FirewallScreen(
    lang: AppLanguage,
    mode: OperatingMode,
    virtualState: VirtualRouterState,
    realState: RealRouterRuntimeState,
    onAddRule: (FirewallTable, String, String, String, String, String, String, String, String) -> Unit,
    onToggleRule: (String) -> Unit,
    onMoveRule: (String, Boolean) -> Unit,
    onDeleteRule: (String) -> Unit,
    onAddAddressList: (String, String, String) -> Unit
) {
    val isReal = mode == OperatingMode.REAL
    var tab by remember { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }

    val tabs = listOf("Filter", "NAT", "Mangle", "Raw", "Addr Lists", "Connections")
    val currentTable = when (tab) {
        0 -> FirewallTable.FILTER
        1 -> FirewallTable.NAT
        2 -> FirewallTable.MANGLE
        else -> FirewallTable.RAW
    }

    val rules = when {
        isReal && tab == 0 -> realState.firewallFilter
        isReal && tab == 1 -> realState.firewallNat
        isReal -> emptyList()
        else -> virtualState.firewallRules.filter { it.table == currentTable }.sortedBy { it.order }
    }

    Scaffold(
        floatingActionButton = {
            if (!isReal && tab in 0..4) {
                FloatingActionButton(onClick = { showAdd = true }) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add firewall rule")
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))
            ScrollableFilterTabs(tabs, tab) { tab = it }
            Spacer(Modifier.height(10.dp))

            when (tab) {
                4 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                        items(virtualState.addressLists, key = { it.id }) { entry ->
                            WinBoxPanel(title = "${entry.listName}: ${entry.address}", icon = Icons.Outlined.ListAlt) {
                                Text(entry.comment.ifBlank { tr(lang, "إدخال دائم", "Static entry") }, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                5 -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                        items(virtualState.connections, key = { it.id }) { c ->
                            WinBoxPanel(title = "${c.protocol.uppercase()} • ${c.state}", icon = Icons.Outlined.CompareArrows) {
                                Text("${c.srcAddress} → ${c.dstAddress}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
                                Text("Orig: ${ValidationUtils.formatBytes(c.origBytes)} | Reply: ${ValidationUtils.formatBytes(c.replBytes)} | TTL: ${c.timeout}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                        if (rules.isEmpty()) item { EmptyPlaceholder(Icons.Outlined.Security, tr(lang, "لا توجد قواعد في هذا الجدول", "No rules in this table")) }
                        items(rules, key = { it.id }) { r ->
                            val actionColor = when (r.action) {
                                "drop", "reject" -> StatusError
                                "masquerade", "dst-nat" -> StatusInfo
                                else -> StatusRunning
                            }
                            WinBoxPanel(
                                title = "#${r.order}  ${r.chain.uppercase()}  →  ${r.action}",
                                icon = Icons.Outlined.Security,
                                trailing = {
                                    StatusFlagBadge(if (r.disabled) "X" else "ACT", if (r.disabled) StatusDisabled else actionColor)
                                }
                            ) {
                                val conds = listOfNotNull(
                                    r.protocol.takeIf { it.isNotBlank() }?.let { "proto=$it" },
                                    r.srcAddress.takeIf { it.isNotBlank() }?.let { "src=$it" },
                                    r.dstAddress.takeIf { it.isNotBlank() }?.let { "dst=$it" },
                                    r.dstPort.takeIf { it.isNotBlank() }?.let { "dport=$it" },
                                    r.inInterface.takeIf { it.isNotBlank() }?.let { "in=$it" },
                                    r.outInterface.takeIf { it.isNotBlank() }?.let { "out=$it" }
                                ).joinToString(" ")
                                if (conds.isNotBlank()) Text(conds, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
                                if (r.comment.isNotBlank()) Text(r.comment, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(6.dp))
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("pkts: ${r.packets}  •  ${ValidationUtils.formatBytes(r.bytes)}", style = MaterialTheme.typography.labelSmall, color = StatusInfo)
                                    if (!isReal) {
                                        Row {
                                            IconButton(onClick = { onMoveRule(r.id, true) }) { Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up") }
                                            IconButton(onClick = { onMoveRule(r.id, false) }) { Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down") }
                                            IconButton(onClick = { onToggleRule(r.id) }) { Icon(if (r.disabled) Icons.Outlined.PlayArrow else Icons.Outlined.Pause, contentDescription = "Toggle rule") }
                                            IconButton(onClick = { onDeleteRule(r.id) }) { Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete rule", tint = StatusError) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        if (tab == 4) {
            var listName by remember { mutableStateOf("blacklist") }
            var addr by remember { mutableStateOf("") }
            var comment by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showAdd = false },
                title = { Text(tr(lang, "إضافة إلى Address List", "Add Address List Entry")) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = listName, onValueChange = { listName = it }, label = { Text("List Name") }, singleLine = true)
                        OutlinedTextField(value = addr, onValueChange = { addr = it }, label = { Text("IP / CIDR") }, singleLine = true)
                        OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text("Comment") }, singleLine = true)
                    }
                },
                confirmButton = { Button(onClick = { onAddAddressList(listName, addr, comment); showAdd = false }) { Text(tr(lang, "إضافة", "Add")) } },
                dismissButton = { TextButton(onClick = { showAdd = false }) { Text(tr(lang, "إلغاء", "Cancel")) } }
            )
        } else {
            var chain by remember { mutableStateOf(if (currentTable == FirewallTable.NAT) "srcnat" else "input") }
            var action by remember { mutableStateOf(if (currentTable == FirewallTable.NAT) "masquerade" else "drop") }
            var proto by remember { mutableStateOf("tcp") }
            var src by remember { mutableStateOf("") }
            var dst by remember { mutableStateOf("") }
            var dport by remember { mutableStateOf("") }
            var outIf by remember { mutableStateOf("") }
            var comment by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showAdd = false },
                title = { Text("${tr(lang, "إضافة قاعدة", "Add Rule")} (${currentTable.label})") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = chain, onValueChange = { chain = it }, label = { Text("Chain") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = action, onValueChange = { action = it }, label = { Text("Action") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = proto, onValueChange = { proto = it }, label = { Text("Protocol") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = dport, onValueChange = { dport = it }, label = { Text("Dst Port") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                        OutlinedTextField(value = src, onValueChange = { src = it }, label = { Text("Src Address (optional)") }, singleLine = true)
                        OutlinedTextField(value = dst, onValueChange = { dst = it }, label = { Text("Dst Address (optional)") }, singleLine = true)
                        OutlinedTextField(value = outIf, onValueChange = { outIf = it }, label = { Text("Out Interface") }, singleLine = true)
                        OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text("Comment") }, singleLine = true)
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onAddRule(currentTable, chain, action, proto, src, dst, dport, outIf, comment)
                        showAdd = false
                    }) { Text(tr(lang, "حفظ", "Save")) }
                },
                dismissButton = { TextButton(onClick = { showAdd = false }) { Text(tr(lang, "إلغاء", "Cancel")) } }
            )
        }
    }
}

@Composable
fun QueuesScreen(
    lang: AppLanguage,
    mode: OperatingMode,
    virtualState: VirtualRouterState,
    realState: RealRouterRuntimeState,
    onAddSimpleQueue: (String, String, String, String, String, String, String) -> Unit,
    onToggleQueue: (String) -> Unit,
    onDeleteQueue: (String) -> Unit
) {
    val isReal = mode == OperatingMode.REAL
    var tab by remember { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    val simpleQueues = if (isReal) realState.queues else virtualState.simpleQueues

    Scaffold(
        floatingActionButton = {
            if (!isReal && tab == 0) {
                FloatingActionButton(onClick = { showAdd = true }) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add queue")
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))
            ScrollableFilterTabs(listOf("Simple Queues", "Queue Types / PCQ", "Queue Tree"), tab) { tab = it }
            Spacer(Modifier.height(10.dp))

            when (tab) {
                0 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                    if (simpleQueues.isEmpty()) item { EmptyPlaceholder(Icons.Outlined.Speed, tr(lang, "لا توجد قيود سرعة", "No queues configured")) }
                    items(simpleQueues, key = { it.id }) { q ->
                        WinBoxPanel(
                            title = q.name,
                            icon = Icons.Outlined.Speed,
                            trailing = {
                                if (q.dynamic) StatusFlagBadge("D", StatusInfo)
                                if (q.disabled) { Spacer(Modifier.width(4.dp)); StatusFlagBadge("X", StatusError) }
                                if (!isReal && !q.dynamic) {
                                    IconButton(onClick = { onToggleQueue(q.id) }) { Icon(if (q.disabled) Icons.Outlined.PlayArrow else Icons.Outlined.Pause, contentDescription = "Toggle") }
                                    IconButton(onClick = { onDeleteQueue(q.id) }) { Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = StatusError) }
                                }
                            }
                        ) {
                            Text("Target: ${q.target}  •  Max: ${q.maxLimitUpload}/${q.maxLimitDownload}  •  Prio: ${q.priority}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
                            if (q.burstLimitDownload.isNotBlank()) {
                                Text("Burst: ${q.burstLimitUpload}/${q.burstLimitDownload}", style = MaterialTheme.typography.labelSmall, color = StatusInfo)
                            }
                            Text(
                                "Live ↑ ${ValidationUtils.formatBps(q.currentUploadBps)}  ↓ ${ValidationUtils.formatBps(q.currentDownloadBps)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusRunning
                            )
                        }
                    }
                }
                1 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(virtualState.queueTypes, key = { it.id }) { qt ->
                        WinBoxPanel(title = qt.name, icon = Icons.Outlined.Tune) {
                            Text("Kind: ${qt.kind.uppercase()}  •  Classifier: ${qt.classifier.ifBlank { "default" }}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                2 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(virtualState.queueTrees, key = { it.id }) { t ->
                        WinBoxPanel(title = t.name, icon = Icons.Outlined.AccountTree) {
                            Text("Parent: ${t.parent} • Mark: ${t.packetMark} • Type: ${t.queueType} • Max: ${t.maxLimit}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var target by remember { mutableStateOf("192.168.88.100/32") }
        var up by remember { mutableStateOf("2M") }
        var down by remember { mutableStateOf("5M") }
        var burstUp by remember { mutableStateOf("") }
        var burstDown by remember { mutableStateOf("") }
        var prio by remember { mutableStateOf("8/8") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(tr(lang, "إضافة Simple Queue", "Add Simple Queue")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text("Target IP/CIDR") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = up, onValueChange = { up = it }, label = { Text("Max Up") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = down, onValueChange = { down = it }, label = { Text("Max Down") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = burstUp, onValueChange = { burstUp = it }, label = { Text("Burst Up") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = burstDown, onValueChange = { burstDown = it }, label = { Text("Burst Down") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(value = prio, onValueChange = { prio = it }, label = { Text("Priority (1-8)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = { onAddSimpleQueue(name, target, up, down, burstUp, burstDown, prio); showAdd = false }) { Text(tr(lang, "إضافة", "Add")) }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text(tr(lang, "إلغاء", "Cancel")) } }
        )
    }
}
