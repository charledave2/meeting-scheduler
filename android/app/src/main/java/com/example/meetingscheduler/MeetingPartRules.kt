package com.example.meetingscheduler

import java.util.Locale

private val soloTalkTitle = Regex("""^\s*(?:\d+[.)]\s*)?(?:pahayag|talk)(?=\s|$|[:—–-])""", RegexOption.IGNORE_CASE)

internal fun isSoloTalk(title: String): Boolean = soloTalkTitle.containsMatchIn(title)

private val chairmanTalk = Regex(
    """^\s*(?:\d+[.)]\s*)?(?:pahayag\s+ng\s+chairman|chairman(?:['’]s)?\s+talk)\b""",
    RegexOption.IGNORE_CASE
)

internal fun Assignment.isChairmanTalk(): Boolean =
    section == "ministry" && (chairmanTalk.containsMatchIn(title) || chairmanTalk.containsMatchIn(detail))

internal fun Assignment.withValidMeetingSlots(): Assignment = when {
    isChairmanTalk() -> copy(
        assistant = "", secondaryAssignee = "", secondaryAssistant = "",
        hasAssistant = false, hasSecondary = false, hasSecondaryAssistant = false
    )
    isSoloTalk(title) -> copy(assistant = "", secondaryAssistant = "", hasAssistant = false, hasSecondaryAssistant = false)
    else -> this
}

private val partNumberPrefix = Regex("""^\s*\d+[.)]\s*""")

internal fun assignmentPartTitle(title: String): String {
    val unnumbered = title.replaceFirst(partNumberPrefix, "").trim()
    return when (unnumbered.lowercase(Locale.ROOT)) {
        "spiritual gems" -> "Espirituwal na Hiyas"
        "bible reading" -> "Pagbabasa ng Bibliya"
        "making disciples" -> "Paggawa ng mga Alagad"
        "talk" -> "Pahayag"
        "congregation bible study" -> "Pag-aaral ng Kongregasyon sa Bibliya"
        else -> unnumbered
    }
}
