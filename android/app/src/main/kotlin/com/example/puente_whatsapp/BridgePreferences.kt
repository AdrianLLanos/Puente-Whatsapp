package com.example.puente_whatsapp

import android.content.Context

/** Persists user bridge toggles only; phone numbers remain strictly in memory. */
object BridgePreferences {
    private const val PREFS_NAME = "puente_whatsapp_prefs"
    private const val KEY_BRIDGE_ENABLED = "bridge_enabled"
    private const val KEY_AUTO_OPEN_DIAL = "auto_open_dial"

    fun isBridgeEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BRIDGE_ENABLED, true)

    fun setBridgeEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BRIDGE_ENABLED, enabled).apply()
        BridgeTileService.requestRefresh(context)
        BridgeSessionState.notifyStatusChanged()
    }

    fun isAutoOpenDial(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_OPEN_DIAL, true)

    fun setAutoOpenDial(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_OPEN_DIAL, enabled).apply()
        BridgeSessionState.notifyStatusChanged()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}

/** Keeps only the latest bridged number in process memory for optional UI display. */
object BridgeSessionState {
    val redirects = PendingRedirectStore()
    val flowTest = FlowTest()

    fun recordPhoneEntry(route: String) {
        flowTest.recordEntry(route)
        notifyStatusChanged()
    }

    var lastError: String? = null
        private set

    @Volatile
    var lastNumber: String? = null
        private set

    @Volatile
    var lastSource: String? = null
        private set

    @Volatile
    private var statusListener: (() -> Unit)? = null

    fun recordRedirect(formattedNumber: String, source: String) {
        lastNumber = formattedNumber
        lastSource = source
        lastError = null
        notifyStatusChanged()
    }

    fun beginRedirect(formattedNumber: String, source: String): PendingRedirect {
        val request = redirects.begin(formattedNumber, source)
        lastNumber = formattedNumber
        lastSource = source
        lastError = null
        notifyStatusChanged()
        return request
    }

    fun recordError(message: String) {
        lastError = message
        notifyStatusChanged()
    }

    fun setStatusListener(listener: (() -> Unit)?) {
        statusListener = listener
    }

    fun notifyStatusChanged() {
        statusListener?.invoke()
    }
}
