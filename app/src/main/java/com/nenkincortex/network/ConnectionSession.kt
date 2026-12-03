package com.nenkincortex.network

/** Main-thread-owned state. Generation numbers prevent late results overwriting newer settings. */
class ConnectionSession(initial: HealthResult = HealthResult(ConnectionState.UNCHECKED)) {
    var result = if (initial.state == ConnectionState.CHECKING) HealthResult(ConnectionState.CANCELED) else initial
        private set
    private var generation = 0L
    fun begin(): Long { generation++; result = HealthResult(ConnectionState.CHECKING); return generation }
    fun complete(ticket: Long, value: HealthResult): Boolean {
        if (ticket != generation || result.state != ConnectionState.CHECKING) return false
        result = value
        return true
    }
    fun cancel() {
        generation++
        if (result.state == ConnectionState.CHECKING) result = HealthResult(ConnectionState.CANCELED)
    }
    fun reset() { generation++; result = HealthResult(ConnectionState.UNCHECKED) }
}
