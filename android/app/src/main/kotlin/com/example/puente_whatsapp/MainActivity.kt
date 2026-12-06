package com.example.puente_whatsapp

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

/** Receives public telephone intents and configures CallRedirectionService without placing cellular calls. */
class MainActivity : FlutterActivity() {
    private var channel: MethodChannel? = null
    private var latestPayload: Map<String, Any?>? = null
    private var nextEventId: Long = 0L
    private var pendingDirectPayload: Map<String, Any?>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        receivePhoneIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receivePhoneIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        BridgeSessionState.setStatusListener {
            runOnUiThread { pushBridgeStatus() }
        }
        pushBridgeStatus()
    }

    override fun onPostResume() {
        super.onPostResume()
        // Cold launches and singleTop intents both reach this point. Request WhatsApp
        // only after this activity is visible, and consume before launching to avoid retries.
        val payload = pendingDirectPayload ?: return
        pendingDirectPayload = null
        if (!BridgePreferences.isAutoOpenDial(this)) {
            deliverPhonePayload(payload)
            return
        }
        try {
            val formatted = WhatsAppBridge.open(this, payload["number"] as String)
            BridgeSessionState.recordRedirect(formatted, payload["action"] as String)
            finish()
        } catch (error: BridgeException) {
            BridgeSessionState.recordError(error.message ?: "No se pudo abrir WhatsApp.")
            deliverPhonePayload(payload + ("error" to error.message))
        }
    }

    override fun onPause() {
        BridgeSessionState.setStatusListener(null)
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_ROLE_CALL_REDIRECTION) {
            pushBridgeStatus()
        }
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        channel = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL).also { methodChannel ->
            methodChannel.setMethodCallHandler { call, result ->
                when (call.method) {
                    "getInitialPhoneIntent" -> {
                        val payload = latestPayload
                        latestPayload = null
                        result.success(payload)
                    }
                    "getBridgeStatus" -> result.success(buildBridgeStatus())
                    "startFlowTest" -> {
                        BridgeSessionState.flowTest.start()
                        result.success(buildBridgeStatus())
                    }
                    "setBridgeEnabled" -> {
                        val enabled = call.argument<Boolean>("enabled") ?: true
                        BridgePreferences.setBridgeEnabled(this, enabled)
                        result.success(buildBridgeStatus())
                    }
                    "setAutoOpenDial" -> {
                        val enabled = call.argument<Boolean>("enabled") ?: true
                        BridgePreferences.setAutoOpenDial(this, enabled)
                        result.success(buildBridgeStatus())
                    }
                    "requestCallRedirectionRole" -> result.success(launchRoleRequest())
                    "openDefaultAppsSettings" -> {
                        openDefaultSettings()
                        result.success(null)
                    }
                    "openBackgroundLaunchSettings" -> {
                        try {
                            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.fromParts("package", packageName, null)))
                        } catch (_: android.content.ActivityNotFoundException) {
                            openAppDetails()
                        }
                        result.success(null)
                    }
                    "openAppDetails" -> {
                        openAppDetails()
                        result.success(null)
                    }
                    "enableNotifications" -> {
                        if (Build.VERSION.SDK_INT >= 33 &&
                            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                            android.content.pm.PackageManager.PERMISSION_GRANTED
                        ) {
                            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
                        } else if (Build.VERSION.SDK_INT >= 26) {
                            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                        } else {
                            openAppDetails()
                        }
                        result.success(null)
                    }
                    "openWhatsApp" -> {
                        val number = call.argument<String>("number")
                        try {
                            val formatted = WhatsAppBridge.open(this, number.orEmpty())
                            BridgeSessionState.redirects.pending?.takeIf { it.number == formatted }?.let {
                                BridgeSessionState.redirects.complete(it.id)
                                RedirectNotification.clear(this)
                            }
                            BridgeSessionState.recordRedirect(formatted, "MANUAL")
                            result.success(formatted)
                        } catch (error: BridgeException) {
                            result.error(error.code, error.message, null)
                        }
                    }
                    else -> result.notImplemented()
                }
            }
        }
    }

    private fun receivePhoneIntent(source: Intent?) {
        // A newer intent must never open the number from a previous pending request.
        pendingDirectPayload = null
        latestPayload = null
        val uri = source?.data ?: return
        val action = source.action ?: return
        if (action !in setOf(Intent.ACTION_DIAL, Intent.ACTION_VIEW) || uri.scheme != "tel") return

        // The raw number only exists in memory.
        val rawNumber = uri.schemeSpecificPart.orEmpty()
        if (rawNumber.isBlank() || rawNumber.length > MAX_PHONE_URI_LENGTH || uri.fragment != null) return

        BridgeSessionState.recordPhoneEntry(FlowTest.DIRECT_LINK)

        nextEventId += 1L
        if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            Log.d(LOG_TAG, "tel intent: action=$action, eventId=$nextEventId")
        }

        val payload = mapOf(
            "eventId" to nextEventId,
            "number" to rawNumber,
            "action" to action,
            "error" to null
        )
        if (BridgePreferences.isAutoOpenDial(this)) {
            pendingDirectPayload = payload
        } else {
            deliverPhonePayload(payload)
        }
    }

    private fun deliverPhonePayload(payload: Map<String, Any?>) {
        latestPayload = payload
        channel?.invokeMethod("phoneIntentReceived", payload)
    }

    private fun buildBridgeStatus(): Map<String, Any?> {
        var roleAvailable = false
        var roleHeld = false
        val roleSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

        if (roleSupported) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager != null) {
                roleAvailable = roleManager.isRoleAvailable(RoleManager.ROLE_CALL_REDIRECTION)
                roleHeld = roleManager.isRoleHeld(RoleManager.ROLE_CALL_REDIRECTION)
            }
        }

        return mapOf(
            "bridgeEnabled" to BridgePreferences.isBridgeEnabled(this),
            "autoOpenDial" to BridgePreferences.isAutoOpenDial(this),
            "roleSupported" to roleSupported,
            "roleAvailable" to roleAvailable,
            "roleHeld" to roleHeld,
            "overlayAllowed" to Settings.canDrawOverlays(this),
            "notificationsEnabled" to RedirectNotification.isEnabled(this),
            "isXiaomi" to listOf(Build.MANUFACTURER, Build.BRAND).any {
                it.lowercase() in setOf("xiaomi", "redmi", "poco")
            },
            "handoffPending" to (BridgeSessionState.redirects.pending != null),
            "lastError" to BridgeSessionState.lastError,
            "lastNumber" to BridgeSessionState.lastNumber,
            "lastSource" to BridgeSessionState.lastSource,
            "flowTestRoute" to BridgeSessionState.flowTest.route
        )
    }

    private fun pushBridgeStatus() {
        channel?.invokeMethod("bridgeStatusChanged", buildBridgeStatus())
    }

    private fun launchRoleRequest(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val roleManager = getSystemService(RoleManager::class.java) ?: return false
        if (!roleManager.isRoleAvailable(RoleManager.ROLE_CALL_REDIRECTION)) return false
        if (roleManager.isRoleHeld(RoleManager.ROLE_CALL_REDIRECTION)) return true

        val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_REDIRECTION)
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQUEST_ROLE_CALL_REDIRECTION)
        return true
    }

    private fun openDefaultSettings() {
        val primary = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        val fallback = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        )
        try {
            startActivity(primary)
        } catch (_: Throwable) {
            startActivity(fallback)
        }
    }

    private fun openAppDetails() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)))
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_NOTIFICATIONS) pushBridgeStatus()
    }

    companion object {
        private const val CHANNEL = "com.example.puente_whatsapp/phone_intents"
        private const val MAX_PHONE_URI_LENGTH = 256
        private const val LOG_TAG = "PuenteWhatsApp"
        private const val REQUEST_ROLE_CALL_REDIRECTION = 4012
        private const val REQUEST_NOTIFICATIONS = 4013
    }
}
