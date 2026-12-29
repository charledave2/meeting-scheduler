package com.example.meetingscheduler

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceRegressionTest {
    @Test fun localBackupRestoresLatestSavedScheduleAndDraft() {
        val week = "2026-11-30"
        val draft = SavedSchedule(
            week = "November 30–December 6", reading = "Isaiah 1–2", saved = "",
            weekStart = week, assignments = listOf(Assignment("Bible reading", person = "Ana")),
            meetingDate = LocalDate.parse("2026-12-03"), meetingStart = LocalTime.of(19, 15)
        )
        val previous = draft.copy(saved = "2026-12-01T00:00:00Z")
        val saved = draft.copy(saved = "2026-12-02T00:00:00Z", chairman = "Ben")
        val workspace = DeviceWorkspace(
            name = "Test congregation", meetingDay = DayOfWeek.THURSDAY,
            participants = listOf(Participant("Ana", id = 1), Participant("Ben", id = 2)),
            drafts = listOf(draft), history = listOf(previous).withLocalSchedule(saved),
            selectedWeek = week
        )

        val restored = DeviceWorkspace.read(workspace.toJson().toString())

        assertEquals(workspace.participants.map { it.name }, restored.participants.map { it.name })
        assertEquals(listOf(draft), restored.drafts)
        assertEquals(listOf(saved), restored.history)
        assertEquals(week, restored.selectedWeek)
    }

    @Test fun sharedViewerCanReadAnEnabledToolButCannotEditIt() {
        assertFalse(canAccessSharedScreen(Screen.DETAILS, true, "viewer", emptyMap()))
        val access = mapOf("workbook" to "view", "preview" to "view")
        assertTrue(canAccessSharedScreen(Screen.DETAILS, true, "viewer", access))
        assertFalse(canEditSharedScreen(Screen.DETAILS, "viewer", access))
        assertFalse(canEditSharedScreen(Screen.PREVIEW, "viewer", access))
        assertTrue(canEditSharedScreen(Screen.DETAILS, "admin", access))
        assertFalse(canAccessSharedScreen(Screen.ACCOUNTS, false, "viewer", access))
    }

    @Test fun legacyPartNumbersStayConsistentBetweenTextAndAssignmentSlips() {
        val parts = listOf(
            Assignment("Bible reading", time = "19:10", section = "treasures", person = "Ana"),
            Assignment("Return visit", time = "19:20", section = "ministry", person = "Ben", assistant = "Cara")
        )
        val text = buildOfficialScheduleText(
            "2026-11-30", "Isaiah 1–2", "27", "132", parts, "", "", "", "", useLocalClock = true
        )
        val slips = buildAssignmentSlips(LocalDate.parse("2026-12-03"), parts, "", "", "")

        assertTrue(text.contains("7:20 PM  •  2. Return visit"))
        assertTrue(text.contains("Assistant : Cara"))
        assertEquals("2. Return visit", slips[1].partNumber)
        assertEquals("Cara", slips[1].assistant)
    }

    @Test fun partEightUsesActualTitleInAssignmentSlips() {
        val parts = listOf(
            Assignment(
                title = "8. Mga Pangangailangan ng Kongregasyon",
                id = 8,
                time = "19:00",
                section = "living",
                duration = "15 min.",
                person = "Alfredo Casingal Jr"
            )
        )
        val slips = buildAssignmentSlips(LocalDate.parse("2027-01-28"), parts, "", "", "")
        assertEquals(1, slips.size)
        assertEquals("8. Mga Pangangailangan ng Kongregasyon (15 min.)", slips[0].partNumber)
    }
}
