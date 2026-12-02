package com.nenkincortex.hub

import org.junit.Assert.*
import org.junit.Test

class HubControllerTest {
    @Test fun mockVisitsEveryScreenAndReturnsToSelection() {
        val hub = HubController()
        val trigger = MockTrigger()
        trigger.start { hub.dispatch(it) }
        HubController.destinations.forEachIndexed { index, screen ->
            trigger.emit(InputAction.SELECT)
            assertEquals(screen, hub.state.screen)
            trigger.emit(InputAction.BACK)
            assertEquals(HubState(HubScreen.HOME, index), hub.state)
            trigger.emit(InputAction.NEXT)
        }
        assertEquals(HubState(), hub.state)
    }
    @Test fun selectionWrapsInBothDirections() {
        val hub = HubController()
        hub.dispatch(InputAction.PREVIOUS)
        assertEquals(3, hub.state.homeSelection)
        hub.dispatch(InputAction.NEXT)
        assertEquals(0, hub.state.homeSelection)
    }
    @Test fun rootBackRequestsExit() { assertTrue(HubController().dispatch(InputAction.BACK)) }
    @Test fun childSelectReturnsHomeAndArrowsStayInChild() {
        val hub = HubController(HubState(HubScreen.SETTINGS, 3))
        hub.dispatch(InputAction.NEXT)
        hub.dispatch(InputAction.PREVIOUS)
        assertEquals(HubScreen.SETTINGS, hub.state.screen)
        assertFalse(hub.dispatch(InputAction.SELECT))
        assertEquals(HubState(HubScreen.HOME, 3), hub.state)
    }
    @Test fun restorationPreservesEveryScreenAndSelection() {
        HubScreen.entries.forEach { screen ->
            for (selection in 0..3) {
                val restored = HubController(HubState.restore(screen.name, selection))
                assertEquals(HubState(screen, selection), restored.state)
            }
        }
    }
    @Test fun invalidRestoredValuesAreSafe() {
        assertEquals(HubState(), HubState.restore("UNKNOWN", -7))
        assertEquals(HubState(HubScreen.HOME, 3), HubState.restore(null, 99))
    }
    @Test fun stoppedMockCannotNavigateAndRestartDoesNotDuplicate() {
        var count = 0
        val trigger = MockTrigger()
        trigger.emit(InputAction.SELECT)
        trigger.start { count++ }
        trigger.start { count++ }
        trigger.emit(InputAction.SELECT)
        trigger.stop()
        trigger.emit(InputAction.SELECT)
        assertEquals(1, count)
    }
}
