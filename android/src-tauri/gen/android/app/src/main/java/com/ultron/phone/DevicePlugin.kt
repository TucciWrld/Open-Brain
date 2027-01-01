package com.ultron.phone

import android.Manifest
import android.app.Activity
import android.app.PowerManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.SpeechRecognizer
import app.tauri.PermissionState
import app.tauri.annotation.Command
import app.tauri.annotation.InvokeArg
import app.tauri.annotation.Permission
import app.tauri.annotation.PermissionCallback
import app.tauri.annotation.TauriPlugin
import app.tauri.plugin.Invoke
import app.tauri.plugin.JSObject
import app.tauri.plugin.Plugin
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject

@InvokeArg
class EnabledArgs {
    var enabled: Boolean = false
}

@InvokeArg
class AppArgs {
    var packageName: String = ""
}

@TauriPlugin(
    permissions = [
        Permission(strings = [Manifest.permission.RECORD_AUDIO], alias = "microphone"),
        Permission(strings = [Manifest.permission.POST_NOTIFICATIONS], alias = "notifications"),
    ]
)
class DevicePlugin(private val activity: Activity) : Plugin(activity) {
    private val prefs get() = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Command
    fun state(invoke: Invoke) {
        val roleManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) activity.getSystemService(RoleManager::class.java) else null
        val power = activity.getSystemService(Context.POWER_SERVICE) as PowerManager
        val state = JSObject().apply {
            put("overlayAllowed", canDrawOverlays())
            put("batteryExempt", Build.VERSION.SDK_INT < Build.VERSION_CODES.M || power.isIgnoringBatteryOptimizations(activity.packageName))
            put("bubbleRunning", BubbleService.running)
            put("assistantAvailable", roleManager?.isRoleAvailable(RoleManager.ROLE_ASSISTANT) == true)
            put("assistantHeld", roleManager?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true)
            put("wakeAvailable", onDeviceRecognitionAvailable())
            put("wakeEnabled", prefs.getBoolean(WAKE_ENABLED, false))
            put("wakeActive", WakeWordService.isListening)
        }
        invoke.resolve(state)
    }

    @Command
    fun apps(invoke: Invoke) {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.packageManager.queryIntentActivities(
                launcher,
                PackageManager.ResolveInfoFlags.of(0),
            )
        } else {
            @Suppress("DEPRECATION")
            activity.packageManager.queryIntentActivities(launcher, 0)
        }
        val apps = matches
            .filter { it.activityInfo.exported && it.activityInfo.enabled }
            .map { info ->
                val appInfo = info.activityInfo
                JSONObject()
                    .put("label", appInfo.loadLabel(activity.packageManager).toString())
                    .put("packageName", appInfo.packageName)
            }
            .distinctBy { it.getString("packageName") }
            .sortedBy { it.getString("label").lowercase() }
        invoke.resolve(JSObject().apply { put("apps", JSONArray(apps)) })
    }

    @Command
    fun launchApp(invoke: Invoke) {
        val packageName = invoke.parseArgs(AppArgs::class.java).packageName.trim()
        if (packageName.isBlank()) return invoke.reject("Choose an installed app to open.")
        val launch = activity.packageManager.getLaunchIntentForPackage(packageName)
            ?: return invoke.reject("That app is unavailable or does not have a launchable screen.")
        try {
            activity.startActivity(launch)
            invoke.resolve()
        } catch (e: Exception) {
            invoke.reject("Android could not open that app: ${e.message}")
        }
    }

    @Command
    fun openAppSettings(invoke: Invoke) {
        val packageName = invoke.parseArgs(AppArgs::class.java).packageName.trim()
        if (packageName.isBlank()) return invoke.reject("Choose an installed app first.")
        try {
            activity.packageManager.getApplicationInfo(packageName, 0)
            activity.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            )
            invoke.resolve()
        } catch (e: Exception) {
            invoke.reject("Android could not open that app's settings: ${e.message}")
        }
    }

    @Command
    fun requestOverlay(invoke: Invoke) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || canDrawOverlays()) return invoke.resolve()
        activity.startActivity(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${activity.packageName}"))
        )
        invoke.resolve()
    }

    @Command
    fun requestBatteryExemption(invoke: Invoke) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return invoke.resolve()
        val power = activity.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (power.isIgnoringBatteryOptimizations(activity.packageName)) return invoke.resolve()
        activity.startActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${activity.packageName}"))
        )
        invoke.resolve()
    }

    @Command
    fun requestAssistant(invoke: Invoke) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return invoke.reject("Android assistant selection is not available on this version.")
        val manager = activity.getSystemService(RoleManager::class.java)
        if (!manager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) return invoke.reject("This device does not expose an assistant role.")
        if (manager.isRoleHeld(RoleManager.ROLE_ASSISTANT)) return invoke.resolve()
        activity.startActivity(manager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT))
        invoke.resolve()
    }

    @Command
    fun setBubble(invoke: Invoke) {
        val enabled = invoke.parseArgs(EnabledArgs::class.java).enabled
        if (!enabled) {
            activity.stopService(Intent(activity, BubbleService::class.java))
            invoke.resolve()
            return
        }
        if (!canDrawOverlays()) return invoke.reject("Allow Brain to display over other apps first.")
        val service = Intent(activity, BubbleService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ContextCompat.startForegroundService(activity, service)
        else activity.startService(service)
        invoke.resolve()
    }

    @Command
    fun setWakeListening(invoke: Invoke) {
        val enabled = invoke.parseArgs(EnabledArgs::class.java).enabled
        if (!enabled) {
            prefs.edit().putBoolean(WAKE_ENABLED, false).apply()
            activity.stopService(Intent(activity, WakeWordService::class.java))
            invoke.resolve()
            return
        }
        if (!onDeviceRecognitionAvailable()) {
            return invoke.reject("This device needs Android 12+ and an on-device speech recognition service for private background wake.")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            getPermissionState("notifications") != PermissionState.GRANTED
        ) {
            requestPermissionForAlias("notifications", invoke, "wakeNotificationsAnswered")
            return
        }
        requestWakeMicrophone(invoke)
    }

    @PermissionCallback
    private fun wakeNotificationsAnswered(invoke: Invoke) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            getPermissionState("notifications") != PermissionState.GRANTED
        ) {
            invoke.reject("Notification permission is required to show the Hey Brain microphone status.")
            return
        }
        requestWakeMicrophone(invoke)
    }

    private fun requestWakeMicrophone(invoke: Invoke) {
        if (getPermissionState("microphone") != PermissionState.GRANTED) {
            requestPermissionForAlias("microphone", invoke, "wakeMicrophoneAnswered")
            return
        }
        startWake(invoke)
    }

    @PermissionCallback
    private fun wakeMicrophoneAnswered(invoke: Invoke) {
        if (getPermissionState("microphone") != PermissionState.GRANTED) {
            invoke.reject("Microphone permission is required for Hey Brain background wake.")
            return
        }
        if (!onDeviceRecognitionAvailable()) {
            invoke.reject("An on-device speech recognition service is unavailable.")
            return
        }
        startWake(invoke)
    }

    private fun startWake(invoke: Invoke) {
        prefs.edit().putBoolean(WAKE_ENABLED, true).apply()
        val service = Intent(activity, WakeWordService::class.java).setAction(WakeWordService.ACTION_PAUSE)
        try {
            ContextCompat.startForegroundService(activity, service)
            invoke.resolve()
        } catch (e: Exception) {
            prefs.edit().putBoolean(WAKE_ENABLED, false).apply()
            invoke.reject("Android could not start background wake: ${e.message}")
        }
    }

    @Command
    fun takeLaunchAction(invoke: Invoke) {
        val action = prefs.getString(PENDING_ACTION, "").orEmpty()
        val phrase = prefs.getString(PENDING_PHRASE, "").orEmpty()
        prefs.edit().remove(PENDING_ACTION).remove(PENDING_PHRASE).apply()
        invoke.resolve(JSObject().apply {
            put("action", action)
            put("phrase", phrase)
        })
    }

    private fun canDrawOverlays(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(activity)

    @Suppress("DEPRECATION")
    private fun onDeviceRecognitionAvailable(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(activity)

    companion object {
        const val PREFS = "brain_device"
        const val WAKE_ENABLED = "wake_enabled"
        const val PENDING_ACTION = "pending_action"
        const val PENDING_PHRASE = "pending_phrase"
    }
}
