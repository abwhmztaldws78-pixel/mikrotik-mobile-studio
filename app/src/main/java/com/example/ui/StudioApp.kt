package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppThemeMode
import com.example.domain.model.OperatingMode
import com.example.domain.validation.ValidationUtils
import com.example.ui.components.LiveDot
import com.example.ui.components.StatusFlagBadge
import com.example.ui.i18n.NavSection
import com.example.ui.i18n.tr
import com.example.ui.screens.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioApp(viewModel: StudioViewModel) {
    val lang by viewModel.language.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val mode by viewModel.operatingMode.collectAsStateWithLifecycle()
    val virtualState by viewModel.virtualState.collectAsStateWithLifecycle()
    val realState by viewModel.realState.collectAsStateWithLifecycle()
    val savedRouters by viewModel.savedRouters.collectAsStateWithLifecycle()
    val snapshots by viewModel.snapshots.collectAsStateWithLifecycle()
    val batches by viewModel.voucherBatches.collectAsStateWithLifecycle()
    val vouchers by viewModel.vouchers.collectAsStateWithLifecycle()
    val templates by viewModel.voucherTemplates.collectAsStateWithLifecycle()
    val printDesign by viewModel.printDesign.collectAsStateWithLifecycle()
    val operationLogs by viewModel.operationLogs.collectAsStateWithLifecycle()
    val pingResults by viewModel.pingResults.collectAsStateWithLifecycle()
    val tracerouteHops by viewModel.tracerouteHops.collectAsStateWithLifecycle()
    val scanResults by viewModel.scanResults.collectAsStateWithLifecycle()
    val isToolRunning by viewModel.isToolRunning.collectAsStateWithLifecycle()
    val banner by viewModel.banner.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var currentSection by remember { mutableStateOf(NavSection.DASHBOARD) }

    LaunchedEffect(banner?.id) {
        banner?.let { b ->
            snackbarHostState.showSnackbar(b.message, duration = SnackbarDuration.Short)
            viewModel.clearBanner()
        }
    }

    // Back handler returns secondary screens to Dashboard before exiting
    BackHandler(enabled = currentSection != NavSection.DASHBOARD) {
        currentSection = NavSection.DASHBOARD
    }

    MikroTikStudioTheme(darkTheme = themeMode == AppThemeMode.DARK, language = lang) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isTablet = maxWidth >= 840.dp

            val drawerContent: @Composable () -> Unit = {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(276.dp)
                        .background(MaterialTheme.colorScheme.surface)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp)
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(
                            text = "MikroTik Mobile Studio",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (mode == OperatingMode.REAL) {
                                if (realState.isConnected) "REAL • ${realState.deviceInfo?.identity}" else tr(lang, "وضع حقيقي (غير متصل)", "REAL (Disconnected)")
                            } else {
                                "VIRTUAL • ${virtualState.deviceInfo.identity}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

                    var lastGroup = ""
                    NavSection.entries.forEach { section ->
                        val g = section.group(lang)
                        if (g != lastGroup) {
                            lastGroup = g
                            Text(
                                text = g,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                        NavigationDrawerItem(
                            selected = currentSection == section,
                            onClick = {
                                currentSection = section
                                if (!isTablet) scope.launch { drawerState.close() }
                            },
                            icon = { Icon(navIcon(section), contentDescription = null) },
                            label = { Text(section.title(lang), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 1.dp)
                                .testTag("nav_${section.name.lowercase()}")
                        )
                    }
                }
            }

            val workspace: @Composable () -> Unit = {
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .windowInsetsPadding(WindowInsets.statusBars)
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!isTablet) {
                                        IconButton(
                                            onClick = { scope.launch { drawerState.open() } },
                                            modifier = Modifier.testTag("menu_button")
                                        ) {
                                            Icon(Icons.Outlined.Menu, contentDescription = "Open menu")
                                        }
                                    }
                                    Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                                        Text(
                                            text = currentSection.title(lang),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            val online = mode == OperatingMode.VIRTUAL || realState.isConnected
                                            LiveDot(active = online, color = if (mode == OperatingMode.REAL) StatusRunning else StatusInfo)
                                            val routerName = if (mode == OperatingMode.REAL) realState.deviceInfo?.identity ?: tr(lang, "غير متصل", "Disconnected") else virtualState.deviceInfo.identity
                                            val cpu = if (mode == OperatingMode.REAL) realState.deviceInfo?.cpuLoadPercent ?: 0 else virtualState.deviceInfo.cpuLoadPercent
                                            Text(
                                                text = "$routerName • CPU $cpu% • ${ValidationUtils.formatBps(virtualState.trafficHistory.lastOrNull()?.rxBps ?: 0)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    StatusFlagBadge(
                                        if (mode == OperatingMode.REAL) "REAL" else "VIRT",
                                        if (mode == OperatingMode.REAL) StatusWarning else StatusInfo
                                    )
                                    IconButton(onClick = viewModel::toggleLanguage) {
                                        Text(
                                            if (lang == AppLanguage.AR) "EN" else "ع",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = viewModel::toggleTheme) {
                                        Icon(
                                            if (themeMode == AppThemeMode.DARK) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                            contentDescription = "Toggle theme"
                                        )
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                ) { padding ->
                    Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                        when (currentSection) {
                            NavSection.DASHBOARD -> DashboardScreen(
                                lang, mode, virtualState, realState, vouchers,
                                onSwitchMode = viewModel::setOperatingMode,
                                onRefreshReal = viewModel::refreshRealRouterData,
                                onNavigate = { currentSection = it }
                            )
                            NavSection.ROUTERS -> RoutersScreen(
                                lang, savedRouters, realState,
                                onSaveRouter = viewModel::saveRouterProfile,
                                onConnect = viewModel::connectRealRouter,
                                onDisconnect = viewModel::disconnectRealRouter,
                                onDelete = viewModel::deleteRouterProfile
                            )
                            NavSection.INTERFACES -> InterfacesScreen(
                                lang, mode, virtualState, realState,
                                onToggleVirtual = { id -> viewModel.handleVirtualResult("INTERFACE", viewModel.virtualEngine.toggleInterface(id)) },
                                onToggleReal = viewModel::toggleRealInterface,
                                onAddVirtual = { name, type, mtu, listName, vlanId, parent, comment ->
                                    viewModel.handleVirtualResult("INTERFACE", viewModel.virtualEngine.addVirtualInterface(name, type, mtu, listName, vlanId, parent, comment))
                                }
                            )
                            NavSection.BRIDGE -> BridgeScreen(
                                lang, virtualState, mode == OperatingMode.REAL,
                                onAddBridge = { n, s, vf -> viewModel.handleVirtualResult("BRIDGE", viewModel.virtualEngine.addBridge(n, s, vf)) },
                                onAddPort = { b, i, p -> viewModel.handleVirtualResult("BRIDGE", viewModel.virtualEngine.addBridgePort(b, i, p)) },
                                onRemovePort = { id -> viewModel.handleVirtualResult("BRIDGE", viewModel.virtualEngine.removeBridgePort(id)) }
                            )
                            NavSection.IP -> IpScreen(
                                lang, mode, virtualState, realState,
                                onAddIp = { c, i, m -> viewModel.handleVirtualResult("IP", viewModel.virtualEngine.addIpAddress(c, i, m)) },
                                onDeleteIp = { id -> viewModel.handleVirtualResult("IP", viewModel.virtualEngine.deleteIpAddress(id)) },
                                onAddPool = { n, r -> viewModel.handleVirtualResult("POOL", viewModel.virtualEngine.addIpPool(n, r)) },
                                onAddDhcpServer = { n, i, p, l -> viewModel.handleVirtualResult("DHCP", viewModel.virtualEngine.addDhcpServer(n, i, p, l)) },
                                onSimulateLease = { s, h -> viewModel.handleVirtualResult("DHCP", viewModel.virtualEngine.simulateDhcpLease(s, h)) },
                                onUpdateDns = { srv, rem -> viewModel.handleVirtualResult("DNS", viewModel.virtualEngine.updateDns(srv, rem)) },
                                onAddRoute = { dst, gw, d, c -> viewModel.handleVirtualResult("ROUTE", viewModel.virtualEngine.addRoute(dst, gw, d, c)) },
                                onToggleDdns = { en -> viewModel.handleVirtualResult("DDNS", viewModel.virtualEngine.toggleDdns(en)) }
                            )
                            NavSection.FIREWALL -> FirewallScreen(
                                lang, mode, virtualState, realState,
                                onAddRule = { t, ch, act, pr, src, dst, dp, oi, c ->
                                    viewModel.handleVirtualResult("FIREWALL", viewModel.virtualEngine.addFirewallRule(t, ch, act, pr, src, dst, dp, oi, c))
                                },
                                onToggleRule = { viewModel.virtualEngine.toggleFirewallRule(it); viewModel.autoSaveDefaultVirtual() },
                                onMoveRule = { id, up -> viewModel.virtualEngine.moveFirewallRule(id, up); viewModel.autoSaveDefaultVirtual() },
                                onDeleteRule = { viewModel.virtualEngine.deleteFirewallRule(it); viewModel.autoSaveDefaultVirtual() },
                                onAddAddressList = { l, a, c -> viewModel.handleVirtualResult("FIREWALL", viewModel.virtualEngine.addAddressListEntry(l, a, c)) }
                            )
                            NavSection.QUEUES -> QueuesScreen(
                                lang, mode, virtualState, realState,
                                onAddSimpleQueue = { n, t, u, d, bu, bd, p ->
                                    viewModel.handleVirtualResult("QUEUE", viewModel.virtualEngine.addSimpleQueue(n, t, u, d, bu, bd, p))
                                },
                                onToggleQueue = { viewModel.virtualEngine.toggleSimpleQueue(it); viewModel.autoSaveDefaultVirtual() },
                                onDeleteQueue = { viewModel.virtualEngine.deleteSimpleQueue(it); viewModel.autoSaveDefaultVirtual() }
                            )
                            NavSection.HOTSPOT -> HotspotScreen(
                                lang, mode, virtualState, realState,
                                onAddServer = { n, i, p, sp -> viewModel.handleVirtualResult("HOTSPOT", viewModel.virtualEngine.addHotspotServer(n, i, p, sp)) },
                                onAddProfile = { n, r, sh, st, v, dm, pr -> viewModel.handleVirtualResult("HOTSPOT", viewModel.virtualEngine.addHotspotUserProfile(n, r, sh, st, v, dm, pr)) },
                                onAddUser = { u, pw, pr, lu -> viewModel.handleVirtualResult("HOTSPOT", viewModel.virtualEngine.addHotspotUser(u, pw, pr, limitUptime = lu)) },
                                onSimLogin = { u -> viewModel.handleVirtualResult("HOTSPOT", viewModel.virtualEngine.simulateHotspotLogin(u)) },
                                onDisconnectVirtual = { id -> viewModel.handleVirtualResult("HOTSPOT", viewModel.virtualEngine.disconnectHotspotSession(id)) },
                                onDisconnectReal = viewModel::disconnectRealHotspotActive,
                                onToggleUser = { viewModel.virtualEngine.toggleHotspotUser(it); viewModel.autoSaveDefaultVirtual() },
                                onDeleteUser = { viewModel.virtualEngine.deleteHotspotUser(it); viewModel.autoSaveDefaultVirtual() },
                                onAddBinding = { m, a, t, c -> viewModel.handleVirtualResult("HOTSPOT", viewModel.virtualEngine.addIpBinding(m, a, t, c)) },
                                onAddWalledGarden = { h, p, a -> viewModel.handleVirtualResult("HOTSPOT", viewModel.virtualEngine.addWalledGarden(h, p, a)) },
                                onSaveLoginPage = { s -> viewModel.virtualEngine.updateLoginPageSettings(s); viewModel.notify("Login portal saved") }
                            )
                            NavSection.VOUCHERS -> VouchersScreen(
                                lang, mode, batches, vouchers, templates, printDesign, realState.isConnected,
                                onGenerate = viewModel::generateVouchers,
                                onPushToReal = viewModel::pushBatchToRealRouter,
                                onToggleVoucher = viewModel::toggleVoucherDisabled,
                                onDeleteVoucher = viewModel::deleteVoucher,
                                onDeleteBatch = viewModel::deleteBatch,
                                onSaveDesign = viewModel::savePrintDesign,
                                onExport = { name, list, fmt, cb -> viewModel.exportBatchFile(context, name, list, fmt, cb) }
                            )
                            NavSection.PPP -> PppScreen(
                                lang, virtualState, mode == OperatingMode.REAL,
                                onAddSecret = { n, pw, s, pr, c -> viewModel.handleVirtualResult("PPP", viewModel.virtualEngine.addPppSecret(n, pw, s, pr, c)) },
                                onSimConnect = { id -> viewModel.handleVirtualResult("PPP", viewModel.virtualEngine.simulatePppConnect(id)) },
                                onDisconnect = { viewModel.virtualEngine.disconnectPpp(it) }
                            )
                            NavSection.WIRELESS -> WirelessScreen(
                                lang, virtualState,
                                onUpdateWireless = { id, ssid, sec, band, freq, pwr, dis ->
                                    viewModel.handleVirtualResult("WIRELESS", viewModel.virtualEngine.updateWireless(id, ssid, sec, band, freq, pwr, dis))
                                }
                            )
                            NavSection.VPN -> VpnScreen(
                                lang, virtualState,
                                onAddVpn = { n, t, r, ep, pt, la -> viewModel.handleVirtualResult("VPN", viewModel.virtualEngine.addVpnTunnel(n, t, r, ep, pt, la)) },
                                onToggleVpn = { viewModel.virtualEngine.toggleVpnTunnel(it); viewModel.autoSaveDefaultVirtual() }
                            )
                            NavSection.SYSTEM -> SystemScreen(
                                lang, mode, virtualState, realState, snapshots,
                                rscExport = viewModel.virtualEngine.exportRscConfig(),
                                onSetIdentity = { viewModel.handleVirtualResult("SYSTEM", viewModel.virtualEngine.setIdentity(it)) },
                                onSaveSnapshot = viewModel::saveVirtualSnapshot,
                                onRestoreSnapshot = viewModel::restoreSnapshot,
                                onRunScript = { viewModel.handleVirtualResult("SCRIPT", viewModel.virtualEngine.runScript(it)) },
                                onRebootVirtual = { viewModel.handleVirtualResult("SYSTEM", viewModel.virtualEngine.reboot()) },
                                onRebootReal = viewModel::rebootRealRouter,
                                onFactoryReset = { viewModel.handleVirtualResult("SYSTEM", viewModel.virtualEngine.factoryReset()) }
                            )
                            NavSection.TOOLS -> ToolsScreen(
                                lang, mode, virtualState, pingResults, tracerouteHops, scanResults,
                                torchEntries = viewModel.virtualEngine.getTorchEntries(),
                                isRunning = isToolRunning,
                                onRunPing = viewModel::runPingTool,
                                onRunTraceroute = viewModel::runTracerouteTool,
                                onRunScan = viewModel::runIpScanTool
                            )
                            NavSection.SETTINGS -> SettingsAndGuidesScreen(
                                lang, themeMode, operationLogs,
                                onToggleLanguage = viewModel::toggleLanguage,
                                onToggleTheme = viewModel::toggleTheme,
                                onClearLogs = viewModel::clearOperationLogs
                            )
                        }
                    }
                }
            }

            if (isTablet) {
                Row(Modifier.fillMaxSize()) {
                    drawerContent()
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Box(Modifier.weight(1f)) { workspace() }
                }
            } else {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = { ModalDrawerSheet { drawerContent() } },
                    content = workspace
                )
            }
        }
    }
}

private fun navIcon(section: NavSection): ImageVector = when (section) {
    NavSection.DASHBOARD -> Icons.Outlined.Dashboard
    NavSection.ROUTERS -> Icons.Outlined.Router
    NavSection.INTERFACES -> Icons.Outlined.SettingsEthernet
    NavSection.BRIDGE -> Icons.Outlined.Hub
    NavSection.IP -> Icons.Outlined.Language
    NavSection.FIREWALL -> Icons.Outlined.Security
    NavSection.QUEUES -> Icons.Outlined.Speed
    NavSection.HOTSPOT -> Icons.Outlined.WifiTethering
    NavSection.VOUCHERS -> Icons.Outlined.ConfirmationNumber
    NavSection.PPP -> Icons.Outlined.Cable
    NavSection.WIRELESS -> Icons.Outlined.Wifi
    NavSection.VPN -> Icons.Outlined.VpnLock
    NavSection.SYSTEM -> Icons.Outlined.DeveloperBoard
    NavSection.TOOLS -> Icons.Outlined.Build
    NavSection.SETTINGS -> Icons.Outlined.Settings
}
