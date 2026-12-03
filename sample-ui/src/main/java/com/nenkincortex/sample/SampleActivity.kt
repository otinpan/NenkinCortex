package com.nenkincortex.sample

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.widget.Button
import android.widget.TextView
import com.nenkincortex.sdk.AndroidHubTransport
import com.nenkincortex.sdk.HubClient
import com.nenkincortex.sdk.HubReply
import com.nenkincortex.protocol.HubContract
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Shared UI code packaged into three independent APKs/UIDs. No shared memory claims. */
class SampleActivity : Activity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var client: HubClient
    private lateinit var status: TextView
    private var busy = false
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(R.layout.activity_sample)
        client = HubClient(AndroidHubTransport(this))
        status = findViewById(R.id.status)
        findViewById<TextView>(R.id.title).text = applicationInfo.loadLabel(packageManager)
        status.text = "未接続"
        findViewById<Button>(R.id.ping).setOnClickListener {
            if (packageName.endsWith(".unauthorized")) probePermission() else run { client.ping() }
        }
        findViewById<Button>(R.id.version).setOnClickListener { run { client.connect(999) } }
        findViewById<Button>(R.id.disconnect).setOnClickListener { run {
            client.disconnect()
            HubReply("DISCONNECTED")
        } }
        findViewById<Button>(R.id.local).setOnClickListener {
            val prefs = getPreferences(MODE_PRIVATE)
            prefs.edit().putInt("count", prefs.getInt("count", 0) + 1).apply()
            local()
        }
        local()
    }
    private fun probePermission() {
        // Intentionally bypass SDK prechecks to test Android's signature permission boundary.
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) { }
            override fun onServiceDisconnected(name: ComponentName) { }
        }
        status.text = try {
            val accepted = bindService(Intent().setComponent(ComponentName(HubContract.PACKAGE, HubContract.SERVICE)), connection, BIND_AUTO_CREATE)
            if (accepted) "異常：未許可APKが接続できました" else "Hubを利用できません。"
        } catch (_: SecurityException) { "接続が許可されていません。" }
        finally { try { unbindService(connection) } catch (_: IllegalArgumentException) { } }
    }
    private fun local() {
        findViewById<TextView>(R.id.local_status).text =
            "端末内カウンター：" + getPreferences(MODE_PRIVATE).getInt("count", 0) + "\nHubへの共有保存は行いません。"
    }
    private fun run(action: suspend () -> HubReply) {
        if (busy) return
        busy = true
        status.text = "確認中"
        scope.launch {
            try {
                val reply = action()
                val message = when (reply.code) {
                    "OK" -> "接続成功（ping）\n" + reply.json
                    "DISCONNECTED" -> "切断しました"
                    "HUB_UNAVAILABLE" -> "Hubを利用できません。\n端末内機能は利用できます。"
                    "PERMISSION_DENIED" -> "接続が許可されていません。"
                    "VERSION_MISMATCH" -> "Hubのバージョンが非対応です。"
                    "TIMEOUT" -> "応答がありません。再確認できます。"
                    else -> "接続エラー：" + reply.code
                }
                runOnUiThread { if (!isDestroyed) status.text = message }
            } finally { runOnUiThread { busy = false } }
        }
    }
    override fun onDestroy() {
        scope.cancel()
        // Release only this Activity's binding. No always-running component is created.
        CoroutineScope(Dispatchers.IO).launch { client.disconnect() }
        super.onDestroy()
    }
}

