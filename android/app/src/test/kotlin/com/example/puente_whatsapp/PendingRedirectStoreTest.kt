package com.example.puente_whatsapp

import org.junit.Assert.*
import org.junit.Test

class PendingRedirectStoreTest {
    @Test fun aLaunchRequestRemainsPendingUntilTheForegroundHandoffCompletes() {
        val store = PendingRedirectStore()
        val request = store.begin("+59170000000", "CALL_REDIRECTION")
        assertEquals(request, store.find(request.id))
        assertFalse(store.complete("unknown"))
        assertEquals(request, store.pending)
        assertTrue(store.complete(request.id))
        assertNull(store.pending)
        assertFalse(store.complete(request.id))
    }

    @Test fun anOldNotificationCannotOpenOrCompleteANewerClient() {
        val store = PendingRedirectStore()
        val old = store.begin("+59170000000", "CALL_REDIRECTION")
        val latest = store.begin("+59160000000", "CALL_REDIRECTION")
        assertNotEquals(old.id, latest.id)
        assertNull(store.find(old.id))
        assertFalse(store.complete(old.id))
        assertEquals(latest, store.find(latest.id))
    }

    @Test fun aNotificationAfterProcessDeathDoesNotRecoverAPhoneNumber() {
        val old = PendingRedirectStore().begin("+59170000000", "CALL_REDIRECTION")
        assertNull(PendingRedirectStore().find(old.id))
        assertNull(PendingRedirectStore().find(null))
    }
}
