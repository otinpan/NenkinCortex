package com.nenkincortex.sdk

import com.nenkincortex.protocol.HubContract as C
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

data class HubReply(val code: String, val json: String = "{}")
class HubException(val code: String) : Exception(code)
interface HubTransport {
    suspend fun exchange(version: Int, operation: String): HubReply
    suspend fun disconnect()
}

/** Serialized, bounded requests. Reconnect/handshake on the next explicit operation after failure. */
class HubClient(private val transport: HubTransport, private val timeoutMs: Long = 3000) {
    private val mutex = Mutex()
    suspend fun connect(version: Int = C.VERSION): HubReply = perform(version, false)
    suspend fun ping(): HubReply = perform(C.VERSION, true)

    private suspend fun perform(version: Int, ping: Boolean): HubReply = mutex.withLock {
        try {
            withTimeout(timeoutMs) {
                val connected = transport.exchange(version, C.CONNECT)
                if (connected.code != C.OK || !ping) connected
                else transport.exchange(version, C.PING)
            }.also {
                if (it.code != C.OK) withContext(NonCancellable) { transport.disconnect() }
            }
        } catch (_: TimeoutCancellationException) {
            withContext(NonCancellable) { transport.disconnect() }
            HubReply(C.TIMEOUT)
        } catch (e: CancellationException) {
            withContext(NonCancellable) { transport.disconnect() }
            throw e
        } catch (e: HubException) {
            withContext(NonCancellable) { transport.disconnect() }
            HubReply(e.code)
        }
    }
    suspend fun disconnect() = mutex.withLock { transport.disconnect() }
}

