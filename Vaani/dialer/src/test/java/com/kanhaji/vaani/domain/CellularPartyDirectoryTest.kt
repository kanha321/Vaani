package com.kanhaji.vaani.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CellularPartyDirectoryTest {
    private val caller = CellularParty("+919876543210", "IN", true)

    @Test fun update_afterTheLegBecomesAmbiguous_neverRestoresAccessOnThatCall() {
        val directory = CellularPartyDirectory()
        directory.update("call_1", caller)

        directory.update("call_1", null)
        directory.update("call_1", caller)
        directory.remove("call_1")

        assertNull(directory.get("call_1"))
        assertNull(directory.historyNumber("call_1"))
    }

    @Test fun remove_afterAnUnchangedCall_preservesItsVerifiedNumberForLocalHistory() {
        val directory = CellularPartyDirectory()
        directory.update("call_1", caller)

        directory.remove("call_1")

        assertNull(directory.get("call_1"))
        assertEquals(caller.number, directory.historyNumber("call_1"))
    }
}
