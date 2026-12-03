package com.nenkincortex.sdk

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.RemoteException
import com.nenkincortex.protocol.HubContract as C
import com.nenkincortex.protocol.IHubCallback
import com.nenkincortex.protocol.IHubService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

class AndroidHubTransport(context: Context) : HubTransport {
    private val context = context.applicationContext
    private val lock = Any()
    private var binding: Binding? = null
    private val ids = AtomicLong()

    private inner class Binding : ServiceConnection {
        val ready = CompletableDeferred<IHubService>()
        val pending = ConcurrentHashMap<Long, CompletableDeferred<HubReply>>()
        @Volatile var remote: IHubService? = null
        var registered = false
        var closed = false // Guarded by lock; Binder death and ServiceConnection can both notify.
        val death = IBinder.DeathRecipient { failed(this) }
        val callback = object : IHubCallback.Stub() {
            override fun onResult(id: Long, code: String?, json: String?) {
                val result = if (code == null || code.length > 64 || json == null || json.length > 4096)
                    HubReply(C.INTERNAL) else HubReply(code, json)
                pending.remove(id)?.complete(result)
            }
        }
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            synchronized(lock) {
                if (binding !== this) return
                try {
                    service.linkToDeath(death, 0)
                    remote = IHubService.Stub.asInterface(service)
                    ready.complete(remote!!)
                } catch (_: RemoteException) { failed(this) }
            }
        }
        override fun onServiceDisconnected(name: ComponentName) = failed(this)
        override fun onBindingDied(name: ComponentName) = failed(this)
        override fun onNullBinding(name: ComponentName) = failed(this)
    }

    private fun failed(old: Binding) {
        synchronized(lock) {
            if (old.closed) return
            old.closed = true
            if (binding === old) binding = null
            old.ready.completeExceptionally(HubException(C.UNAVAILABLE))
            old.pending.values.forEach { it.completeExceptionally(HubException(C.UNAVAILABLE)) }
            old.pending.clear()
            val remote = old.remote
            old.remote = null
            try { remote?.asBinder()?.unlinkToDeath(old.death, 0) }
            catch (_: NoSuchElementException) { /* Android already removed the death recipient. */ }
            if (old.registered) {
                old.registered = false
                try { context.unbindService(old) } catch (_: IllegalArgumentException) { /* No binding was established. */ }
            }
        }
    }

    private fun acquire(): Binding = synchronized(lock) {
        binding?.let { return it }
        try { context.packageManager.getApplicationInfo(C.PACKAGE, 0) }
        catch (_: PackageManager.NameNotFoundException) { throw HubException(C.UNAVAILABLE) }
        if (context.packageManager.checkSignatures(context.packageName, C.PACKAGE) != PackageManager.SIGNATURE_MATCH)
            throw HubException(C.DENIED)
        val next = Binding()
        binding = next
        try {
            val intent = Intent().setComponent(ComponentName(C.PACKAGE, C.SERVICE))
            // OS callbacks are delivered on the main thread; calls themselves run on IO.
            next.registered = true
            val accepted = context.bindService(intent, next, Context.BIND_AUTO_CREATE)
            // Android requires unbind even when bindService returns false.
            if (!accepted) {
                failed(next)
                throw HubException(C.UNAVAILABLE)
            }
        } catch (_: SecurityException) {
            failed(next)
            throw HubException(C.DENIED)
        }
        next
    }

    override suspend fun exchange(version: Int, operation: String): HubReply = withContext(Dispatchers.IO) {
        val current = acquire()
        val service = current.ready.await()
        val id = ids.incrementAndGet()
        val result = CompletableDeferred<HubReply>()
        synchronized(lock) {
            if (binding !== current) throw HubException(C.UNAVAILABLE)
            current.pending[id] = result
        }
        try {
            service.request(version, id, operation, current.callback)
            result.await()
        } catch (_: SecurityException) {
            throw HubException(C.DENIED)
        } catch (_: RemoteException) {
            throw HubException(C.UNAVAILABLE)
        } finally {
            current.pending.remove(id)
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        val old = synchronized(lock) { binding.also { binding = null } } ?: return@withContext
        try { old.remote?.disconnect(old.callback) }
        catch (_: RemoteException) { }
        catch (_: SecurityException) { }
        finally { failed(old) }
    }
}

