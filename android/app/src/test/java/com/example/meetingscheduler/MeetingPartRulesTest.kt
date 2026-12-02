package com.example.meetingscheduler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MeetingPartRulesTest {
    @Test fun recognizesTalkTitlesFromCapturesAndSavedSchedules() {
        listOf("Pahayag", "6. Pahayag", " 6) PAHAYAG: Paksa", "Talk", "6. Talk (5 min.)").forEach {
            assertTrue(it, isSoloTalk(it))
        }
    }

    @Test fun preservesAssistantRolesForDemonstrationsAndBibleStudy() {
        listOf("Pakikipag-usap Muli", "Pagpapasimula ng Pakikipag-usap", "Pag-aaral ng Kongregasyon sa Bibliya", "Pagpapahayag ng Mabuting Balita").forEach {
            assertFalse(it, isSoloTalk(it))
        }
    }

    @Test fun chairmanTalkRemovesLegacyAssistantAndSecondHallSlots() {
        val part = Assignment(
            title = "4. Paggawa ng mga Alagad", detail = "Pahayag ng chairman. Repasuhin sa maikli ang aralin.",
            person = "Main speaker", section = "ministry", assistant = "Main assistant",
            secondaryAssignee = "Second speaker", secondaryAssistant = "Second assistant",
            hasAssistant = true, hasSecondary = true, hasSecondaryAssistant = true
        )
        assertEquals(
            Assignment(title = part.title, detail = part.detail, person = part.person, section = part.section),
            part.withValidMeetingSlots()
        )
        val demonstration = part.copy(detail = "Demo. Banggitin ang pahayag ng chairman.")
        assertEquals(demonstration, demonstration.withValidMeetingSlots())
        val normalTalk = part.copy(title = "6. Pahayag", detail = "Paksa")
        assertTrue(normalTalk.withValidMeetingSlots().hasSecondary)
        assertFalse(normalTalk.withValidMeetingSlots().hasAssistant)
    }

    @Test fun displaysCommonPartTitlesInTagalog() {
        assertEquals("Paggawa ng mga Alagad", assignmentPartTitle("4. Making Disciples"))
        assertEquals("Pagbabasa ng Bibliya", assignmentPartTitle("3. Bible Reading"))
        assertEquals("Lokal na Pangangailangan", assignmentPartTitle("8. Lokal na Pangangailangan"))
    }
}
