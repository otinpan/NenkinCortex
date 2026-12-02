package com.nenkincortex

import android.app.Activity
import android.os.Bundle
import android.os.Build
import android.util.Log
import android.view.KeyEvent
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.nenkincortex.hub.HubController
import com.nenkincortex.hub.HubScreen
import com.nenkincortex.hub.HubState
import com.nenkincortex.hub.InputAction
import com.nenkincortex.hub.KeyEventTrigger

class MainActivity : Activity() {
    private lateinit var controller: HubController
    private val input = KeyEventTrigger()
    private lateinit var choices: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        controller = HubController(HubState.restore(
            savedInstanceState?.getString("hub.screen"),
            savedInstanceState?.getInt("hub.selection") ?: 0
        ))
        window.setDecorFitsSystemWindows(false)
        // R references resources under src/main/res.
        setContentView(R.layout.activity_main)
        choices = findViewById(R.id.choices)
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT
            ) { navigate(InputAction.BACK) }
        }
        render()
        Log.i("NenkinCortex", "created screen=${controller.state.screen} selection=${controller.state.homeSelection}")
    }

    override fun onResume() {
        super.onResume()
        input.start(::navigate)
    }

    override fun onPause() {
        input.stop()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) input.reset()
        else window.insetsController?.apply {
            hide(WindowInsets.Type.systemBars())
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean = input.handle(event) || super.dispatchKeyEvent(event)

    @Deprecated("Legacy system back callback; supports the API 31/32 target device")
    override fun onBackPressed() = navigate(InputAction.BACK)

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("hub.screen", controller.state.screen.name)
        outState.putInt("hub.selection", controller.state.homeSelection)
        super.onSaveInstanceState(outState)
    }

    private fun navigate(action: InputAction) {
        if (controller.dispatch(action)) finish() else render()
    }

    private fun render() {
        val state = controller.state
        val title = when (state.screen) {
            HubScreen.HOME -> R.string.home
            HubScreen.APPS -> R.string.apps
            HubScreen.ASSISTANT -> R.string.assistant
            HubScreen.NOTIFICATIONS -> R.string.notifications
            HubScreen.SETTINGS -> R.string.settings
        }
        val message = when (state.screen) {
            HubScreen.HOME -> R.string.home_message
            HubScreen.APPS -> R.string.apps_message
            HubScreen.ASSISTANT -> R.string.assistant_message
            HubScreen.NOTIFICATIONS -> R.string.notifications_message
            HubScreen.SETTINGS -> R.string.settings_message
        }
        findViewById<TextView>(R.id.screen_title).setText(title)
        findViewById<TextView>(R.id.screen_message).setText(message)
        choices.removeAllViews()
        val labels = if (state.screen == HubScreen.HOME) {
            listOf(R.string.apps, R.string.assistant, R.string.notifications, R.string.settings)
        } else listOf(R.string.return_home)
        labels.forEachIndexed { index, label ->
            val button = layoutInflater.inflate(R.layout.hub_choice, choices, false) as Button
            val selected = state.screen != HubScreen.HOME || index == state.homeSelection
            button.text = getString(if (selected) R.string.selected_choice else R.string.normal_choice, getString(label))
            button.isSelected = selected
            button.setOnClickListener {
                if (controller.state.screen == HubScreen.HOME) {
                    while (controller.state.homeSelection != index) controller.dispatch(InputAction.NEXT)
                }
                navigate(InputAction.SELECT)
            }
            choices.addView(button)
            if (selected) button.post {
                if (button.isAttachedToWindow) {
                    button.requestFocus()
                    button.requestRectangleOnScreen(android.graphics.Rect(0, 0, button.width, button.height))
                }
            }
        }
        Log.d("NenkinCortex", "screen=${state.screen} selection=${state.homeSelection}")
    }
}
