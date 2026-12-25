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
import com.example.data.db.VoucherEntity
import com.example.domain.model.*
import com.example.domain.validation.ValidationUtils
import com.example.simulation.VirtualRouterState
import com.example.ui.RealRouterRuntimeState
import com.example.ui.components.*
import com.example.ui.i18n.NavSection
import com.example.ui.i18n.tr
import com.example.ui.theme.*

@Composable
fun DashboardScreen(
    lang: AppLanguage,
    mode: OperatingMode,
    virtualState: VirtualRouterState,
    realState: RealRouterRuntimeState,
    vouchers: List<VoucherEntity>,
    onSwitchMode: (OperatingMode) -> Unit,
    onRefreshReal: () -> Unit,
    onNavigate: (NavSection) -> Unit
) {
    val isReal = mode == OperatingMode.REAL
    val deviceInfo = if (isReal) realState.deviceInfo else virtualState.deviceInfo
    val interfaces = if (isReal) realState.interfaces else virtualState.interfaces
    val activeHotspotCount = if (isReal) realState.hotspotActive.size else virtualState.hotspotActive.size
    val totalVouchers = vouchers.size
    val usedVouchers = vouchers.count { it.status == "ACTIVE" || it.status == "EXPIRED" }
    val remainingVouchers = vouchers.count { it.status == "UNUSED" }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !isReal,
                    onClick = { onSwitchMode(OperatingMode.VIRTUAL) },
                    leadingIcon = { Icon(Icons.Outlined.Memory, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text(tr(lang, "الراوتر الافتراضي", "Virtual Router")) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("mode_virtual_chip")
                )
                FilterChip(
                    selected = isReal,
                    onClick = { onSwitchMode(OperatingMode.REAL) },
                    leadingIcon = { Icon(Icons.Outlined.Router, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text(tr(lang, "راوتر حقيقي", "Real Router")) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("mode_real_chip")
                )
            }
        }

        if (isReal && !realState.isConnected) {
            item {
                ModeNoticeBanner(
                    text = tr(
                        lang,
                        "أنت في الوضع الحقيقي لكن لا يوجد راوتر متصل حالياً. لن تُعرض بيانات وهمية في هذا الوضع.",
                        "Real mode is active with no connected router. No simulated data is shown in Real mode."
                    ),
                    color = StatusWarning,
                    icon = Icons.Outlined.LinkOff,
                    actionLabel = tr(lang, "إدارة الأجهزة", "Manage"),
                    onAction = { onNavigate(NavSection.ROUTERS) }
                )
            }
        }

        if (deviceInfo != null) {
            item {
                WinBoxPanel(
                    title = "${deviceInfo.identity}  •  ${deviceInfo.boardName}",
                    icon = if (isReal) Icons.Outlined.Verified else Icons.Outlined.DeveloperBoard,
                    trailing = {
                        if (isReal) {
                            IconButton(onClick = onRefreshReal) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh router")
                            }
                        } else {
                            StatusFlagBadge("SIM", StatusInfo)
                        }
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(tr(lang, "الإصدار", "RouterOS"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(deviceInfo.version, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.SemiBold)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(tr(lang, "مدة التشغيل", "Uptime"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(ValidationUtils.formatUptime(deviceInfo.uptimeSeconds), fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.SemiBold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(tr(lang, "الحالة", "Status"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            StatusFlagBadge(
                                if (isReal && !realState.isConnected) "OFF" else "ONLINE",
                                if (isReal && !realState.isConnected) StatusError else StatusRunning
                            )
                        }
                    }
                }
            }

            item {
                val memUsedPct = if (deviceInfo.totalMemoryBytes > 0) {
                    ((deviceInfo.totalMemoryBytes - deviceInfo.freeMemoryBytes) * 100 / deviceInfo.totalMemoryBytes).toInt()
                } else 0
                val hddFreeStr = ValidationUtils.formatBytes(deviceInfo.freeHddBytes)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        label = tr(lang, "المعالج CPU", "CPU Load"),
                        value = "${deviceInfo.cpuLoadPercent}%",
                        subtitle = "${deviceInfo.temperatureC}°C • ${deviceInfo.voltage}",
                        accent = if (deviceInfo.cpuLoadPercent > 80) StatusError else if (deviceInfo.cpuLoadPercent > 50) StatusWarning else StatusRunning,
                        icon = Icons.Outlined.Speed,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = tr(lang, "الذاكرة RAM", "Memory"),
                        value = "${ValidationUtils.formatBytes(deviceInfo.freeMemoryBytes)}",
                        subtitle = "$memUsedPct% ${tr(lang, "مستخدم", "used")}",
                        accent = StatusInfo,
                        icon = Icons.Outlined.Memory,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        label = tr(lang, "المستخدمون النشطون", "Active Users"),
                        value = activeHotspotCount.toString(),
                        subtitle = tr(lang, "هوت سبوت متصل", "Hotspot online"),
                        accent = StatusRunning,
                        icon = Icons.Outlined.WifiTethering,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = tr(lang, "التخزين المتاح", "Free Storage"),
                        value = ValidationUtils.formatBytes(deviceInfo.freeHddBytes),
                        subtitle = deviceInfo.licenseLevel,
                        accent = StatusPurple,
                        icon = Icons.Outlined.Storage,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile(
                    label = tr(lang, "إجمالي الكروت", "Vouchers"),
                    value = totalVouchers.toString(),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = tr(lang, "مستخدمة", "Used"),
                    value = usedVouchers.toString(),
                    accent = StatusWarning,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = tr(lang, "متبقية", "Remaining"),
                    value = remainingVouchers.toString(),
                    accent = StatusRunning,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (!isReal) {
            item {
                WinBoxPanel(
                    title = tr(lang, "حركة الشبكة المباشرة (Rx / Tx)", "Live Network Traffic (Rx / Tx)"),
                    icon = Icons.Outlined.ShowChart
                ) {
                    TrafficChart(samples = virtualState.trafficHistory, lang = lang)
                }
            }
        }

        item {
            WinBoxPanel(
                title = tr(lang, "حالة واجهات الشبكة", "Network Interfaces Status"),
                icon = Icons.Outlined.SettingsEthernet,
                countBadge = interfaces.size,
                trailing = {
                    TextButton(onClick = { onNavigate(NavSection.INTERFACES) }) {
                        Text(tr(lang, "الكل", "View All"))
                    }
                }
            ) {
                if (interfaces.isEmpty()) {
                    EmptyPlaceholder(Icons.Outlined.SettingsEthernet, tr(lang, "لا توجد واجهات محملة", "No interfaces loaded"))
                } else {
                    interfaces.take(6).forEachIndexed { idx, iface ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LiveDot(active = iface.running && !iface.disabled)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(iface.name, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.SemiBold)
                                Text(iface.macAddress, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (iface.disabled) {
                                StatusFlagBadge("X", StatusError)
                            } else if (iface.running) {
                                StatusFlagBadge("R", StatusRunning)
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text("↓ ${ValidationUtils.formatBps(iface.rxBps)}", style = MaterialTheme.typography.labelSmall, color = StatusRunning)
                                Text("↑ ${ValidationUtils.formatBps(iface.txBps)}", style = MaterialTheme.typography.labelSmall, color = DarkPrimary)
                            }
                        }
                    }
                }
            }
        }

        item {
            WinBoxPanel(
                title = tr(lang, "وصول سريع للأدوات", "Quick Actions"),
                icon = Icons.Outlined.Dashboard
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { onNavigate(NavSection.VOUCHERS) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("quick_vouchers")
                    ) {
                        Icon(Icons.Outlined.ConfirmationNumber, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr(lang, "توليد كروت", "Vouchers"), maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = { onNavigate(NavSection.HOTSPOT) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("quick_hotspot")
                    ) {
                        Icon(Icons.Outlined.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr(lang, "هوت سبوت", "Hotspot"), maxLines = 1)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onNavigate(NavSection.FIREWALL) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr(lang, "الجدار الناري", "Firewall"), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onNavigate(NavSection.TOOLS) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr(lang, "التشخيص", "Diagnostics"), maxLines = 1)
                    }
                }
            }
        }
    }
}
