package com.nenkincortex.hub

import org.junit.Assert.*
import org.junit.Test

class KeyPressGateTest {
    @Test fun downAndUpProduceOnlyOneAction() {
        val gate = KeyPressGate()
        gate.down(0, 20, InputAction.NEXT, 0)
        gate.down(0, 20, InputAction.NEXT, 0)
        gate.down(0, 20, InputAction.NEXT, 1)
        assertEquals(InputAction.NEXT, gate.up(0, 20, false))
        assertNull(gate.up(0, 20, false))
    }
    @Test fun unmatchedUpAndRepeatAreIgnored() {
        val gate = KeyPressGate()
        assertNull(gate.up(0, 20, false))
        gate.down(0, 20, InputAction.NEXT, 2)
        assertNull(gate.up(0, 20, false))
    }
    @Test fun canceledPressDoesNotExecute() {
        val gate = KeyPressGate()
        gate.down(0, 66, InputAction.SELECT, 0)
        assertNull(gate.up(0, 66, true))
        assertNull(gate.up(0, 66, false))
    }
    @Test fun focusLossClearsStalePress() {
        val gate = KeyPressGate()
        gate.down(0, 66, InputAction.SELECT, 0)
        gate.reset()
        assertNull(gate.up(0, 66, false))
        gate.down(0, 66, InputAction.SELECT, 0)
        assertEquals(InputAction.SELECT, gate.up(0, 66, false))
    }
    @Test fun devicesAndKeysDoNotReleaseEachOther() {
        val gate = KeyPressGate()
        gate.down(1, 20, InputAction.NEXT, 0)
        gate.down(1, 19, InputAction.PREVIOUS, 0)
        assertNull(gate.up(2, 20, false))
        assertEquals(InputAction.PREVIOUS, gate.up(1, 19, false))
        assertEquals(InputAction.NEXT, gate.up(1, 20, false))
    }
    @Test fun repeatedSelectDoesNotEnterThenImmediatelyLeaveScreen() {
        val gate = KeyPressGate()
        val hub = HubController()
        gate.down(0, 66, InputAction.SELECT, 0)
        for (repeat in 1..10) gate.down(0, 66, InputAction.SELECT, repeat)
        gate.up(0, 66, false)?.let { hub.dispatch(it) }
        gate.up(0, 66, false)?.let { hub.dispatch(it) }
        assertEquals(HubScreen.APPS, hub.state.screen)
    }
}
