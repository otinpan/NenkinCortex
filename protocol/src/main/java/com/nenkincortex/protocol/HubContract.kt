package com.nenkincortex.protocol

object HubContract {
    const val VERSION = 1
    const val PACKAGE = "com.nenkincortex"
    const val SERVICE = "com.nenkincortex.ipc.HubService"
    const val PERMISSION = "com.nenkincortex.permission.BIND_HUB"
    const val CONNECT = "connect"
    const val PING = "ping"
    const val OK = "OK"
    const val UNAVAILABLE = "HUB_UNAVAILABLE"
    const val DENIED = "PERMISSION_DENIED"
    const val VERSION_MISMATCH = "VERSION_MISMATCH"
    const val INVALID = "INVALID_ARGUMENT"
    const val TIMEOUT = "TIMEOUT"
    const val LIMITED = "RATE_LIMITED"
    const val INTERNAL = "INTERNAL"
}

