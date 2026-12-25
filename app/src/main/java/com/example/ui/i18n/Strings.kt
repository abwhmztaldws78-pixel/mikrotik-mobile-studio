package com.example.ui.i18n

import com.example.domain.model.AppLanguage

enum class NavSection(val titleAr: String, val titleEn: String, val groupAr: String, val groupEn: String) {
    DASHBOARD("لوحة المراقبة", "Dashboard", "الرئيسية", "Overview"),
    ROUTERS("أجهزة الراوتر", "Routers", "الرئيسية", "Overview"),
    INTERFACES("الواجهات", "Interfaces", "الشبكة", "Network"),
    BRIDGE("الجسور (Bridge)", "Bridge", "الشبكة", "Network"),
    IP("عناوين IP و DHCP", "IP & DHCP", "الشبكة", "Network"),
    FIREWALL("الجدار الناري", "Firewall", "الأمان والسرعات", "Security & QoS"),
    QUEUES("إدارة السرعات", "Queues", "الأمان والسرعات", "Security & QoS"),
    HOTSPOT("الهوت سبوت", "Hotspot", "المشتركون والكروت", "Hotspot & Vouchers"),
    VOUCHERS("مولد الكروت والطباعة", "Vouchers & Print", "المشتركون والكروت", "Hotspot & Vouchers"),
    PPP("اتصالات PPP / PPPoE", "PPP / PPPoE", "المشتركون والكروت", "Hotspot & Vouchers"),
    WIRELESS("الشبكة اللاسلكية", "Wireless / Wi-Fi", "الاتصال", "Connectivity"),
    VPN("شبكات VPN", "VPN Tunnels", "الاتصال", "Connectivity"),
    SYSTEM("النظام والسجلات", "System", "الإدارة والأدوات", "Admin & Tools"),
    TOOLS("أدوات التشخيص", "Diagnostic Tools", "الإدارة والأدوات", "Admin & Tools"),
    SETTINGS("الإعدادات والأدلة", "Settings & Guides", "الإدارة والأدوات", "Admin & Tools");

    fun title(lang: AppLanguage): String = if (lang == AppLanguage.AR) titleAr else titleEn
    fun group(lang: AppLanguage): String = if (lang == AppLanguage.AR) groupAr else groupEn
}

fun tr(lang: AppLanguage, ar: String, en: String): String = if (lang == AppLanguage.AR) ar else en
