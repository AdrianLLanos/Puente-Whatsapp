package com.example.puente_whatsapp

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.TextView

/** Opens WhatsApp only after Android has actually resumed a visible activity. */
class WhatsAppHandoffActivity : Activity() {
    private var handled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handled = savedInstanceState?.getBoolean("handled") ?: false
        setContentView(TextView(this).apply {
            text = savedInstanceState?.getString("message") ?: "Abriendo WhatsApp…"
            setPadding(32, 48, 32, 32)
            id = android.R.id.text1
        })
    }

    override fun onPostResume() {
        super.onPostResume()
        if (handled) return
        handled = true
        val request = BridgeSessionState.redirects.find(intent.data?.lastPathSegment)
        if (request == null) {
            showError("Este intento ya no está disponible. Vuelve al pedido y toca Llamar otra vez.")
            return
        }
        try {
            val formatted = WhatsAppBridge.open(this, request.number)
            BridgeSessionState.redirects.complete(request.id)
            BridgeSessionState.recordRedirect(formatted, request.source)
            RedirectNotification.clear(this)
            finish()
        } catch (error: BridgeException) {
            val message = error.message ?: "No se pudo abrir WhatsApp."
            BridgeSessionState.recordError(message)
            showError(message)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("handled", handled)
        outState.putString("message", findViewById<TextView>(android.R.id.text1).text.toString())
        super.onSaveInstanceState(outState)
    }

    private fun showError(message: String) {
        findViewById<TextView>(android.R.id.text1).text = message
    }

    companion object {
        fun intent(context: Context, requestId: String): Intent =
            Intent(context, WhatsAppHandoffActivity::class.java)
                .setData(Uri.Builder().scheme("puente").authority("handoff").appendPath(requestId).build())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_HISTORY)
    }
}
