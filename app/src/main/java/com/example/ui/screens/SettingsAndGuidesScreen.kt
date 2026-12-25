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
import com.example.data.db.OperationLogEntity
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppThemeMode
import com.example.ui.components.*
import com.example.ui.i18n.tr
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsAndGuidesScreen(
    lang: AppLanguage,
    themeMode: AppThemeMode,
    operationLogs: List<OperationLogEntity>,
    onToggleLanguage: () -> Unit,
    onToggleTheme: () -> Unit,
    onClearLogs: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Spacer(Modifier.height(8.dp))
        ScrollableFilterTabs(
            listOf(
                tr(lang, "الإعدادات", "Settings"),
                tr(lang, "سجل العمليات", "Audit Log"),
                tr(lang, "دليل الاستخدام", "User Guide"),
                tr(lang, "دليل الراوتر الحقيقي", "Real Router Guide"),
                tr(lang, "تقرير الميزات", "Status Report")
            ),
            tab
        ) { tab = it }
        Spacer(Modifier.height(10.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
            when (tab) {
                0 -> {
                    item {
                        WinBoxPanel(title = tr(lang, "المظهر واللغة", "Appearance & Language"), icon = Icons.Outlined.Palette) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text(tr(lang, "اللغة والاتجاه", "Language & Direction"), fontWeight = FontWeight.SemiBold)
                                    Text(if (lang == AppLanguage.AR) "العربية (RTL)" else "English (LTR)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                FilledTonalButton(onClick = onToggleLanguage, modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_language_btn")) {
                                    Text(if (lang == AppLanguage.AR) "English" else "العربية")
                                }
                            }
                            HorizontalDivider(Modifier.padding(vertical = 10.dp))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text(tr(lang, "السمة", "Theme"), fontWeight = FontWeight.SemiBold)
                                    Text(if (themeMode == AppThemeMode.DARK) tr(lang, "داكن (WinBox Dark)", "WinBox Dark") else tr(lang, "فاتح (Light)", "Light Mode"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                FilledTonalButton(onClick = onToggleTheme, modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_theme_btn")) {
                                    Icon(if (themeMode == AppThemeMode.DARK) Icons.Outlined.LightMode else Icons.Outlined.DarkMode, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(tr(lang, "تبديل", "Toggle"))
                                }
                            }
                        }
                    }
                    item {
                        WinBoxPanel(title = tr(lang, "إخلاء مسؤولية واستقلالية التطبيق", "Independent Software Notice"), icon = Icons.Outlined.Info) {
                            Text(
                                tr(
                                    lang,
                                    "تطبيق MikroTik Mobile Studio هو أداة مستقلة لإدارة الشبكات ومحاكاة تجربة RouterOS، وليس تطبيقاً رسمياً أو معتمداً من شركة MikroTik. المحاكاة الداخلية لا تنفذ نواة RouterOS الأصلية.",
                                    "MikroTik Mobile Studio is an independent network management and simulation tool. It is NOT official or endorsed by MikroTik, and the Virtual Router does not run proprietary RouterOS firmware."
                                ),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                1 -> {
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = onClearLogs) { Text(tr(lang, "مسح السجل", "Clear Logs"), color = StatusError) }
                        }
                    }
                    if (operationLogs.isEmpty()) item { EmptyPlaceholder(Icons.Outlined.History, tr(lang, "لا توجد عمليات مسجلة", "No operation logs yet")) }
                    items(operationLogs, key = { it.id }) { log ->
                        val c = when (log.status) { "ERROR" -> StatusError; "WARN" -> StatusWarning; else -> StatusRunning }
                        WinBoxPanel(title = "${log.category} • ${log.action}", icon = Icons.Outlined.History, trailing = {
                            StatusFlagBadge(log.mode, StatusInfo)
                            Spacer(Modifier.width(4.dp))
                            StatusFlagBadge(log.status, c)
                        }) {
                            Text("${fmt.format(Date(log.timestamp))}  ${log.details}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                2 -> item {
                    WinBoxPanel(title = tr(lang, "دليل الاستخدام السريع", "Quick User Guide"), icon = Icons.Outlined.MenuBook) {
                        Text(
                            tr(
                                lang,
                                "1) الوضع الافتراضي (Virtual Router):\nابدأ باستكشاف لوحة المراقبة، الواجهات، الجسور، IP وDHCP، الجدار الناري، والهوت سبوت دون الحاجة لراوتر حقيقي. كل عملية مرتبطة منطقياً ببقية الأقسام (مثل: تعطيل واجهة يفصل جلسات الهوت سبوت المرتبطة، وتسجيل دخول مستخدم ينشئ Dynamic Queue تلقائياً).\n\n2) توليد وطباعة الكروت:\nمن قسم (مولد الكروت والطباعة) اختر قالباً أو خصّص الإعدادات وولّد 10 حتى 1000+ كرت فريد. يمكنك تصدير CSV أو Excel أو طباعة PDF متعدد الصفحات مع QR Code.\n\n3) الحفظ والاستعادة:\nتُحفظ الإعدادات والكروت وسجلات العمليات والراوترات المشفرة محلياً في قاعدة بيانات Room.",
                                "1) Virtual Router Mode:\nExplore Dashboard, Interfaces, Bridge, IP/DHCP, Firewall, Queues, Hotspot, PPP, Wi-Fi, and VPN without hardware. Actions stay interconnected (disabling an interface drops bound sessions; Hotspot login creates a Dynamic Simple Queue).\n\n2) Voucher Generator & Print:\nGenerate 10–1000+ unique vouchers with SecureRandom, export UTF-8 CSV / Excel (.xls), or print multi-page A4 PDF cards with real offline QR codes.\n\n3) Local Persistence:\nAll snapshots, batches, vouchers, templates, and Android Keystore encrypted router profiles persist in Room."
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                3 -> item {
                    WinBoxPanel(title = tr(lang, "دليل الاتصال براوتر MikroTik حقيقي", "Real RouterOS Connection Guide"), icon = Icons.Outlined.Router) {
                        Text(
                            tr(
                                lang,
                                "• لـ REST API (مُوصى به - RouterOS v7.1+):\n/ip service set www-ssl disabled=no certificate=YOUR_VALID_CERT port=443\n\n• لـ API-SSL (مشفّر):\n/ip service set api-ssl disabled=no certificate=YOUR_VALID_CERT port=8729\n\n• إنشاء مستخدم بصلاحيات محددة:\n/user add name=mobile_admin group=full password=STRONG_PASS\n\n• أمان الاتصال:\nيتحقق التطبيق من شهادات TLS بشكل صارم افتراضياً ولا يعطّل التحقق، ولا يخزن كلمات المرور كنص مكشوف، ولا يرسلها لخوادم خارجية. عند فشل الاتصال يظهر السبب الحقيقي مباشرة.",
                                "• REST API over HTTPS (Recommended, RouterOS v7.1+):\n/ip service set www-ssl disabled=no certificate=YOUR_VALID_CERT port=443\n\n• API-SSL (TLS binary protocol):\n/ip service set api-ssl disabled=no certificate=YOUR_VALID_CERT port=8729\n\n• Least-privilege account:\n/user add name=mobile_admin group=full password=STRONG_PASS\n\n• Security:\nStrict system TLS certificate validation is enforced by default. Passwords are encrypted with Android Keystore AES-256-GCM and never logged."
                            ),
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                4 -> item {
                    WinBoxPanel(title = tr(lang, "تقرير حالة التنفيذ", "Implementation Status Report"), icon = Icons.Outlined.FactCheck) {
                        Text(
                            tr(
                                lang,
                                "✅ مكتمل:\n• واجهة WinBox محمولة داكنة وفاتحة + دعم عربي RTL وإنجليزي LTR.\n• قاعدة بيانات Room + تشفير Android Keystore AES-256-GCM.\n• محرك محاكاة مترابط (Interfaces, Bridge, IP, DHCP, Firewall, NAT, Mangle, Raw, Queues, Hotspot, PPP, Wi-Fi, VPN, System, Tools).\n• توليد كروت آمن بدون تكرار + QR حقيقي + تصدير CSV وExcel وPDF للطباعة.\n• عميل اتصال حقيقي عبر MikroTik REST API (HTTPS/HTTP) وبروتوكول API/API-SSL مع اكتشاف إصدار RouterOS.\n\n⚠️ حدود واقعية موثقة:\n• في الوضع الحقيقي، العمليات الفردية المدعومة مباشرة تشمل: الاتصال واكتشاف الإصدار، الموارد، الواجهات (قراءة وتفعيل/تعطيل)، عناوين IP، Hotspot (قراءة، إضافة مستخدمين، فصل نشطين)، Firewall Filter/NAT (قراءة)، Simple Queues، Logs، Ping، وإعادة التشغيل.\n• تحرير Bridge/PPP/VPN/Wireless الحقيقي وإجراء Torch/Packet Sniffer الكامل متوفر حالياً في المحاكاة الافتراضية ويمكن توسيعه في تحديثات لاحقة.",
                                "✅ Completed:\n• Mobile WinBox Dark/Light UI with live Arabic (RTL) & English (LTR) switching.\n• Room persistence + Android Keystore AES-256-GCM credential encryption.\n• Interconnected Virtual Router engine across Interfaces, Bridge, IP/DHCP, Firewall, Queues, Hotspot, PPP, Wi-Fi, VPN, System, and Tools.\n• Voucher generator (SecureRandom, uniqueness check), offline scannable QR, CSV/Excel/multi-page A4 PDF export & Android Print.\n• Real RouterOS REST API (HTTPS/HTTP) and native binary API/API-SSL clients with strict TLS verification and version capability detection.\n\n⚠️ Documented Scope Limits:\n• Real Router mode currently executes live reads/writes for Info/Capabilities, Interfaces, IP Addresses, Hotspot Users/Profiles/Active & duplicate-safe voucher sync, Firewall Filter/NAT, Simple Queues, Logs, Ping, and Reboot.\n• Live editing for Bridge/PPP/VPN/Wireless and Packet Sniffer currently run in the Virtual Router sandbox."
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}
