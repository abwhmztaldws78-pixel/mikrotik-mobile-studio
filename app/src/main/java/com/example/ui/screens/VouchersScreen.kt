package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.PrintDesignEntity
import com.example.data.db.VoucherBatchEntity
import com.example.data.db.VoucherEntity
import com.example.data.db.VoucherTemplateEntity
import com.example.domain.model.AppLanguage
import com.example.domain.model.OperatingMode
import com.example.domain.validation.ValidationUtils
import com.example.ui.components.*
import com.example.ui.i18n.tr
import com.example.ui.theme.*
import com.example.voucher.PasswordPattern
import com.example.voucher.QrMatrixGenerator
import com.example.voucher.VoucherExporter
import com.example.voucher.VoucherGenerationRequest
import java.io.File

@Composable
fun VouchersScreen(
    lang: AppLanguage,
    mode: OperatingMode,
    batches: List<VoucherBatchEntity>,
    vouchers: List<VoucherEntity>,
    templates: List<VoucherTemplateEntity>,
    printDesign: PrintDesignEntity,
    isRealConnected: Boolean,
    onGenerate: (VoucherGenerationRequest, Boolean) -> Unit,
    onPushToReal: (List<VoucherEntity>) -> Unit,
    onToggleVoucher: (VoucherEntity) -> Unit,
    onDeleteVoucher: (VoucherEntity) -> Unit,
    onDeleteBatch: (Long) -> Unit,
    onSaveDesign: (PrintDesignEntity) -> Unit,
    onExport: (String, List<VoucherEntity>, String, (File, String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var selectedBatchFilter by remember { mutableStateOf<Long?>(null) }

    val tabs = listOf(
        tr(lang, "توليد كروت", "Generator"),
        tr(lang, "المجموعات", "Batches"),
        tr(lang, "الكروت", "Cards"),
        tr(lang, "تصميم وطباعة", "Designer & Print")
    )

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Spacer(Modifier.height(8.dp))
        ScrollableFilterTabs(tabs, tab) { tab = it }
        Spacer(Modifier.height(10.dp))

        when (tab) {
            0 -> GeneratorTab(lang, mode, templates, onGenerate)
            1 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (batches.isEmpty()) item { EmptyPlaceholder(Icons.Outlined.ConfirmationNumber, tr(lang, "لا توجد مجموعات كروت", "No voucher batches yet")) }
                items(batches, key = { it.id }) { batch ->
                    val cards = vouchers.filter { it.batchId == batch.id }
                    val synced = cards.count { it.routerSyncState == "SYNCED" }
                    WinBoxPanel(
                        title = batch.name,
                        icon = Icons.Outlined.Folder,
                        countBadge = cards.size,
                        trailing = {
                            StatusFlagBadge(batch.targetMode, if (batch.targetMode == "REAL") StatusWarning else StatusInfo)
                            IconButton(onClick = { onDeleteBatch(batch.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete batch", tint = StatusError)
                            }
                        }
                    ) {
                        Text("Profile: ${batch.profileName} • ${batch.durationLabel} • ${batch.rateLimit} • Price: ${batch.price.ifBlank { "-" }}", style = MaterialTheme.typography.bodySmall)
                        Text("Synced to router: $synced / ${cards.size}", style = MaterialTheme.typography.labelSmall, color = if (synced > 0) StatusRunning else MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = {
                                onExport(batch.name, cards, "CSV") { f, mime -> VoucherExporter.shareFile(context, f, mime) }
                            }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("CSV", maxLines = 1) }
                            OutlinedButton(onClick = {
                                onExport(batch.name, cards, "XLS") { f, mime -> VoucherExporter.shareFile(context, f, mime) }
                            }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Excel", maxLines = 1) }
                            FilledTonalButton(onClick = {
                                onExport(batch.name, cards, "PDF") { f, _ -> VoucherExporter.printPdfFile(context, f, batch.name) }
                            }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Print", maxLines = 1) }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { selectedBatchFilter = batch.id; tab = 2 },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text(tr(lang, "عرض الكروت", "View Cards")) }
                            Button(
                                onClick = { onPushToReal(cards) },
                                enabled = isRealConnected && cards.isNotEmpty(),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text(tr(lang, "إرسال للراوتر", "Push to Router")) }
                        }
                    }
                }
            }
            2 -> {
                SearchInputBar(search, { search = it }, tr(lang, "ابحث باسم المستخدم أو المجموعة...", "Search voucher code or batch..."))
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ALL", "UNUSED", "ACTIVE", "DISABLED").forEach { st ->
                        FilterChip(selected = statusFilter == st, onClick = { statusFilter = st }, label = { Text(st) })
                    }
                    if (selectedBatchFilter != null) {
                        FilterChip(selected = true, onClick = { selectedBatchFilter = null }, label = { Text("Clear Batch") })
                    }
                }
                Spacer(Modifier.height(6.dp))
                val filtered = vouchers.filter { v ->
                    (selectedBatchFilter == null || v.batchId == selectedBatchFilter) &&
                        (statusFilter == "ALL" || v.status == statusFilter) &&
                        (search.isBlank() || v.username.contains(search, true) || v.batchName.contains(search, true))
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (filtered.isEmpty()) item { EmptyPlaceholder(Icons.Outlined.ConfirmationNumber, tr(lang, "لا توجد كروت مطابقة", "No matching vouchers")) }
                    items(filtered.take(200), key = { it.id }) { v ->
                        WinBoxPanel(
                            title = "${v.username}  /  ${v.password}",
                            icon = Icons.Outlined.QrCode2,
                            trailing = {
                                StatusFlagBadge(v.status, when (v.status) { "UNUSED" -> StatusRunning; "DISABLED" -> StatusError; else -> StatusWarning })
                                Spacer(Modifier.width(4.dp))
                                StatusFlagBadge(v.routerSyncState, when (v.routerSyncState) { "SYNCED" -> StatusRunning; "FAILED" -> StatusError; else -> StatusDisabled })
                            }
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${v.batchName} • ${v.profileName} • ${v.durationLabel}", style = MaterialTheme.typography.labelSmall)
                                Row {
                                    IconButton(onClick = { onToggleVoucher(v) }) { Icon(if (v.status == "DISABLED") Icons.Outlined.PlayArrow else Icons.Outlined.Block, contentDescription = "Toggle voucher") }
                                    IconButton(onClick = { onDeleteVoucher(v) }) { Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete voucher", tint = StatusError) }
                                }
                            }
                            if (v.syncError.isNotBlank()) Text(v.syncError, style = MaterialTheme.typography.labelSmall, color = StatusError)
                        }
                    }
                }
            }
            3 -> CardDesignerTab(lang, printDesign, vouchers.firstOrNull(), onSaveDesign) {
                val sampleList = if (vouchers.isNotEmpty()) vouchers.take(printDesign.cardsPerPage) else emptyList()
                onExport("Preview_Cards", sampleList, "PDF") { f, _ -> VoucherExporter.printPdfFile(context, f, "MikroTik Vouchers") }
            }
        }
    }
}

@Composable
private fun GeneratorTab(
    lang: AppLanguage,
    mode: OperatingMode,
    templates: List<VoucherTemplateEntity>,
    onGenerate: (VoucherGenerationRequest, Boolean) -> Unit
) {
    var batchName by remember { mutableStateOf("Batch-${System.currentTimeMillis() % 10000}") }
    var countText by remember { mutableStateOf("50") }
    var prefix by remember { mutableStateOf("VIP") }
    var pattern by remember { mutableStateOf(PasswordPattern.NUMERIC) }
    var lengthText by remember { mutableStateOf("6") }
    var sameUserPass by remember { mutableStateOf(false) }
    var profile by remember { mutableStateOf("1D-10M") }
    var duration by remember { mutableStateOf("1d") }
    var validity by remember { mutableStateOf("3d") }
    var rateLimit by remember { mutableStateOf("4M/10M") }
    var dataMbText by remember { mutableStateOf("4096") }
    var sharedText by remember { mutableStateOf("1") }
    var price by remember { mutableStateOf("10") }
    var syncVirtual by remember { mutableStateOf(true) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
        if (templates.isNotEmpty()) {
            item {
                WinBoxPanel(title = tr(lang, "قوالب سريعة قابلة للتعديل", "Editable Quick Templates"), icon = Icons.Outlined.AutoAwesome) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        templates.take(3).forEach { tpl ->
                            AssistChip(
                                onClick = {
                                    prefix = tpl.prefix; profile = tpl.profileName; duration = tpl.durationLabel
                                    validity = tpl.validityLabel; rateLimit = tpl.rateLimit; price = tpl.price
                                    dataMbText = (tpl.dataLimitBytes / (1024 * 1024)).toString()
                                    sharedText = tpl.sharedUsers.toString(); lengthText = tpl.passwordLength.toString()
                                    sameUserPass = tpl.sameUserAndPassword
                                    pattern = runCatching { PasswordPattern.valueOf(tpl.passwordPattern) }.getOrDefault(PasswordPattern.NUMERIC)
                                },
                                label = { Text(tpl.name, maxLines = 1) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            )
                        }
                    }
                    if (templates.size > 3) {
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            templates.drop(3).take(3).forEach { tpl ->
                                AssistChip(
                                    onClick = {
                                        prefix = tpl.prefix; profile = tpl.profileName; duration = tpl.durationLabel
                                        validity = tpl.validityLabel; rateLimit = tpl.rateLimit; price = tpl.price
                                        dataMbText = (tpl.dataLimitBytes / (1024 * 1024)).toString()
                                        sharedText = tpl.sharedUsers.toString(); lengthText = tpl.passwordLength.toString()
                                        sameUserPass = tpl.sameUserAndPassword
                                        pattern = runCatching { PasswordPattern.valueOf(tpl.passwordPattern) }.getOrDefault(PasswordPattern.NUMERIC)
                                    },
                                    label = { Text(tpl.name, maxLines = 1) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            WinBoxPanel(title = tr(lang, "إعدادات توليد مجموعة الكروت", "Voucher Batch Settings"), icon = Icons.Outlined.ConfirmationNumber) {
                OutlinedTextField(value = batchName, onValueChange = { batchName = it }, label = { Text(tr(lang, "اسم المجموعة", "Batch Name")) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("10", "50", "100", "500", "1000").forEach { n ->
                        FilterChip(selected = countText == n, onClick = { countText = n }, label = { Text(n) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = countText, onValueChange = { countText = it.filter(Char::isDigit) }, label = { Text(tr(lang, "العدد", "Count")) }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = prefix, onValueChange = { prefix = it }, label = { Text(tr(lang, "البادئة", "Prefix")) }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = lengthText, onValueChange = { lengthText = it.filter(Char::isDigit) }, label = { Text(tr(lang, "الطول", "Length")) }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Spacer(Modifier.height(8.dp))
                ScrollableFilterTabs(PasswordPattern.entries.map { it.label }, PasswordPattern.entries.indexOf(pattern)) { pattern = PasswordPattern.entries[it] }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = sameUserPass, onCheckedChange = { sameUserPass = it })
                    Text(tr(lang, "اسم المستخدم وكلمة المرور متطابقان", "Username equals Password"), style = MaterialTheme.typography.bodySmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = profile, onValueChange = { profile = it }, label = { Text("Profile") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = rateLimit, onValueChange = { rateLimit = it }, label = { Text("Speed (up/down)") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = duration, onValueChange = { duration = it }, label = { Text("Duration") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = validity, onValueChange = { validity = it }, label = { Text("Validity") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text("Price") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = dataMbText, onValueChange = { dataMbText = it.filter(Char::isDigit) }, label = { Text("Data Limit (MB)") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = sharedText, onValueChange = { sharedText = it.filter(Char::isDigit) }, label = { Text("Shared Devices") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                if (mode == OperatingMode.VIRTUAL) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = syncVirtual, onCheckedChange = { syncVirtual = it })
                        Text(tr(lang, "إضافة الكروت تلقائياً لمستخدمي الهوت سبوت الافتراضي", "Import directly into Virtual Hotspot"), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        val req = VoucherGenerationRequest(
                            batchName = batchName,
                            count = countText.toIntOrNull() ?: 10,
                            prefix = prefix,
                            passwordPattern = pattern,
                            passwordLength = lengthText.toIntOrNull() ?: 6,
                            sameUserAndPassword = sameUserPass,
                            profileName = profile,
                            durationLabel = duration,
                            validityLabel = validity,
                            rateLimit = rateLimit,
                            dataLimitBytes = (dataMbText.toLongOrNull() ?: 0L) * 1024L * 1024L,
                            sharedUsers = sharedText.toIntOrNull() ?: 1,
                            price = price,
                            targetMode = mode.name
                        )
                        onGenerate(req, syncVirtual)
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("generate_vouchers_button")
                ) {
                    Icon(Icons.Outlined.AutoFixHigh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(tr(lang, "توليد وحفظ الكروت", "Generate & Save Vouchers"))
                }
            }
        }
    }
}

@Composable
private fun CardDesignerTab(
    lang: AppLanguage,
    current: PrintDesignEntity,
    sampleCard: VoucherEntity?,
    onSave: (PrintDesignEntity) -> Unit,
    onPrintPdf: () -> Unit
) {
    var netName by remember(current.networkName) { mutableStateOf(current.networkName) }
    var showQr by remember(current.showQrCode) { mutableStateOf(current.showQrCode) }
    var showPrice by remember(current.showPrice) { mutableStateOf(current.showPrice) }
    var showSpeed by remember(current.showSpeed) { mutableStateOf(current.showSpeed) }
    var showData by remember(current.showDataLimit) { mutableStateOf(current.showDataLimit) }
    var perPage by remember(current.cardsPerPage) { mutableIntStateOf(current.cardsPerPage) }
    var cardSize by remember(current.cardSize) { mutableStateOf(current.cardSize) }

    val previewUser = sampleCard?.username ?: "VIP482910"
    val previewPass = sampleCard?.password ?: "739154"
    val previewQr = remember(previewUser, previewPass) {
        QrMatrixGenerator.renderBitmap("U:$previewUser;P:$previewPass", 140).asImageBitmap()
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            WinBoxPanel(title = tr(lang, "معاينة حية للبطاقة", "Live Voucher Card Preview"), icon = Icons.Outlined.Preview) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    border = BorderStroke(1.5.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            Modifier.fillMaxWidth().background(Color(0xFF00A8E8)).padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(netName, color = Color.White, fontWeight = FontWeight.Bold)
                            if (showPrice) Text(sampleCard?.price?.ifBlank { "10" } ?: "10", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("USER", color = Color(0xFF64748B), style = MaterialTheme.typography.labelSmall)
                                Text(previewUser, color = Color(0xFF0F172A), fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(6.dp))
                                Text("PASS", color = Color(0xFF64748B), style = MaterialTheme.typography.labelSmall)
                                Text(previewPass, color = Color(0xFF0F172A), fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(6.dp))
                                val meta = buildList {
                                    add(sampleCard?.durationLabel ?: "1d")
                                    if (showSpeed) add(sampleCard?.rateLimit ?: "4M/10M")
                                    if (showData) add(sampleCard?.dataLimitBytes?.takeIf { it > 0 }?.let(ValidationUtils::formatBytes) ?: "4 GB")
                                }.joinToString(" • ")
                                Text(meta, color = Color(0xFF334155), style = MaterialTheme.typography.labelSmall)
                            }
                            if (showQr) {
                                Image(bitmap = previewQr, contentDescription = "Voucher QR Code", modifier = Modifier.size(84.dp))
                            }
                        }
                    }
                }
            }
        }
        item {
            WinBoxPanel(title = tr(lang, "تخصيص التصميم والطباعة", "Design & Page Layout"), icon = Icons.Outlined.Print) {
                OutlinedTextField(value = netName, onValueChange = { netName = it }, label = { Text(tr(lang, "اسم الشبكة", "Network Name")) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("COMPACT", "STANDARD", "LARGE").forEach { sz ->
                        FilterChip(selected = cardSize == sz, onClick = { cardSize = sz }, label = { Text(sz) })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(6, 9, 12, 18, 24).forEach { n ->
                        FilterChip(selected = perPage == n, onClick = { perPage = n }, label = { Text("$n/pg") })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(showQr, { showQr = it }); Text("QR Code") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(showPrice, { showPrice = it }); Text(tr(lang, "إظهار السعر", "Show Price")) }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(showSpeed, { showSpeed = it }); Text(tr(lang, "إظهار السرعة", "Show Speed")) }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(showData, { showData = it }); Text(tr(lang, "إظهار حجم البيانات", "Show Data Limit")) }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSave(current.copy(networkName = netName, showQrCode = showQr, showPrice = showPrice, showSpeed = showSpeed, showDataLimit = showData, cardsPerPage = perPage, cardSize = cardSize)) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text(tr(lang, "حفظ القالب", "Save Layout")) }
                    Button(
                        onClick = onPrintPdf,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text(tr(lang, "طباعة PDF", "Print PDF")) }
                }
            }
        }
    }
}
