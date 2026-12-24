package io.github.mehulkumars.wearablefreedom.ui

import android.content.ComponentName
import android.content.Intent
import android.os.Build

/** Some makers keep apps from starting by themselves until the owner allows it, each in a place of its own. */
object Autostart {
    private val places = when (Build.MANUFACTURER.lowercase()) {
        "xiaomi", "redmi", "poco" -> listOf(
            "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
        )

        "oppo", "realme", "oneplus" -> listOf(
            "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
            "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
            "com.oplus.safecenter" to "com.oplus.safecenter.permission.startup.StartupAppListActivity",
            "com.oneplus.security" to "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
        )

        "vivo", "iqoo" -> listOf(
            "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
        )

        "huawei", "honor" -> listOf(
            "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        )

        else -> emptyList()
    }

    val exists get() = places.isNotEmpty()

    /** Pages that may exist on this phone, most likely first. */
    fun pages() = places.map { (app, page) -> Intent().setComponent(ComponentName(app, page)) }
}
