package com.nenkincortex.ipc

import org.junit.Assert.*
import org.junit.Test

class SessionBookTest {
    @Test fun callbackBelongsToAuthenticatedUid() {
        val book = SessionBook<String>()
        val session = book.register("callback", 101)
        assertNotNull(session)
        assertEquals(session, book.find("callback", 101))
        assertNull(book.find("callback", 102))
        assertNull(book.register("callback", 102))
        assertFalse(book.remove("callback", 102))
    }
    @Test fun reconnectReusesExistingSessionWithoutGrowth() {
        val book = SessionBook<String>()
        assertEquals(book.register("a", 1), book.register("a", 1))
        assertEquals(1, book.size())
    }
    @Test fun deathOrDisconnectInvalidatesPendingGeneration() {
        val book = SessionBook<String>()
        val old = book.register("a", 1)
        assertTrue(book.remove("a", 1))
        assertNull(book.find("a", 1))
        assertNotEquals(old, book.register("a", 1))
    }
    @Test fun perUidLimitDoesNotBlockOtherUid() {
        val book = SessionBook<String>(4, 1)
        assertNotNull(book.register("a", 1))
        assertNull(book.register("b", 1))
        assertNotNull(book.register("b", 2))
    }
    @Test fun globalLimitAndCleanupAreBounded() {
        val book = SessionBook<String>(1, 1)
        book.register("a", 1)
        assertNull(book.register("b", 2))
        book.clear()
        assertEquals(0, book.size())
        assertNotNull(book.register("b", 2))
    }
    @Test fun invalidVersionAndArgumentsAreRejected() {
        assertEquals("VERSION_MISMATCH", RequestPolicy.error(2, 1, "connect", false))
        assertEquals("INVALID_ARGUMENT", RequestPolicy.error(1, 0, "connect", false))
        assertEquals("INVALID_ARGUMENT", RequestPolicy.error(1, 1, "memory.save", true))
        assertEquals("INVALID_ARGUMENT", RequestPolicy.error(1, 1, null, true))
    }
    @Test fun pingRequiresHandshake() {
        assertEquals("HUB_UNAVAILABLE", RequestPolicy.error(1, 1, "ping", false))
        assertNull(RequestPolicy.error(1, 1, "connect", false))
        assertNull(RequestPolicy.error(1, 2, "ping", true))
    }
}

