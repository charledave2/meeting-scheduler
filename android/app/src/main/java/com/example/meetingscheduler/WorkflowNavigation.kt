package com.example.meetingscheduler

internal fun sharedBackDestination(current: Screen, history: List<String>, allowed: Set<Screen>): Screen? {
    val previous = history.asReversed().firstNotNullOfOrNull { name ->
        Screen.entries.firstOrNull { it.name == name && it in allowed && it != current }
    }
    if (previous != null) return previous
    val fallback = listOf(Screen.HOME, Screen.DETAILS, Screen.HISTORY, Screen.ACCOUNTS).firstOrNull { it in allowed }
    return fallback?.takeIf { it != current }
}
