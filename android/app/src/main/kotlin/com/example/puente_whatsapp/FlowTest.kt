package com.example.puente_whatsapp

/** An opt-in, process-local observation. Never attributes a request to a particular app. */
class FlowTest {
    var route: String? = null
        private set

    fun start() { route = WAITING }

    fun recordEntry(entry: String) {
        if (route != null && entry in setOf(DIRECT_LINK, CALL_REDIRECTION)) route = entry
    }

    companion object {
        const val WAITING = "WAITING"
        const val DIRECT_LINK = "DIRECT_LINK"
        const val CALL_REDIRECTION = "CALL_REDIRECTION"
    }
}
