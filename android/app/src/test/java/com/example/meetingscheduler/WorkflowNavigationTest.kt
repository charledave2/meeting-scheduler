package com.example.meetingscheduler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkflowNavigationTest {
    @Test fun backWorksWhenHomeIsHidden() {
        assertEquals(Screen.ASSIGNMENTS, sharedBackDestination(Screen.PREVIEW,
            listOf(Screen.DETAILS.name, Screen.ASSIGNMENTS.name), setOf(Screen.DETAILS, Screen.ASSIGNMENTS, Screen.PREVIEW)))
    }

    @Test fun skipsRevokedAndUnknownDestinations() {
        assertEquals(Screen.DETAILS, sharedBackDestination(Screen.PREVIEW,
            listOf(Screen.DETAILS.name, "removed", Screen.ASSIGNMENTS.name), setOf(Screen.DETAILS, Screen.PREVIEW)))
    }

    @Test fun allowedRootLetsSystemHandleBack() {
        assertNull(sharedBackDestination(Screen.DETAILS, emptyList(), setOf(Screen.DETAILS, Screen.PREVIEW)))
    }
}
