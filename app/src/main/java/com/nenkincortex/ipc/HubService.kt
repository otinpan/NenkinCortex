package com.nenkincortex.ipc

import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Binder
import android.os.IBinder
import android.os.Process
import android.os.RemoteCallbackList
import android.os.RemoteException
import com.nenkincortex.protocol.HubContract as C
import com.nenkincortex.protocol.IHubCallback
import com.nenkincortex.protocol.IHubService
import java.io.FileDescriptor
import java.io.PrintWriter
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.RejectedExecutionException

/** Bound-only service: no startService, foreground service, wake lock or restart loop. */
class HubService : Service() {
    private val lock = Any()
    private val sessions = SessionBook<IBinder>()
    private var destroyed = false
    private val worker = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, ArrayBlockingQueue<Runnable>(64))
    private val callbacks = object : RemoteCallbackList<IHubCallback>() {
        override fun onCallbackDied(callback: IHubCallback, cookie: Any?) {
            synchronized(lock) { sessions.remove(callback.asBinder(), cookie as Int) }
        }
    }

    private fun caller(): Int {
        val uid = Binder.getCallingUid()
        enforceCallingPermission(C.PERMISSION, "Hub permission required")
        if (packageManager.checkSignatures(uid, Process.myUid()) != PackageManager.SIGNATURE_MATCH)
            throw SecurityException("Hub signature required")
        return uid
    }

    private val binder = object : IHubService.Stub() {
        override fun request(version: Int, id: Long, operation: String?, callback: IHubCallback?) {
            val uid = caller() // Capture on Binder thread, never trust client-supplied identity.
            if (callback == null) return
            synchronized(lock) {
                if (destroyed) return
                val key = callback.asBinder()
                val existing = sessions.find(key, uid)
                val error = RequestPolicy.error(version, id, operation, existing != null)
                if (error != null) { reply(callback, id, error, "{}"); return }
                val session = if (operation == C.CONNECT) {
                    val entry = sessions.register(key, uid)
                    if (entry == null) { reply(callback, id, C.LIMITED, "{}"); return }
                    if (!callbacks.register(callback, uid)) {
                        sessions.remove(key, uid)
                        return
                    }
                    entry
                } else existing!!
                try {
                    worker.execute {
                        synchronized(lock) {
                            // A disconnected/dead/replaced callback must never receive an old reply.
                            if (destroyed || sessions.find(key, uid) != session) return@execute
                            val json = if (operation == C.CONNECT)
                                """{"protocolVersion":1,"capabilities":["ping"]}"""
                            else """{"pong":true,"callerUid":$uid}"""
                            reply(callback, id, C.OK, json)
                        }
                    }
                } catch (_: RejectedExecutionException) {
                    if (operation == C.CONNECT && existing == null) {
                        sessions.remove(key, uid)
                        callbacks.unregister(callback)
                    }
                    reply(callback, id, C.LIMITED, "{}")
                }
            }
        }
        override fun disconnect(callback: IHubCallback?) {
            val uid = caller()
            if (callback == null) return
            synchronized(lock) {
                if (sessions.remove(callback.asBinder(), uid)) callbacks.unregister(callback)
            }
        }
    }

    private fun reply(callback: IHubCallback, id: Long, code: String, json: String) {
        try { callback.onResult(id, code, json) }
        catch (_: RemoteException) { /* RemoteCallbackList removes dead clients. */ }
    }
    override fun onBind(intent: Intent): IBinder = binder
    override fun onDestroy() {
        synchronized(lock) {
            destroyed = true
            callbacks.kill()
            sessions.clear()
        }
        worker.shutdownNow()
        super.onDestroy()
    }
    override fun dump(fd: FileDescriptor, writer: PrintWriter, args: Array<out String>?) {
        // Diagnostic counts only; no user payload or identities.
        writer.println("protocolVersion=1 callbacks=" + sessions.size())
    }
}

