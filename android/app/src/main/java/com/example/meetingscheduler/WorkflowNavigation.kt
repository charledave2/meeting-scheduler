package com.example.meetingscheduler

internal fun sharedBackDestination(current: Screen, history: List<String>, allowed: Set<Screen>): Screen? {
    val previous = history.asReversed().firstNotNullOfOrNull { name ->
        Screen.entries.firstOrNull { it.name == name && it in allowed && it != current }
    }
    if (previous != null) return previous
    val fallback = listOf(Screen.HOME, Screen.DETAILS, Screen.HISTORY, Screen.ACCOUNTS).firstOrNull { it in allowed }
    return fallback?.takeIf { it != current }
}

internal fun workflowHistoryOnNavigate(from: Screen, to: Screen, history: List<String>): ArrayList<String> {
    val previous = history.lastIndexOf(to.name)
    return ArrayList(if (previous >= 0) history.take(previous) else history + from.name)
}

internal fun standaloneWorkflowDestinations(allowed: Set<Screen>): List<Screen> = buildList {
    if (Screen.DETAILS !in allowed && Screen.ASSIGNMENTS in allowed) add(Screen.ASSIGNMENTS)
    if (Screen.ASSIGNMENTS !in allowed && Screen.PREVIEW in allowed) add(Screen.PREVIEW)
}
