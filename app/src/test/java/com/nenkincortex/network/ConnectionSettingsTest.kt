package com.nenkincortex.network

import org.junit.Assert.*
import org.junit.Test

class ConnectionSettingsTest {
    @Test fun debugEmulatorAndReleaseHttpsAreAccepted() {
        assertEquals("http://10.0.2.2:8080", ServerAddress.parse(" http://10.0.2.2:8080/ ", true).baseUrl)
        assertEquals("https://server.example/health", ServerAddress.parse("https://server.example", false).healthUrl)
    }
    @Test fun releaseRejectsAllHttp() {
        for (host in listOf("10.0.2.2", "127.0.0.1", "localhost")) reject("http://$host:8080", false)
    }
    @Test fun debugRejectsHttpOutsideDevelopmentHosts() {
        reject("http://example.com", true)
        reject("http://192.168.1.1", true)
    }
    @Test fun invalidUrlsCannotBeSaved() {
        for (value in listOf("", "file:///etc/passwd", "https://", "https://user:token@example.com", "https://example.com/path", "https://example.com?q=secret", "https://example.com#fragment", "https://example.com:0", "https://example.com:65536", "https://example.com:", "https://exa mple.com")) reject(value, true)
    }
    private fun reject(value: String, debug: Boolean) {
        try { ServerAddress.parse(value, debug); fail("Accepted invalid address") } catch (_: IllegalArgumentException) { }
    }
    @Test fun lateResultAfterCancelIsIgnored() {
        val session = ConnectionSession()
        val ticket = session.begin()
        session.cancel()
        assertFalse(session.complete(ticket, HealthResult(ConnectionState.CONNECTED)))
        assertEquals(ConnectionState.CANCELED, session.result.state)
    }
    @Test fun oldAddressCannotOverwriteNewAddressResult() {
        val session = ConnectionSession()
        val old = session.begin()
        session.reset()
        val next = session.begin()
        assertFalse(session.complete(old, HealthResult(ConnectionState.CONNECTED)))
        assertTrue(session.complete(next, HealthResult(ConnectionState.OFFLINE)))
        assertEquals(ConnectionState.OFFLINE, session.result.state)
    }
    @Test fun restoringCheckingDoesNotPretendRequestIsStillRunning() {
        assertEquals(ConnectionState.CANCELED, ConnectionSession(HealthResult(ConnectionState.CHECKING)).result.state)
    }
    @Test fun resetClearsPreviousHealthAndDuplicateCompletionIsIgnored() {
        val session = ConnectionSession()
        val ticket = session.begin()
        assertTrue(session.complete(ticket, HealthResult(ConnectionState.CONNECTED)))
        assertFalse(session.complete(ticket, HealthResult(ConnectionState.OFFLINE)))
        session.reset()
        assertEquals(ConnectionState.UNCHECKED, session.result.state)
    }
}
