package com.nenkincortex.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class ServerClientTest {
    private val address = ServerAddress.parse(ServerAddress.EMULATOR, true)
    private fun client(
        reply: HttpReply = HttpReply(200, "application/json", "mock"),
        payload: HealthPayload = HealthPayload("ok", "v1")
    ) = HttpServerClient(HealthTransport { reply }, HealthParser { payload })

    @Test fun healthyReplyIsConnected() = runBlocking {
        assertEquals(ConnectionState.CONNECTED, client().check(address).state)
    }
    @Test fun requestRunsOffCallerThreadAndUsesHealthPath() = runBlocking {
        val caller = Thread.currentThread()
        val server = HttpServerClient(HealthTransport {
            assertNotSame(caller, Thread.currentThread())
            assertEquals("http://10.0.2.2:8080/health", it)
            HttpReply(200, "application/json; charset=utf-8", "mock")
        }, HealthParser { HealthPayload("ok", "v1") })
        assertEquals(ConnectionState.CONNECTED, server.check(address).state)
    }
    @Test fun httpErrorsAreNotSuccessAndBodyIsNotParsed() = runBlocking {
        for (status in listOf(204, 301, 401, 404, 500, 503)) {
            val server = HttpServerClient(HealthTransport { HttpReply(status, "application/json", "secret") }, HealthParser { error("must not parse") })
            assertEquals(HealthResult(ConnectionState.HTTP_ERROR, status), server.check(address))
        }
    }
    @Test fun wrongContentTypeIsRejected() = runBlocking {
        for (type in listOf(null, "text/html", "application/jsonp")) {
            assertEquals(ConnectionState.INVALID_RESPONSE, client(HttpReply(200, type, "mock")).check(address).state)
        }
    }
    @Test fun invalidJsonIsReported() = runBlocking {
        val server = HttpServerClient(HealthTransport { HttpReply(200, "application/json", "broken") }, HealthParser { throw IllegalArgumentException() })
        assertEquals(ConnectionState.INVALID_RESPONSE, server.check(address).state)
    }
    @Test fun wrongStatusIsNotHealthy() = runBlocking {
        assertEquals(ConnectionState.INVALID_RESPONSE, client(payload = HealthPayload("error", "v1")).check(address).state)
    }
    @Test fun incompatibleVersionIsExplicit() = runBlocking {
        assertEquals(ConnectionState.INCOMPATIBLE, client(payload = HealthPayload("ok", "v2")).check(address).state)
    }
    @Test fun timeoutIsDistinctFromOffline() = runBlocking {
        val parser = HealthParser { error("must not parse") }
        assertEquals(ConnectionState.TIMEOUT, HttpServerClient(HealthTransport { throw SocketTimeoutException() }, parser).check(address).state)
        assertEquals(ConnectionState.OFFLINE, HttpServerClient(HealthTransport { throw IOException() }, parser).check(address).state)
    }
    @Test fun cancellationPropagates() = runBlocking {
        val server = HttpServerClient(HealthTransport { throw CancellationException() }, HealthParser { error("must not parse") })
        try { server.check(address); fail("Expected cancellation") } catch (_: CancellationException) { }
    }
    @Test fun stoppedServerCanRecoverOnManualRetry() = runBlocking {
        var calls = 0
        val server = HttpServerClient(HealthTransport {
            if (++calls == 1) throw IOException()
            HttpReply(200, "application/json", "mock")
        }, HealthParser { HealthPayload("ok", "v1") })
        assertEquals(ConnectionState.OFFLINE, server.check(address).state)
        assertEquals(1, calls)
        assertEquals(ConnectionState.CONNECTED, server.check(address).state)
        assertEquals(2, calls)
    }
}
