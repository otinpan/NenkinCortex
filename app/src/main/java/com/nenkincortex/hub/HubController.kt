package com.nenkincortex.hub

enum class InputAction { NEXT, PREVIOUS, SELECT, BACK }
enum class HubScreen { HOME, APPS, ASSISTANT, NOTIFICATIONS, SETTINGS }

data class HubState(val screen: HubScreen = HubScreen.HOME, val homeSelection: Int = 0) {
    companion object {
        fun restore(screen: String?, selection: Int): HubState = HubState(
            HubScreen.entries.firstOrNull { it.name == screen } ?: HubScreen.HOME,
            selection.coerceIn(0, 3)
        )
    }
}

/** Android-independent navigation. Child screens currently have only a Back action. */
class HubController(initial: HubState = HubState()) {
    var state = HubState.restore(initial.screen.name, initial.homeSelection)
        private set

    fun dispatch(action: InputAction): Boolean {
        if (state.screen != HubScreen.HOME) {
            if (action == InputAction.BACK || action == InputAction.SELECT) state = state.copy(screen = HubScreen.HOME)
            return false
        }
        when (action) {
            InputAction.NEXT -> state = state.copy(homeSelection = (state.homeSelection + 1) % 4)
            InputAction.PREVIOUS -> state = state.copy(homeSelection = (state.homeSelection + 3) % 4)
            InputAction.SELECT -> state = state.copy(screen = destinations[state.homeSelection])
            InputAction.BACK -> return true
        }
        return false
    }

    companion object {
        val destinations = listOf(HubScreen.APPS, HubScreen.ASSISTANT, HubScreen.NOTIFICATIONS, HubScreen.SETTINGS)
    }
}

interface TriggerProvider {
    fun start(listener: (InputAction) -> Unit)
    fun stop()
}

/** Deterministic input source for tests; never starts sensors or external work. */
class MockTrigger : TriggerProvider {
    private var listener: ((InputAction) -> Unit)? = null
    override fun start(listener: (InputAction) -> Unit) { this.listener = listener }
    override fun stop() { listener = null }
    fun emit(action: InputAction) { listener?.invoke(action) }
}
