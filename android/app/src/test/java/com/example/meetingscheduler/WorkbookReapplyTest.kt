package com.example.meetingscheduler

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkbookReapplyTest {
    @Test fun sharedRefreshKeepsMatchingAssignmentsAndOriginalClock() {
        val oldPart = Assignment("Pahayag", id = 6, time = "19:15", section = "ministry", person = "Brother", hasSecondary = true, secondaryAssignee = "Other brother")
        val old = SavedSchedule("Week", "Reading", "", "2026-11-23", assignments = listOf(oldPart), chairman = "Chairman")
        val capture = old.copy(reading = "New reading", assignments = listOf(oldPart.copy(person = "", secondaryAssignee = "")))
        val review = capture.applyLocalWorkbookTo(old, retime = false)
        assertEquals("Brother", review.draft.assignments.single().person)
        assertEquals("Other brother", review.draft.assignments.single().secondaryAssignee)
        assertEquals("19:15", review.draft.assignments.single().time)
        assertEquals("Chairman", review.draft.chairman)
        assertEquals(2, review.retained)
        assertEquals(0, review.dropped)
    }

    @Test fun removedAndAmbiguousPartsAreReportedWithoutMutatingOldDraft() {
        val oldPart = Assignment("Old part", id = 1, person = "Brother")
        val old = SavedSchedule("Week", "Reading", "", assignments = listOf(oldPart))
        val capture = old.copy(assignments = listOf(Assignment("New part", id = 2)))
        val review = capture.applyLocalWorkbookTo(old, retime = false)
        assertEquals(1, review.dropped)
        assertEquals("Brother", old.assignments.single().person)
        assertEquals("", review.draft.assignments.single().person)
    }
}
