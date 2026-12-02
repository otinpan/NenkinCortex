package com.nenkincortex.hub

/** Emit on a matching, uncanceled UP only; ignore duplicate DOWN/UP and repeats. */
class KeyPressGate {
    private val pressed = mutableMapOf<Pair<Int, Int>, InputAction>()
    fun down(device: Int, key: Int, action: InputAction, repeat: Int) {
        if (repeat == 0) pressed.putIfAbsent(device to key, action)
    }
    fun up(device: Int, key: Int, canceled: Boolean): InputAction? {
        val action = pressed.remove(device to key)
        return if (canceled) null else action
    }
    fun reset() = pressed.clear()
}
