package com.nenkincortex.ipc

/** Bounded callback ownership. Callers synchronize compound Android registration operations. */
class SessionBook<K>(private val totalLimit: Int = 32, private val uidLimit: Int = 4) {
    data class Session(val uid: Int, val generation: Long)
    private val entries = mutableMapOf<K, Session>()
    private var generation = 0L
    @Synchronized fun register(key: K, uid: Int): Session? {
        entries[key]?.let { return if (it.uid == uid) it else null }
        if (entries.size >= totalLimit || entries.values.count { it.uid == uid } >= uidLimit) return null
        return Session(uid, ++generation).also { entries[key] = it }
    }
    @Synchronized fun find(key: K, uid: Int): Session? = entries[key]?.takeIf { it.uid == uid }
    @Synchronized fun remove(key: K, uid: Int): Boolean =
        if (entries[key]?.uid == uid) { entries.remove(key); true } else false
    @Synchronized fun clear() = entries.clear()
    @Synchronized fun size(): Int = entries.size
}

object RequestPolicy {
    fun error(version: Int, id: Long, operation: String?, connected: Boolean): String? = when {
        version != 1 -> "VERSION_MISMATCH"
        id <= 0 || operation !in listOf("connect", "ping") -> "INVALID_ARGUMENT"
        operation == "ping" && !connected -> "HUB_UNAVAILABLE"
        else -> null
    }
}

