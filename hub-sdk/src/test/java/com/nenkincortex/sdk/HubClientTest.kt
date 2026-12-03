package com.nenkincortex.sdk

import com.nenkincortex.protocol.HubContract as C
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class HubClientTest {
    private class Mock : HubTransport {
        val operations = mutableListOf<String>()
        var closed = 0
        var handler: suspend (Int, String) -> HubReply = { _, _ -> HubReply(C.OK) }
        override suspend fun exchange(version: Int, operation: String): HubReply {
            operations += operation
            return handler(version, operation)
        }
        override suspend fun disconnect() { closed++ }
    }
    @Test fun writerHandshakesBeforePing() = runBlocking {
        val t = Mock()
        assertEquals(C.OK, HubClient(t).ping().code)
        assertEquals(listOf("connect", "ping"), t.operations)
    }
    @Test fun readerUsesSameContractWithIndependentConnection() = runBlocking {
        val writer = Mock()
        val reader = Mock()
        HubClient(writer).ping()
        HubClient(reader).ping()
        assertEquals(writer.operations, reader.operations)
        HubClient(writer).disconnect()
        assertEquals(0, reader.closed)
    }
    @Test fun deniedDoesNotAttemptPing() = runBlocking {
        val t = Mock().apply { handler = { _, _ -> throw HubException(C.DENIED) } }
        assertEquals(C.DENIED, HubClient(t).ping().code)
        assertEquals(listOf("connect"), t.operations)
        assertEquals(1, t.closed)
    }
    @Test fun unavailableIsExplicitAndNextRequestCanRecover() = runBlocking {
        val t = Mock().apply { handler = { _, _ -> throw HubException(C.UNAVAILABLE) } }
        val client = HubClient(t)
        assertEquals(C.UNAVAILABLE, client.ping().code)
        assertEquals(1, t.operations.size) // no automatic retries
        t.handler = { _, _ -> HubReply(C.OK) }
        assertEquals(C.OK, client.ping().code)
    }
    @Test fun mismatchPreservesCodeAndVersion() = runBlocking {
        val t = Mock().apply { handler = { version, _ ->
            assertEquals(999, version)
            HubReply(C.VERSION_MISMATCH)
        } }
        assertEquals(C.VERSION_MISMATCH, HubClient(t).connect(999).code)
        assertEquals(1, t.closed)
    }
    @Test fun deadlineReleasesConnection() = runBlocking {
        val t = Mock().apply { handler = { _, _ -> awaitCancellation() } }
        assertEquals(C.TIMEOUT, HubClient(t, 30).ping().code)
        assertEquals(1, t.closed)
    }
    @Test fun cancellationIsPropagatedAndReleasesConnection() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val t = Mock().apply { handler = { _, _ -> started.complete(Unit); awaitCancellation() } }
        val job = launch { HubClient(t).ping(); fail("cancellation was swallowed") }
        started.await()
        job.cancelAndJoin()
        assertEquals(1, t.closed)
    }
    @Test fun remoteLossDuringPingReturnsUnavailable() = runBlocking {
        val t = Mock().apply { handler = { _, op ->
            if (op == "ping") throw HubException(C.UNAVAILABLE)
            HubReply(C.OK)
        } }
        assertEquals(C.UNAVAILABLE, HubClient(t).ping().code)
        assertEquals(1, t.closed)
    }
    @Test fun disconnectAndRebindPerformsFreshHandshake() = runBlocking {
        val t = Mock()
        val client = HubClient(t)
        client.ping()
        client.disconnect()
        client.ping()
        assertEquals(listOf("connect", "ping", "connect", "ping"), t.operations)
        assertEquals(1, t.closed)
    }
    @Test fun concurrentCallsDoNotInterleaveHandshakes() = runBlocking {
        val t = Mock().apply { handler = { _, _ -> delay(5); HubReply(C.OK) } }
        val client = HubClient(t)
        listOf(async { client.ping() }, async { client.ping() }).awaitAll()
        assertEquals(listOf("connect", "ping", "connect", "ping"), t.operations)
    }
    @Test fun rateLimitIsNotReportedAsSuccess() = runBlocking {
        val t = Mock().apply { handler = { _, _ -> HubReply(C.LIMITED) } }
        assertEquals(C.LIMITED, HubClient(t).ping().code)
        assertEquals(listOf("connect"), t.operations)
    }
}

