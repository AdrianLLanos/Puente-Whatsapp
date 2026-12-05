package com.example.puente_whatsapp

import java.util.UUID

data class PendingRedirect(val id: String, val number: String, val source: String)

/** Only the latest handoff lives in memory; notification intents contain an opaque ID. */
class PendingRedirectStore {
    var pending: PendingRedirect? = null
        private set

    fun begin(number: String, source: String): PendingRedirect =
        PendingRedirect(UUID.randomUUID().toString(), number, source).also { pending = it }

    fun find(id: String?): PendingRedirect? = pending?.takeIf { it.id == id }

    fun complete(id: String): Boolean {
        if (find(id) == null) return false
        pending = null
        return true
    }
}
