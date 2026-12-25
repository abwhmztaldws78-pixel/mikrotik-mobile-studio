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
import com.example.data.db.VirtualRouterSnapshotEntity
import com.example.domain.model.*
import com.example.domain.validation.ValidationUtils
import com.example.simulation.VirtualRouterState
import com.example.ui.RealRouterRuntimeState
import com.example.ui.components.*
import com.example.ui.i18n.tr
import com.example.ui.theme.*
import java.net.InetAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SystemScreen(
    lang: AppLanguage,
    mode: OperatingMode,
    virtualState: VirtualRouterState,
    realState: RealRouterRuntimeState,
    snapshots: List<VirtualRouterSnapshotEntity>,
    rscExport: String,
    onSetIdentity: (String) -> Unit,
    onSaveSnapshot: (String) -> Unit,
    onRestoreSnapshot: (VirtualRouterSnapshotEntity) -> Unit,
    onRunScript: (String) -> Unit,
    onRebootVirtual: () -> Unit,
    onRebootReal: () -> Unit,
    onFactoryReset: () -> Unit
) {
    val isReal = mode == OperatingMode.REAL
    var tab by remember { mutableIntStateOf(0) }
    var confirmAction by remember { mutableStateOf<String?>(null) }

    val tabs = listOf("Overview", "Logs", "Backup", "Export", "Users", "Scripts", "Files", "Packages")
    val logs = if (isReal) realState.logs else virtualState.logs
    val info = if (isReal) realState.deviceInfo else virtualState.deviceInfo

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Spacer(Modifier.height(8.dp))
        ScrollableFilterTabs(tabs, tab) { tab = it }
        Spacer(Modifier.height(10.dp))

        when (tab) {
            0 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    var identity by remember(info?.identity) { mutableStateOf(info?.identity ?: "") }
                    WinBoxPanel(title = tr(lang, "هوية الجهاز والموارد", "Identity & Resources"), icon = Icons.Outlined.DeveloperBoard) {
                        if (info != null) {
                            OutlinedTextField(value = identity, onValueChange = { identity = it }, label = { Text("Identity") }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !isReal)
                            Spacer(Modifier.height(8.dp))
                            if (!isReal) {
                                Button(onClick = { onSetIdentity(identity) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                    Text(tr(lang, "حفظ الهوية", "Apply Identity"))
                                }
                                Spacer(Modifier.height(10.dp))
                            }
                            Text("Board: ${info.boardName} (${info.architecture})", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
                            Text("Version: ${info.version} • License: ${info.licenseLevel}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
                            Text("Clock: ${virtualState.clockDate} ${virtualState.clockTime} (${virtualState.clockTimezone})", style = MaterialTheme.typography.labelSmall)
                        } else {
                            EmptyPlaceholder(Icons.Outlined.LinkOff, tr(lang, "لا يوجد راوتر متصل", "No router connected"))
                        }
                    }
                }
                item {
                    WinBoxPanel(title = tr(lang, "عمليات حساسة", "Power & Maintenance"), icon = Icons.Outlined.PowerSettingsNew) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { confirmAction = "REBOOT" },
                                colors = ButtonDefaults.buttonColors(containerColor = StatusWarning),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text(tr(lang, "إعادة تشغيل", "Reboot")) }
                            if (!isReal) {
                                Button(
                                    onClick = { confirmAction = "RESET" },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) { Text(tr(lang, "ضبط مصنع", "Factory Reset")) }
                            }
                        }
                    }
                }
            }
            1 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (logs.isEmpty()) item { EmptyPlaceholder(Icons.Outlined.Article, tr(lang, "لا توجد سجلات", "No logs")) }
                items(logs, key = { it.id }) { l ->
                    val c = when (l.severity) { "error", "critical" -> StatusError; "warning" -> StatusWarning; else -> StatusInfo }
                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusFlagBadge(l.severity.uppercase(), c)
                                Text("${l.time}  ${l.topics}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(l.message, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            2 -> {
                var snapName by remember { mutableStateOf("backup-${virtualState.deviceInfo.identity}") }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    item {
                        WinBoxPanel(title = tr(lang, "حفظ واستعادة المحاكاة", "Virtual Snapshots"), icon = Icons.Outlined.Save) {
                            OutlinedTextField(value = snapName, onValueChange = { snapName = it }, label = { Text("Snapshot Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { onSaveSnapshot(snapName) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                Text(tr(lang, "حفظ نسخة احتياطية الآن", "Save Snapshot"))
                            }
                        }
                    }
                    items(snapshots, key = { it.id }) { s ->
                        WinBoxPanel(title = s.routerName, icon = Icons.Outlined.Restore, trailing = {
                            FilledTonalButton(onClick = { onRestoreSnapshot(s) }) { Text(tr(lang, "استعادة", "Restore")) }
                        }) {
                            Text("ID: ${s.id} • ${s.jsonPayload.length} bytes", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            3 -> WinBoxPanel(title = "RouterOS Export (.rsc)", icon = Icons.Outlined.Code) {
                Text(rscExport, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
            }
            4 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(virtualState.routerUsers, key = { it.id }) { u ->
                    WinBoxPanel(title = u.name, icon = Icons.Outlined.AdminPanelSettings, trailing = {
                        StatusFlagBadge(u.group.uppercase(), if (u.group == "full") StatusWarning else StatusInfo)
                    }) {
                        Text("Allowed: ${u.allowedAddress.ifBlank { "any" }}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                items(virtualState.certificates, key = { it.id }) { cert ->
                    WinBoxPanel(title = "Cert: ${cert.name}", icon = Icons.Outlined.VerifiedUser) {
                        Text("CN=${cert.commonName} • RSA-${cert.keySize} • Exp: ${cert.expiresAt}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            5 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(virtualState.scripts, key = { it.id }) { sc ->
                    WinBoxPanel(title = sc.name, icon = Icons.Outlined.Terminal, trailing = {
                        FilledTonalButton(onClick = { onRunScript(sc.id) }) { Text(tr(lang, "تشغيل", "Run")) }
                    }) {
                        Text(sc.source, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
                        Text("Runs: ${sc.runCount} • Last: ${sc.lastStarted}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(virtualState.schedulers, key = { it.id }) { sd ->
                    WinBoxPanel(title = "Schedule: ${sd.name}", icon = Icons.Outlined.Schedule) {
                        Text("Every ${sd.interval} • Next ${sd.nextRun} • Runs ${sd.runCount}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            6 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(virtualState.files, key = { it.id }) { f ->
                    WinBoxPanel(title = f.name, icon = Icons.Outlined.InsertDriveFile) {
                        Text("${f.type} • ${ValidationUtils.formatBytes(f.sizeBytes)} • ${f.createdAt}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            7 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(virtualState.packages, key = { it.name }) { p ->
                    WinBoxPanel(title = p.name, icon = Icons.Outlined.Extension, trailing = {
                        StatusFlagBadge(p.version, StatusRunning)
                    }) {
                        Text("Built: ${p.buildTime}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }

    if (confirmAction == "REBOOT") {
        ConfirmActionDialog(
            title = tr(lang, "تأكيد إعادة التشغيل", "Confirm Reboot"),
            message = tr(lang, "سيؤدي إعادة التشغيل إلى فصل جميع الجلسات النشطة مؤقتاً.", "Rebooting will drop all active sessions temporarily."),
            confirmText = tr(lang, "إعادة تشغيل", "Reboot"),
            cancelText = tr(lang, "إلغاء", "Cancel"),
            onConfirm = { if (isReal) onRebootReal() else onRebootVirtual(); confirmAction = null },
            onDismiss = { confirmAction = null }
        )
    } else if (confirmAction == "RESET") {
        ConfirmActionDialog(
            title = tr(lang, "تأكيد ضبط المصنع", "Confirm Factory Reset"),
            message = tr(lang, "سيتم مسح تعديلات المحاكاة الافتراضية والعودة للإعدادات الأصلية.", "This resets the Virtual Router back to factory defaults."),
            confirmText = tr(lang, "إعادة الضبط", "Reset"),
            cancelText = tr(lang, "إلغاء", "Cancel"),
            onConfirm = { onFactoryReset(); confirmAction = null },
            onDismiss = { confirmAction = null }
        )
    }
}

@Composable
fun ToolsScreen(
    lang: AppLanguage,
    mode: OperatingMode,
    virtualState: VirtualRouterState,
    pingResults: List<DiagnosticPingResult>,
    tracerouteHops: List<TracerouteHop>,
    scanResults: List<ScanEntry>,
    torchEntries: List<TorchEntry>,
    isRunning: Boolean,
    onRunPing: (String) -> Unit,
    onRunTraceroute: (String) -> Unit,
    onRunScan: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var targetHost by remember { mutableStateOf("1.1.1.1") }
    var dnsOut by remember { mutableStateOf("") }
    var wolMac by remember { mutableStateOf("A4:5E:60:11:22:33") }
    var wolStatus by remember { mutableStateOf("") }

    val tabs = listOf("Ping", "Traceroute", "Torch", "IP Scan", "Netwatch", "DNS Lookup", "Traffic Mon", "WoL")

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Spacer(Modifier.height(8.dp))
        ScrollableFilterTabs(tabs, tab) { tab = it }
        Spacer(Modifier.height(10.dp))

        if (mode == OperatingMode.VIRTUAL && tab in listOf(0, 1, 2, 3, 4)) {
            ModeNoticeBanner(
                text = tr(lang, "نتائج التشخيص في الوضع الافتراضي محاكاة تفاعلية مرتبطة بحالة واجهة WAN.", "Diagnostics in Virtual Mode are interactive simulations tied to WAN interface state."),
                color = StatusInfo
            )
            Spacer(Modifier.height(8.dp))
        }

        when (tab) {
            0 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    WinBoxPanel(title = "Ping Tool", icon = Icons.Outlined.NetworkPing) {
                        OutlinedTextField(value = targetHost, onValueChange = { targetHost = it }, label = { Text("Host / IP") }, modifier = Modifier.fillMaxWidth().testTag("ping_host_input"), singleLine = true)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { onRunPing(targetHost) }, enabled = !isRunning, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("run_ping_button")) {
                            Text(if (isRunning) tr(lang, "جارٍ الفحص...", "Pinging...") else tr(lang, "ابدأ Ping", "Start Ping"))
                        }
                    }
                }
                items(pingResults) { r ->
                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("seq=${r.seq}  ${r.host}  size=${r.size}  ttl=${r.ttl}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
                            Text(
                                if (r.timeMs > 0) "${r.timeMs} ms" else r.status,
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (r.timeMs > 0) StatusRunning else StatusError
                            )
                        }
                    }
                }
            }
            1 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    WinBoxPanel(title = "Traceroute", icon = Icons.Outlined.AltRoute) {
                        OutlinedTextField(value = targetHost, onValueChange = { targetHost = it }, label = { Text("Destination") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { onRunTraceroute(targetHost) }, enabled = !isRunning, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Trace") }
                    }
                }
                items(tracerouteHops) { h ->
                    WinBoxPanel(title = "Hop ${h.hop}: ${h.address}", icon = Icons.Outlined.Place) {
                        Text("${h.label} • avg ${h.avgMs} ms • loss ${h.lossPercent}%", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            2 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(torchEntries) { t ->
                    WinBoxPanel(title = "${t.srcAddress} → ${t.dstAddress}", icon = Icons.Outlined.Whatshot, trailing = { StatusFlagBadge(t.protocol.uppercase(), StatusInfo) }) {
                        Text("↓ ${ValidationUtils.formatBps(t.rxBps)}  ↑ ${ValidationUtils.formatBps(t.txBps)}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = StatusRunning)
                    }
                }
            }
            3 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Button(onClick = onRunScan, enabled = !isRunning, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(tr(lang, "مسح الشبكة (IP / MAC Scan)", "Run IP / MAC Scan"))
                    }
                }
                items(scanResults) { s ->
                    WinBoxPanel(title = "${s.address}  (${s.identity})", icon = Icons.Outlined.Radar) {
                        Text("MAC: ${s.macAddress} • ${s.responseMs} ms", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            4 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(virtualState.netwatchEntries, key = { it.id }) { nw ->
                    WinBoxPanel(title = nw.host, icon = Icons.Outlined.MonitorHeart, trailing = {
                        StatusFlagBadge(nw.status.uppercase(), if (nw.status == "up") StatusRunning else StatusError)
                    }) {
                        Text("Interval: ${nw.interval} • RTT: ${nw.lastRttMs} ms", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            5 -> WinBoxPanel(title = "DNS Lookup (Real Resolver)", icon = Icons.Outlined.TravelExplore) {
                OutlinedTextField(value = targetHost, onValueChange = { targetHost = it }, label = { Text("Domain / Host") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    scope.launch {
                        dnsOut = withContext(Dispatchers.IO) {
                            runCatching {
                                InetAddress.getAllByName(targetHost.trim()).joinToString("\n") { it.hostAddress ?: "" }
                            }.getOrElse { "Lookup failed: ${it.message}" }
                        }
                    }
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Resolve") }
                if (dnsOut.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(dnsOut, fontFamily = JetBrainsMonoFamily, color = StatusRunning)
                }
            }
            6 -> WinBoxPanel(title = "Monitor Traffic", icon = Icons.Outlined.ShowChart) {
                TrafficChart(virtualState.trafficHistory, lang)
            }
            7 -> WinBoxPanel(title = "Wake on LAN", icon = Icons.Outlined.PowerSettingsNew) {
                OutlinedTextField(value = wolMac, onValueChange = { wolMac = it }, label = { Text("Target MAC") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    wolStatus = if (ValidationUtils.isValidMac(wolMac)) "Magic packet queued for ${wolMac.uppercase()} (Virtual LAN)" else "Invalid MAC address format"
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Send Magic Packet") }
                if (wolStatus.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(wolStatus, style = MaterialTheme.typography.bodySmall, color = StatusInfo)
                }
            }
        }
    }
}
