package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.db.*
import com.example.data.repository.AppRepository
import com.example.domain.model.*
import com.example.network.*
import com.example.security.LogSanitizer
import com.example.simulation.VirtualRouterEngine
import com.example.simulation.VirtualRouterState
import com.example.voucher.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class UiBanner(val message: String, val isError: Boolean = false, val id: Long = System.nanoTime())

data class RealRouterRuntimeState(
    val activeRouter: SavedRouterEntity? = null,
    val isConnecting: Boolean = false,
    val isConnected: Boolean = false,
    val lastError: String? = null,
    val deviceInfo: RouterDeviceInfo? = null,
    val capabilities: RouterCapabilities? = null,
    val interfaces: List<NetworkInterface> = emptyList(),
    val ipAddresses: List<IpAddressEntry> = emptyList(),
    val hotspotProfiles: List<HotspotUserProfile> = emptyList(),
    val hotspotUsers: List<HotspotUser> = emptyList(),
    val hotspotActive: List<HotspotActiveSession> = emptyList(),
    val firewallFilter: List<FirewallRule> = emptyList(),
    val firewallNat: List<FirewallRule> = emptyList(),
    val queues: List<SimpleQueue> = emptyList(),
    val logs: List<RouterLogEntry> = emptyList(),
    val lastSyncedAt: Long = 0L
)

class StudioViewModel(
    private val repository: AppRepository
) : ViewModel() {

    val virtualEngine = VirtualRouterEngine()
    val virtualState: StateFlow<VirtualRouterState> = virtualEngine.state

    private val _language = MutableStateFlow(AppLanguage.AR)
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _themeMode = MutableStateFlow(AppThemeMode.DARK)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _operatingMode = MutableStateFlow(OperatingMode.VIRTUAL)
    val operatingMode: StateFlow<OperatingMode> = _operatingMode.asStateFlow()

    private val _realState = MutableStateFlow(RealRouterRuntimeState())
    val realState: StateFlow<RealRouterRuntimeState> = _realState.asStateFlow()

    private val _banner = MutableStateFlow<UiBanner?>(null)
    val banner: StateFlow<UiBanner?> = _banner.asStateFlow()

    private val _pingResults = MutableStateFlow<List<DiagnosticPingResult>>(emptyList())
    val pingResults: StateFlow<List<DiagnosticPingResult>> = _pingResults.asStateFlow()

    private val _tracerouteHops = MutableStateFlow<List<TracerouteHop>>(emptyList())
    val tracerouteHops: StateFlow<List<TracerouteHop>> = _tracerouteHops.asStateFlow()

    private val _scanResults = MutableStateFlow<List<ScanEntry>>(emptyList())
    val scanResults: StateFlow<List<ScanEntry>> = _scanResults.asStateFlow()

    private val _isToolRunning = MutableStateFlow(false)
    val isToolRunning: StateFlow<Boolean> = _isToolRunning.asStateFlow()

    private var activeClient: RouterClient? = null

    val savedRouters: StateFlow<List<SavedRouterEntity>> = repository.savedRouters
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val snapshots: StateFlow<List<VirtualRouterSnapshotEntity>> = repository.snapshots
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val voucherBatches: StateFlow<List<VoucherBatchEntity>> = repository.voucherBatches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val vouchers: StateFlow<List<VoucherEntity>> = repository.vouchers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val voucherTemplates: StateFlow<List<VoucherTemplateEntity>> = repository.voucherTemplates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val printDesign: StateFlow<PrintDesignEntity> = repository.printDesign
        .map { it ?: PrintDesignEntity() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PrintDesignEntity())

    val operationLogs: StateFlow<List<OperationLogEntity>> = repository.operationLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repository.seedDefaultTemplatesIfEmpty()
            val settings = repository.getSettings()
            _language.value = if (settings.language == "en") AppLanguage.EN else AppLanguage.AR
            _themeMode.value = if (settings.themeMode == "LIGHT") AppThemeMode.LIGHT else AppThemeMode.DARK
            _operatingMode.value = if (settings.operatingMode == "REAL") OperatingMode.REAL else OperatingMode.VIRTUAL

            repository.getVirtualSnapshot("default")?.let { snap ->
                virtualEngine.restoreSnapshotJson(snap.jsonPayload)
            }
        }
        viewModelScope.launch {
            while (isActive) {
                delay(2000)
                if (_operatingMode.value == OperatingMode.VIRTUAL) {
                    virtualEngine.tick()
                }
            }
        }
    }

    fun clearBanner() { _banner.value = null }

    fun notify(message: String, isError: Boolean = false) {
        _banner.value = UiBanner(LogSanitizer.sanitize(message), isError)
    }

    private fun persistSettings() {
        viewModelScope.launch {
            repository.saveSettings(
                AppSettingsEntity(
                    language = _language.value.code,
                    themeMode = _themeMode.value.name,
                    operatingMode = _operatingMode.value.name,
                    activeRouterId = _realState.value.activeRouter?.id
                )
            )
        }
    }

    fun toggleLanguage() {
        _language.value = if (_language.value == AppLanguage.AR) AppLanguage.EN else AppLanguage.AR
        persistSettings()
    }

    fun toggleTheme() {
        _themeMode.value = if (_themeMode.value == AppThemeMode.DARK) AppThemeMode.LIGHT else AppThemeMode.DARK
        persistSettings()
    }

    fun setOperatingMode(mode: OperatingMode) {
        _operatingMode.value = mode
        persistSettings()
        viewModelScope.launch {
            repository.log("SYSTEM", "MODE", "Switched to ${mode.name} mode", "OK", "")
        }
    }

    // --- Virtual Router Persistence ---
    fun saveVirtualSnapshot(snapshotName: String = "default") {
        viewModelScope.launch {
            val id = if (snapshotName == "default") "default" else snapshotName.lowercase().replace(Regex("[^a-z0-9_-]"), "_")
            val json = virtualEngine.exportSnapshotJson()
            repository.saveVirtualSnapshot(id, snapshotName, json)
            repository.log("VIRTUAL", "SNAPSHOT", "Saved snapshot '$snapshotName'", "OK", "${json.length} bytes")
            notify("Snapshot '$snapshotName' saved")
        }
    }

    fun restoreSnapshot(snapshot: VirtualRouterSnapshotEntity) {
        virtualEngine.restoreSnapshotJson(snapshot.jsonPayload)
            .onSuccess { msg ->
                viewModelScope.launch { repository.log("VIRTUAL", "SNAPSHOT", "Restored '${snapshot.routerName}'", "OK", msg) }
                notify(msg)
            }
            .onFailure { notify(it.message ?: "Restore failed", true) }
    }

    fun autoSaveDefaultVirtual() {
        viewModelScope.launch {
            repository.saveVirtualSnapshot("default", virtualEngine.state.value.deviceInfo.identity, virtualEngine.exportSnapshotJson())
        }
    }

    fun handleVirtualResult(category: String, result: Result<String>) {
        result.onSuccess { msg ->
            autoSaveDefaultVirtual()
            viewModelScope.launch { repository.log("VIRTUAL", category, msg, "OK", "") }
            notify(msg)
        }.onFailure { err ->
            val msg = err.message ?: "Operation failed"
            viewModelScope.launch { repository.log("VIRTUAL", category, msg, "ERROR", "") }
            notify(msg, isError = true)
        }
    }

    // --- Real Router Management ---
    fun saveRouterProfile(
        existingId: Long = 0,
        name: String,
        host: String,
        port: Int,
        protocol: RouterProtocol,
        username: String,
        password: String,
        verifyTls: Boolean,
        readOnly: Boolean
    ) {
        if (name.isBlank() || host.isBlank() || username.isBlank()) {
            notify("Name, host, and username are required", true)
            return
        }
        viewModelScope.launch {
            repository.saveRouter(existingId, name, host, port, protocol.name, username, password, verifyTls, readOnly)
            notify("Router '$name' saved securely")
        }
    }

    fun deleteRouterProfile(id: Long) {
        viewModelScope.launch {
            if (_realState.value.activeRouter?.id == id) disconnectRealRouter()
            repository.deleteRouter(id)
            notify("Router profile deleted")
        }
    }

    fun connectRealRouter(router: SavedRouterEntity) {
        viewModelScope.launch {
            _realState.update { it.copy(activeRouter = router, isConnecting = true, lastError = null, isConnected = false) }
            val plainPassword = repository.getDecryptedPassword(router)
            val proto = runCatching { RouterProtocol.valueOf(router.protocol) }.getOrDefault(RouterProtocol.REST_HTTPS)
            val config = RouterConnectionConfig(
                id = router.id,
                name = router.name,
                host = router.host,
                port = router.port,
                protocol = proto,
                username = router.username,
                password = plainPassword,
                verifyTls = router.verifyTls,
                readOnlyMode = router.readOnlyMode
            )
            val client = RouterClientFactory.create(config)
            val testRes = client.testConnection()
            testRes.onSuccess { (info, caps) ->
                activeClient = client
                repository.updateRouterMeta(router, info.version, info.boardName)
                repository.log("REAL", "CONNECT", "Connected to ${router.host}:${router.port}", "OK", "RouterOS ${info.version} (${info.boardName})")
                _operatingMode.value = OperatingMode.REAL
                persistSettings()
                _realState.update {
                    it.copy(
                        isConnecting = false,
                        isConnected = true,
                        deviceInfo = info,
                        capabilities = caps,
                        lastError = null,
                        lastSyncedAt = System.currentTimeMillis()
                    )
                }
                notify("Connected to ${info.identity} (${info.version})")
                refreshRealRouterData()
            }.onFailure { err ->
                activeClient = null
                val msg = err.message ?: "Connection failed"
                repository.log("REAL", "CONNECT", "Failed connecting to ${router.host}:${router.port}", "ERROR", msg)
                _realState.update { it.copy(isConnecting = false, isConnected = false, lastError = msg) }
                notify(msg, isError = true)
            }
        }
    }

    fun disconnectRealRouter() {
        activeClient = null
        _realState.value = RealRouterRuntimeState()
        notify("Disconnected from real router")
    }

    fun refreshRealRouterData() {
        val client = activeClient ?: return
        viewModelScope.launch {
            val info = client.fetchDeviceInfo().getOrNull()
            val ifs = client.fetchInterfaces().getOrDefault(emptyList())
            val ips = client.fetchIpAddresses().getOrDefault(emptyList())
            val profiles = client.fetchHotspotUserProfiles().getOrDefault(emptyList())
            val users = client.fetchHotspotUsers().getOrDefault(emptyList())
            val active = client.fetchHotspotActive().getOrDefault(emptyList())
            val fwFilter = client.fetchFirewallRules(FirewallTable.FILTER).getOrDefault(emptyList())
            val fwNat = client.fetchFirewallRules(FirewallTable.NAT).getOrDefault(emptyList())
            val queues = client.fetchSimpleQueues().getOrDefault(emptyList())
            val logs = client.fetchLogs().getOrDefault(emptyList())
            _realState.update {
                it.copy(
                    deviceInfo = info ?: it.deviceInfo,
                    interfaces = ifs,
                    ipAddresses = ips,
                    hotspotProfiles = profiles,
                    hotspotUsers = users,
                    hotspotActive = active,
                    firewallFilter = fwFilter,
                    firewallNat = fwNat,
                    queues = queues,
                    logs = logs,
                    lastSyncedAt = System.currentTimeMillis()
                )
            }
        }
    }

    fun toggleRealInterface(iface: NetworkInterface) {
        val client = activeClient ?: run { notify("Not connected to a real router", true); return }
        viewModelScope.launch {
            client.toggleInterface(iface.id, !iface.disabled)
                .onSuccess {
                    repository.log("REAL", "INTERFACE", "${iface.name} disabled=${!iface.disabled}", "OK", "")
                    notify("${iface.name} updated on router")
                    refreshRealRouterData()
                }
                .onFailure { notify(it.message ?: "Failed to update interface", true) }
        }
    }

    fun disconnectRealHotspotActive(session: HotspotActiveSession) {
        val client = activeClient ?: return
        viewModelScope.launch {
            client.removeHotspotActive(session.id)
                .onSuccess {
                    repository.log("REAL", "HOTSPOT", "Disconnected ${session.user}", "OK", "")
                    notify("Disconnected ${session.user}")
                    refreshRealRouterData()
                }
                .onFailure { notify(it.message ?: "Disconnect failed", true) }
        }
    }

    fun rebootRealRouter() {
        val client = activeClient ?: return
        viewModelScope.launch {
            client.reboot()
                .onSuccess {
                    repository.log("REAL", "SYSTEM", "Reboot command confirmed by router", "WARN", "")
                    notify("Reboot command sent to router")
                    disconnectRealRouter()
                }
                .onFailure { notify(it.message ?: "Reboot rejected", true) }
        }
    }

    // --- Voucher Generation, Sync, Export, Print ---
    fun generateVouchers(request: VoucherGenerationRequest, syncToActiveVirtual: Boolean) {
        viewModelScope.launch {
            val existingLocal = repository.getAllVoucherUsernames()
            val existingVirtual = virtualState.value.hotspotUsers.map { it.name }.toSet()
            val existing = existingLocal + existingVirtual

            val genResult = VoucherGenerator.generate(request, existing)
            genResult.onSuccess { generated ->
                val (batchId, inserted) = repository.insertVoucherBatchWithCards(generated.batch, generated.vouchers)
                if (request.targetMode == "VIRTUAL" && syncToActiveVirtual) {
                    val hsUsers = generated.vouchers.map { v ->
                        HotspotUser(
                            id = "v-${v.username}",
                            name = v.username,
                            password = v.password,
                            profileName = v.profileName,
                            limitUptime = v.durationLabel,
                            limitBytesTotal = v.dataLimitBytes,
                            batchName = v.batchName
                        )
                    }
                    virtualEngine.importVouchersAsHotspotUsers(hsUsers)
                    autoSaveDefaultVirtual()
                }
                repository.log(request.targetMode, "VOUCHER", "Generated $inserted vouchers in '${request.batchName}'", "OK", "batchId=$batchId, profile=${request.profileName}")
                notify("Generated $inserted unique vouchers")
            }.onFailure { err ->
                notify(err.message ?: "Generation failed", true)
            }
        }
    }

    fun pushBatchToRealRouter(batchVouchers: List<VoucherEntity>) {
        val client = activeClient ?: run {
            notify("Connect to a real MikroTik router first", true)
            return
        }
        if (batchVouchers.isEmpty()) return
        viewModelScope.launch {
            val hsList = batchVouchers.map { v ->
                HotspotUser(
                    id = "",
                    name = v.username,
                    password = v.password,
                    profileName = v.profileName,
                    limitUptime = v.durationLabel,
                    limitBytesTotal = v.dataLimitBytes,
                    comment = "MMS:${v.batchName}"
                )
            }
            val res = pushVouchersSafely(client, hsList)
            res.onSuccess { outcomes ->
                val map = outcomes.associateBy { it.username }
                var ok = 0
                var failed = 0
                for (v in batchVouchers) {
                    val o = map[v.username] ?: continue
                    if (o.success) {
                        ok++
                        repository.updateVoucher(v.copy(routerSyncState = "SYNCED", syncError = ""))
                    } else {
                        failed++
                        repository.updateVoucher(v.copy(routerSyncState = "FAILED", syncError = o.error))
                    }
                }
                repository.log("REAL", "VOUCHER_SYNC", "Synced $ok, failed/skipped $failed", if (failed > 0) "WARN" else "OK", "")
                notify("Router sync: $ok added, $failed failed/skipped", isError = failed > 0 && ok == 0)
                refreshRealRouterData()
            }.onFailure { err ->
                notify("Sync aborted: ${err.message}", true)
            }
        }
    }

    fun toggleVoucherDisabled(v: VoucherEntity) {
        viewModelScope.launch {
            val next = if (v.status == "DISABLED") "UNUSED" else "DISABLED"
            repository.updateVoucher(v.copy(status = next))
        }
    }

    fun deleteVoucher(v: VoucherEntity) {
        viewModelScope.launch { repository.deleteVoucher(v) }
    }

    fun deleteBatch(batchId: Long) {
        viewModelScope.launch {
            repository.deleteVoucherBatch(batchId)
            notify("Batch deleted")
        }
    }

    fun saveTemplate(template: VoucherTemplateEntity) {
        viewModelScope.launch {
            repository.saveVoucherTemplate(template)
            notify("Template '${template.name}' saved")
        }
    }

    fun deleteTemplate(template: VoucherTemplateEntity) {
        viewModelScope.launch { repository.deleteVoucherTemplate(template) }
    }

    fun savePrintDesign(settings: PrintDesignEntity) {
        viewModelScope.launch {
            repository.savePrintDesign(settings)
            notify("Print design saved")
        }
    }

    fun exportBatchFile(context: Context, batchName: String, cards: List<VoucherEntity>, format: String, onFileReady: (File, String) -> Unit) {
        if (cards.isEmpty()) { notify("No vouchers to export", true); return }
        viewModelScope.launch {
            val res = when (format) {
                "CSV" -> VoucherExporter.exportCsv(context, batchName, cards).map { it to "text/csv" }
                "XLS" -> VoucherExporter.exportExcelXml(context, batchName, cards).map { it to "application/vnd.ms-excel" }
                else -> VoucherExporter.exportPdf(context, batchName, cards, printDesign.value).map { it to "application/pdf" }
            }
            res.onSuccess { (file, mime) ->
                repository.log("SYSTEM", "EXPORT", "Exported ${cards.size} cards as $format", "OK", file.name)
                onFileReady(file, mime)
            }.onFailure { notify(it.message ?: "Export failed", true) }
        }
    }

    // --- Diagnostics ---
    fun runPingTool(host: String) {
        val clean = host.trim()
        if (clean.isEmpty()) { notify("Enter target IP or hostname", true); return }
        viewModelScope.launch {
            _isToolRunning.value = true
            if (_operatingMode.value == OperatingMode.REAL) {
                val client = activeClient
                if (client == null) {
                    _isToolRunning.value = false
                    notify("Not connected to real router", true)
                    return@launch
                }
                client.runPing(clean, 4)
                    .onSuccess { _pingResults.value = it }
                    .onFailure { notify(it.message ?: "Ping error", true) }
            } else {
                delay(350)
                _pingResults.value = virtualEngine.runSimulatedPing(clean, 4)
            }
            _isToolRunning.value = false
        }
    }

    fun runTracerouteTool(host: String) {
        val clean = host.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _isToolRunning.value = true
            delay(300)
            _tracerouteHops.value = virtualEngine.runSimulatedTraceroute(clean)
            _isToolRunning.value = false
        }
    }

    fun runIpScanTool() {
        viewModelScope.launch {
            _isToolRunning.value = true
            delay(250)
            _scanResults.value = virtualEngine.runIpScan()
            _isToolRunning.value = false
        }
    }

    fun clearOperationLogs() {
        viewModelScope.launch { repository.clearLogs(); notify("Logs cleared") }
    }

    class Factory(private val repository: AppRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StudioViewModel(repository) as T
        }
    }
}
