package io.github.bluscream.devicetweaks.remote

import android.content.Context
import android.os.Build
import android.provider.Settings

data class DeviceDescription(val name: String, val maker: String, val model: String, val appVersion: String)

fun describeDevice(context: Context): DeviceDescription {
    val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    val name = Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME) ?: Build.MODEL
    return DeviceDescription(name, Build.MANUFACTURER, Build.MODEL, version)
}
