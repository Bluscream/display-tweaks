package io.github.bluscream.devicetweaks.apps

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/** The apps as a table for other devices. An app that was uninstalled meanwhile only has what the list knew. */
fun appTable(apps: List<InstalledApp>, info: (String) -> AppInfo?): JSONArray = JSONArray(
    apps.map { app ->
        JSONObject().put("name", app.label).put("package", app.packageName).put("kind", app.kind.name.lowercase())
            .put("frozen", app.frozen).put("offline", app.offline).apply {
                info(app.packageName)?.let {
                    put("version", it.version).put("versionCode", it.versionCode)
                    put("installed", "${Instant.ofEpochMilli(it.installed)}").put("updated", "${Instant.ofEpochMilli(it.updated)}")
                    put("installer", it.installer ?: JSONObject.NULL).put("bytes", it.apkBytes)
                    put("targetSdk", it.targetSdk).put("minSdk", it.minSdk).put("uid", it.uid)
                }
            }
    },
)
