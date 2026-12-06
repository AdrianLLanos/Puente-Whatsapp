package com.example.puente_whatsapp

import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.CallRedirectionService
import android.telecom.PhoneAccountHandle
import android.util.Log
import android.widget.Toast
import androidx.annotation.RequiresApi

/**
 * Intercepts outgoing calls on Android 10+ when this app holds ROLE_CALL_REDIRECTION.
 * Valid phone numbers get a foreground WhatsApp handoff and the cellular call is cancelled;
 * emergency numbers, USSD codes, or calls placed while paused pass through unmodified.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class WhatsAppCallRedirectionService : CallRedirectionService() {
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onPlaceCall(
        handle: Uri,
        initialPhoneAccount: PhoneAccountHandle,
        allowInteractiveResponse: Boolean
    ) {
        BridgeSessionState.recordPhoneEntry(FlowTest.CALL_REDIRECTION)
        if (!BridgePreferences.isBridgeEnabled(this) || handle.scheme != "tel") {
            placeCallUnmodified()
            return
        }

        val rawNumber = handle.schemeSpecificPart.orEmpty()
        val normalized = PhoneNumber.normalize(rawNumber)
        if (normalized == null) {
            placeCallUnmodified()
            return
        }

        try {
            WhatsAppBridge.requireInstalled(this, WhatsAppBridge.createIntent("+$normalized"))
        } catch (error: BridgeException) {
            if (isDebugBuild()) Log.w(LOG_TAG, "Call redirection fallback: ${error.code}")
            mainHandler.post {
                Toast.makeText(applicationContext, error.message, Toast.LENGTH_LONG).show()
            }
            placeCallUnmodified()
            return
        }

        val request = BridgeSessionState.beginRedirect("+$normalized", SOURCE_CALL_REDIRECTION)
        val notificationShown = RedirectNotification.show(this, request)
        try {
            // Launch while still bound to Telecom. Returning from startActivity is NOT an
            // acknowledgement: Android/MIUI may silently block it. Only the resumed activity
            // completes the request and removes the fallback notification.
            startActivity(WhatsAppHandoffActivity.intent(this, request.id))
        } catch (_: SecurityException) {
            BridgeSessionState.recordError("Permite abrir ventanas en segundo plano o toca la notificación.")
        } finally {
            cancelCall()
        }
        if (!notificationShown) {
            mainHandler.post {
                Toast.makeText(applicationContext,
                    "Si no se abre WhatsApp, abre Puente a WhatsApp y toca Reabrir. Activa las notificaciones y las ventanas en segundo plano.",
                    Toast.LENGTH_LONG).show()
            }
        }
        if (isDebugBuild()) Log.d(LOG_TAG, "Cellular call cancelled; WhatsApp handoff requested")
    }

    private fun isDebugBuild(): Boolean =
        (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    companion object {
        private const val LOG_TAG = "PuenteCallRedirect"
        private const val SOURCE_CALL_REDIRECTION = "CALL_REDIRECTION"
    }
}
