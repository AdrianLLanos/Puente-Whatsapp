package com.example.puente_whatsapp

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** A notification tap grants a foreground handoff even when automatic launch is blocked. */
object RedirectNotification {
    private const val CHANNEL = "whatsapp_handoff"
    private const val ID = 4020

    fun isEnabled(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < 26 ||
            manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun show(context: Context, request: PendingRedirect): Boolean {
        if (!isEnabled(context)) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(
                CHANNEL, "Continuar en WhatsApp", NotificationManager.IMPORTANCE_DEFAULT
            ))
        }
        // Each request has a different data URI, so an older tap cannot open a newer client.
        val pendingIntent = PendingIntent.getActivity(
            context, 0, WhatsAppHandoffActivity.intent(context, request.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, CHANNEL)
            else @Suppress("DEPRECATION") Notification.Builder(context)
        val notification = builder
            .setSmallIcon(R.drawable.ic_chat_notification)
            .setContentTitle("Continuar en WhatsApp")
            .setContentText("Llamada cancelada. Si no se abrió el chat, toca aquí.")
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setCategory(Notification.CATEGORY_REMINDER)
            .build()
        return try {
            manager.notify(ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun clear(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(ID)
    }
}
