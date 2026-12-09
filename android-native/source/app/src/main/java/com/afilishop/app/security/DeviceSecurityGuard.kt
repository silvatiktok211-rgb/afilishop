package com.afilishop.app.security

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Debug
import android.provider.Settings
import java.io.File

/** Local signals are defense in depth, not proof of device integrity. */
internal object DeviceSecurityGuard {
    private val suspiciousPackages = setOf(
        "com.topjohnwu.magisk",
        "me.weishu.kernelsu",
        "me.bmax.apatch",
        "eu.chainfire.supersu",
        "de.robv.android.xposed.installer",
        "org.lsposed.manager",
        "io.github.lsposed.manager",
        "com.saurik.substrate",
        "com.chelpus.lackypatch",
        "com.dimonvideo.luckypatcher",
        "com.forpda.lp",
    )
    private val rootArtifacts = listOf(
        "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su",
        "/system/app/Superuser.apk", "/data/adb/magisk", "/data/adb/ksu", "/data/adb/ap",
        "/system/framework/XposedBridge.jar",
    )

    @Suppress("DEPRECATION")
    fun blockedReason(context: Context): String? {
        if (Debug.isDebuggerConnected() || Debug.waitingForDebugger()) {
            return "Desconecte a ferramenta de depuração para usar o AfiliShop."
        }
        val resolver = context.contentResolver
        // Modern Android can mask these settings for third-party apps.
        val development = runCatching {
            Settings.Global.getInt(resolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0 ||
                Settings.Global.getInt(resolver, Settings.Global.ADB_ENABLED, 0) != 0
        }.getOrDefault(false)
        if (development) return "Desative as opções do desenvolvedor e a depuração para continuar."
        val root = Build.TAGS.orEmpty().contains("test-keys") ||
            rootArtifacts.any { path -> runCatching { File(path).exists() }.getOrDefault(false) }
        if (root) return "O AfiliShop não funciona em dispositivos com sinais de root ou sistema modificado."
        val tools = suspiciousPackages.any { name ->
            try {
                context.packageManager.getPackageInfo(name, 0)
                true
            } catch (_: PackageManager.NameNotFoundException) { false }
            catch (_: SecurityException) { false }
        }
        if (tools) return "Foi identificada uma ferramenta de modificação do sistema ou de aplicativos. Remova-a para continuar."
        // Detect loaded hooking frameworks without invoking them.
        val hooked = Thread.currentThread().stackTrace.any {
            it.className.startsWith("de.robv.android.xposed.") ||
                it.className.startsWith("org.lsposed.") || it.className.startsWith("com.saurik.substrate.")
        }
        if (hooked) return "Foi detectada uma alteração no ambiente de execução do AfiliShop."
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val vpn = runCatching {
            manager?.getNetworkCapabilities(manager.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }.getOrDefault(false)
        val proxy = runCatching { manager?.defaultProxy != null }.getOrDefault(false)
        if (vpn || proxy) return "Desative a VPN ou o proxy de rede para acessar o AfiliShop."
        return null
    }
}
