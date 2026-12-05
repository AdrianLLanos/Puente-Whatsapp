package com.example.puente_whatsapp

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

class BridgeException(val code: String, message: String) : Exception(message)

object WhatsAppBridge {
    fun createIntent(raw: String): Intent {
        val phone = PhoneNumber.normalize(raw) ?: throw BridgeException(
            "INVALID_NUMBER",
            "Usa un número con código de país (+591…). Para móviles bolivianos, bastan 8 dígitos que empiecen con 6 o 7."
        )
        val url = Uri.parse("https://api.whatsapp.com/send").buildUpon()
            .appendQueryParameter("phone", phone).build()
        return Intent(Intent.ACTION_VIEW, url)
            .setPackage("com.whatsapp")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

    fun requireInstalled(context: Context, target: Intent) {
        if (target.resolveActivity(context.packageManager) == null) {
            throw BridgeException("NOT_INSTALLED", "Instala WhatsApp normal para abrir el chat.")
        }
    }

    fun open(context: Context, raw: String): String {
        val target = createIntent(raw)
        requireInstalled(context, target)
        try {
            context.startActivity(target)
            return "+${target.data!!.getQueryParameter("phone")}"
        } catch (_: ActivityNotFoundException) {
            throw BridgeException("NOT_INSTALLED", "Instala WhatsApp normal para abrir el chat.")
        } catch (_: SecurityException) {
            throw BridgeException("OPEN_FAILED", "Android no permitió abrir WhatsApp.")
        }
    }
}
