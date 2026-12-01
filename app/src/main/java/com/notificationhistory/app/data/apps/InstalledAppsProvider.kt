package com.notificationhistory.app.data.apps

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.notificationhistory.app.domain.model.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InstalledAppsProvider(private val context: Context) {

    suspend fun loadInstalledApps(extraPackages: Set<String> = emptySet()): List<InstalledAppInfo> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val selfPackage = context.packageName
            val installed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }

            val byPackage = LinkedHashMap<String, InstalledAppInfo>()
            for (info in installed) {
                if (info.packageName == selfPackage) continue
                val label = runCatching { pm.getApplicationLabel(info).toString() }
                    .getOrDefault(info.packageName)
                    .ifBlank { info.packageName }
                val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                byPackage[info.packageName] = InstalledAppInfo(
                    packageName = info.packageName,
                    appName = label,
                    isSystemApp = isSystem
                )
            }

            for (pkg in extraPackages) {
                if (pkg != selfPackage && pkg !in byPackage) {
                    byPackage[pkg] = InstalledAppInfo(
                        packageName = pkg,
                        appName = pkg,
                        isSystemApp = false
                    )
                }
            }

            byPackage.values.sortedWith(
                compareBy<InstalledAppInfo> { it.isSystemApp }
                    .thenBy { it.appName.lowercase() }
            )
        }
}
