package com.nenkincortex.network

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.view.View
import com.nenkincortex.BuildConfig
import com.nenkincortex.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ConnectionSettings(
    private val activity: Activity,
    saved: Bundle?,
    private val changed: () -> Unit,
    private val client: ServerClient = HttpServerClient(UrlConnectionTransport(), JsonHealthParser())
) {
    private val preferences = activity.getSharedPreferences("server_settings", Activity.MODE_PRIVATE)
    var address: String = preferences.getString("base_url", null) ?: if (BuildConfig.DEBUG) ServerAddress.EMULATOR else ""
        private set
    var selection = (saved?.getInt("connection.selection", 1) ?: 1).coerceIn(0, 2)
    private val initialState = saved?.getString("connection.state")
    private val session = ConnectionSession(HealthResult(
        ConnectionState.entries.firstOrNull { it.name == initialState } ?: ConnectionState.UNCHECKED,
        saved?.getInt("connection.http", 0)?.takeIf { it != 0 }
    ))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var destroyed = false

    fun message(): String {
        val text = when (session.result.state) {
            ConnectionState.UNCHECKED -> R.string.connection_unchecked
            ConnectionState.CHECKING -> R.string.connection_checking
            ConnectionState.CONNECTED -> R.string.connection_connected
            ConnectionState.OFFLINE -> R.string.connection_offline
            ConnectionState.TIMEOUT -> R.string.connection_timeout
            ConnectionState.HTTP_ERROR -> R.string.connection_http_error
            ConnectionState.INVALID_RESPONSE -> R.string.connection_invalid
            ConnectionState.INCOMPATIBLE -> R.string.connection_incompatible
            ConnectionState.CANCELED -> R.string.connection_canceled
        }
        val state = if (session.result.state == ConnectionState.HTTP_ERROR) activity.getString(text, session.result.httpStatus ?: 0) else activity.getString(text)
        return activity.getString(R.string.connection_summary, address.ifEmpty { activity.getString(R.string.connection_not_set) }, state)
    }

    fun editAddress() {
        val field = EditText(activity).apply {
            setTextColor(activity.getColor(R.color.terminal_green))
            highlightColor = android.graphics.Color.rgb(0, 64, 0)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            isSingleLine = true
            setText(address)
            setSelectAllOnFocus(true)
            filters = arrayOf(android.text.InputFilter.LengthFilter(2048))
        }
        val errorText = TextView(activity).apply {
            setTextColor(activity.getColor(R.color.terminal_green))
            textSize = 14f
            setText(R.string.connection_bad_url)
            visibility = View.GONE
        }
        val form = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(field)
            addView(errorText)
        }
        val dialog = AlertDialog.Builder(activity, R.style.Theme_NenkinCortex_Dialog)
            .setTitle(R.string.connection_edit)
            .setMessage(if (BuildConfig.DEBUG) R.string.connection_url_help_debug else R.string.connection_url_help_release)
            .setView(form)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val parsed = try { ServerAddress.parse(field.text.toString(), BuildConfig.DEBUG) } catch (_: IllegalArgumentException) {
                    errorText.visibility = View.VISIBLE
                    return@setOnClickListener
                }
                cancel()
                address = parsed.baseUrl
                preferences.edit().putString("base_url", address).apply()
                session.reset()
                changed()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    fun check() {
        if (job?.isActive == true) return
        val parsed = try { ServerAddress.parse(address, BuildConfig.DEBUG) } catch (_: IllegalArgumentException) {
            editAddress()
            return
        }
        val ticket = session.begin()
        changed()
        job = scope.launch {
            val result = client.check(parsed)
            activity.runOnUiThread {
                if (!destroyed && session.complete(ticket, result)) changed()
            }
        }
    }

    fun cancel() { job?.cancel(); job = null; session.cancel() }
    fun destroy() { destroyed = true; cancel(); scope.cancel() }
    fun save(out: Bundle) {
        out.putInt("connection.selection", selection)
        out.putString("connection.state", session.result.state.name)
        out.putInt("connection.http", session.result.httpStatus ?: 0)
    }
}
