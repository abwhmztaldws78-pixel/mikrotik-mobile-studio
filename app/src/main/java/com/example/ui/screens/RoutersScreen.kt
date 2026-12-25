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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.SavedRouterEntity
import com.example.domain.model.AppLanguage
import com.example.domain.model.RouterProtocol
import com.example.domain.validation.ValidationUtils
import com.example.ui.RealRouterRuntimeState
import com.example.ui.components.*
import com.example.ui.i18n.tr
import com.example.ui.theme.*

@Composable
fun RoutersScreen(
    lang: AppLanguage,
    savedRouters: List<SavedRouterEntity>,
    realState: RealRouterRuntimeState,
    onSaveRouter: (Long, String, String, Int, RouterProtocol, String, String, Boolean, Boolean) -> Unit,
    onConnect: (SavedRouterEntity) -> Unit,
    onDisconnect: () -> Unit,
    onDelete: (Long) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<SavedRouterEntity?>(null) }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text(tr(lang, "إضافة راوتر", "Add Router")) },
                modifier = Modifier.testTag("add_router_fab")
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 12.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ModeNoticeBanner(
                    text = tr(
                        lang,
                        "يتم تشفير كلمات المرور باستخدام Android Keystore (AES-256-GCM) ولا تُرسل أبداً إلى أي خادم خارجي. يُنصح باستخدام HTTPS (REST) أو API-SSL مع التحقق من الشهادة.",
                        "Passwords are encrypted locally with Android Keystore (AES-256-GCM) and never sent to external servers. Prefer REST HTTPS or API-SSL with strict TLS verification."
                    ),
                    color = StatusInfo,
                    icon = Icons.Outlined.Lock
                )
            }

            if (realState.isConnected && realState.capabilities != null) {
                val caps = realState.capabilities
                item {
                    WinBoxPanel(
                        title = tr(lang, "قدرات الجهاز المكتشفة", "Detected Router Capabilities"),
                        icon = Icons.Outlined.Verified,
                        trailing = {
                            TextButton(onClick = onDisconnect) {
                                Text(tr(lang, "قطع الاتصال", "Disconnect"), color = StatusError)
                            }
                        }
                    ) {
                        Text(
                            "${realState.deviceInfo?.identity} • ${realState.deviceInfo?.boardName} • v${caps.routerOsVersion}",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusFlagBadge("REST", if (caps.supportsRestApi) StatusRunning else StatusError)
                            StatusFlagBadge("WireGuard", if (caps.supportsWireGuard) StatusRunning else StatusError)
                            StatusFlagBadge("WiFiWave2", if (caps.supportsWifiWave2) StatusRunning else StatusDisabled)
                            StatusFlagBadge("L7", if (caps.supportsLayer7) StatusRunning else StatusWarning)
                        }
                    }
                }
            }

            if (realState.lastError != null) {
                item {
                    ModeNoticeBanner(
                        text = realState.lastError,
                        color = StatusError,
                        icon = Icons.Outlined.ErrorOutline
                    )
                }
            }

            if (savedRouters.isEmpty()) {
                item {
                    WinBoxPanel(title = tr(lang, "أجهزة MikroTik المحفوظة", "Saved MikroTik Routers"), icon = Icons.Outlined.Router) {
                        EmptyPlaceholder(
                            Icons.Outlined.Router,
                            tr(lang, "لا توجد أجهزة مضافة بعد", "No routers saved yet"),
                            tr(lang, "اضغط زر الإضافة لإدخال عنوان IP أو اسم المضيف وبروتوكول الاتصال", "Tap Add Router to configure host, port, protocol, and credentials")
                        )
                    }
                }
            } else {
                items(savedRouters, key = { it.id }) { router ->
                    val isThisActive = realState.activeRouter?.id == router.id && realState.isConnected
                    val isThisConnecting = realState.activeRouter?.id == router.id && realState.isConnecting
                    val proto = runCatching { RouterProtocol.valueOf(router.protocol) }.getOrDefault(RouterProtocol.REST_HTTPS)
                    WinBoxPanel(
                        title = router.name,
                        icon = Icons.Outlined.Router,
                        trailing = {
                            if (proto.isEncrypted) StatusFlagBadge("TLS", StatusRunning)
                            else StatusFlagBadge("PLAIN", StatusWarning)
                            IconButton(onClick = { deleteCandidate = router }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete router", tint = StatusError)
                            }
                        }
                    ) {
                        Text(
                            "${router.host}:${router.port}  •  ${proto.label}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp
                        )
                        Text(
                            "${tr(lang, "المستخدم", "User")}: ${router.username}  •  ${if (router.readOnlyMode) tr(lang, "قراءة فقط", "Read-Only") else tr(lang, "قراءة وكتابة", "Read/Write")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (router.lastDetectedVersion.isNotBlank()) {
                            Text(
                                "RouterOS ${router.lastDetectedVersion} (${router.lastBoardName})",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusInfo
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { if (isThisActive) onDisconnect() else onConnect(router) },
                            enabled = !isThisConnecting,
                            colors = if (isThisActive) ButtonDefaults.buttonColors(containerColor = StatusError) else ButtonDefaults.buttonColors(),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            if (isThisConnecting) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                Spacer(Modifier.width(8.dp))
                                Text(tr(lang, "جارٍ الاتصال...", "Connecting..."))
                            } else {
                                Text(if (isThisActive) tr(lang, "قطع الاتصال", "Disconnect") else tr(lang, "اتصال الآن", "Connect"))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddRouterDialog(
            lang = lang,
            onDismiss = { showAddDialog = false },
            onSave = { name, host, port, proto, user, pass, verifyTls, ro ->
                onSaveRouter(0, name, host, port, proto, user, pass, verifyTls, ro)
                showAddDialog = false
            }
        )
    }

    deleteCandidate?.let { target ->
        ConfirmActionDialog(
            title = tr(lang, "حذف الراوتر", "Delete Router"),
            message = tr(lang, "هل تريد حذف ملف الاتصال '${target.name}' وبيانات الدخول المشفرة؟", "Delete '${target.name}' and its encrypted credentials?"),
            confirmText = tr(lang, "حذف", "Delete"),
            cancelText = tr(lang, "إلغاء", "Cancel"),
            onConfirm = { onDelete(target.id); deleteCandidate = null },
            onDismiss = { deleteCandidate = null }
        )
    }
}

@Composable
private fun AddRouterDialog(
    lang: AppLanguage,
    onDismiss: () -> Unit,
    onSave: (String, String, Int, RouterProtocol, String, String, Boolean, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("192.168.88.1") }
    var protocol by remember { mutableStateOf(RouterProtocol.REST_HTTPS) }
    var portText by remember { mutableStateOf(protocol.defaultPort.toString()) }
    var username by remember { mutableStateOf("admin") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var readOnly by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(lang, "إضافة جهاز MikroTik جديد", "Add MikroTik Router")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text(tr(lang, "اسم الجهاز", "Display Name")) },
                    singleLine = true, modifier = Modifier.fillMaxWidth().testTag("router_name_input")
                )
                OutlinedTextField(
                    value = host, onValueChange = { host = it },
                    label = { Text(tr(lang, "عنوان IP أو Hostname", "Host / IP")) },
                    singleLine = true, modifier = Modifier.fillMaxWidth().testTag("router_host_input")
                )
                Text(tr(lang, "بروتوكول الاتصال", "Protocol"), style = MaterialTheme.typography.labelMedium)
                ScrollableFilterTabs(
                    tabs = RouterProtocol.entries.map { it.label },
                    selectedIndex = RouterProtocol.entries.indexOf(protocol),
                    onSelect = { idx ->
                        val next = RouterProtocol.entries[idx]
                        protocol = next
                        portText = next.defaultPort.toString()
                    }
                )
                if (!protocol.isEncrypted) {
                    Text(
                        tr(lang, "تحذير: هذا البروتوكول غير مشفر. استخدم REST HTTPS أو API-SSL إن أمكن.", "Warning: unencrypted protocol. Prefer REST HTTPS or API-SSL."),
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusWarning
                    )
                }
                OutlinedTextField(
                    value = portText, onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                    label = { Text(tr(lang, "المنفذ", "Port")) },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username, onValueChange = { username = it },
                    label = { Text(tr(lang, "اسم المستخدم", "Username")) },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text(tr(lang, "كلمة المرور", "Password")) },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, contentDescription = "Toggle password")
                        }
                    },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = readOnly, onCheckedChange = { readOnly = it })
                    Text(tr(lang, "وضع القراءة فقط (يمنع أي تعديل)", "Read-Only mode (blocks writes)"), style = MaterialTheme.typography.bodySmall)
                }
                if (error != null) {
                    Text(error!!, color = StatusError, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val port = portText.toIntOrNull() ?: -1
                    when {
                        name.isBlank() -> error = tr(lang, "الرجاء إدخال اسم الجهاز", "Display name required")
                        !ValidationUtils.isValidHost(host) -> error = tr(lang, "عنوان IP أو المضيف غير صالح", "Invalid host or IP")
                        !ValidationUtils.isValidPort(port) -> error = tr(lang, "المنفذ يجب أن يكون بين 1 و65535", "Port must be 1–65535")
                        username.isBlank() -> error = tr(lang, "اسم المستخدم مطلوب", "Username required")
                        else -> onSave(name, host, port, protocol, username, password, true, readOnly)
                    }
                },
                modifier = Modifier.testTag("save_router_button")
            ) {
                Text(tr(lang, "حفظ مشفر", "Save Encrypted"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr(lang, "إلغاء", "Cancel")) }
        }
    )
}
