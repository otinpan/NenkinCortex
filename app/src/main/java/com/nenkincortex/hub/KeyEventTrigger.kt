package com.nenkincortex.hub

import android.view.KeyEvent

class KeyEventTrigger : TriggerProvider {
    private val gate = KeyPressGate()
    private var listener: ((InputAction) -> Unit)? = null
    override fun start(listener: (InputAction) -> Unit) { this.listener = listener }
    override fun stop() { listener = null; reset() }
    fun reset() = gate.reset()
    fun handle(event: KeyEvent): Boolean {
        val target = listener ?: return false
        val action = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT -> InputAction.NEXT
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT -> InputAction.PREVIOUS
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> InputAction.SELECT
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> InputAction.BACK
            else -> return false
        }
        when (event.action) {
            KeyEvent.ACTION_DOWN -> gate.down(event.deviceId, event.keyCode, action, event.repeatCount)
            KeyEvent.ACTION_UP -> gate.up(event.deviceId, event.keyCode, event.isCanceled)?.let(target)
        }
        return true
    }
}
