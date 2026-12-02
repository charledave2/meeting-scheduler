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

    @Test fun revisitingAnOpenToolRemovesTheNavigationLoop() {
        val history = listOf(Screen.HOME.name, Screen.ASSIGNMENTS.name, Screen.PREVIEW.name)
        val next = workflowHistoryOnNavigate(Screen.PARTICIPANTS, Screen.ASSIGNMENTS, history)
        assertEquals(listOf(Screen.HOME.name), next)
        assertEquals(Screen.HOME, sharedBackDestination(Screen.ASSIGNMENTS, next, Screen.entries.toSet()))
    }

    @Test fun allowedRootLetsSystemHandleBack() {
        assertNull(sharedBackDestination(Screen.DETAILS, emptyList(), setOf(Screen.DETAILS, Screen.PREVIEW)))
    }

    @Test fun profileShortcutsOnlyCoverExplicitGrantsWithoutThePreviousWorkflowStep() {
        assertEquals(emptyList<Screen>(), standaloneWorkflowDestinations(Screen.entries.toSet()))
        assertEquals(listOf(Screen.ASSIGNMENTS), standaloneWorkflowDestinations(setOf(Screen.ASSIGNMENTS, Screen.PREVIEW)))
        assertEquals(listOf(Screen.PREVIEW), standaloneWorkflowDestinations(setOf(Screen.DETAILS, Screen.PREVIEW)))
        assertEquals(emptyList<Screen>(), standaloneWorkflowDestinations(setOf(Screen.HOME, Screen.PARTICIPANTS)))
    }
}
