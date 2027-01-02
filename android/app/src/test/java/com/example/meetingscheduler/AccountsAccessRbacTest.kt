package com.example.meetingscheduler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountsAccessRbacTest {
    private fun account(
        id: Int,
        username: String,
        displayName: String = username,
        status: String = "active",
        role: String = "viewer"
    ) = RemoteAccount(
        id = id,
        displayName = displayName,
        username = username,
        status = status,
        role = role,
        createdAt = "2027-01-01T00:00:00Z",
        requestNote = ""
    )

    @Test fun normalizeAndLabelRoles() {
        assertEquals("admin", normalizeAccountRole("Admin"))
        assertEquals("admin", normalizeAccountRole("administrator"))
        assertEquals("scheduler", normalizeAccountRole("SCHEDULER"))
        assertEquals("viewer", normalizeAccountRole("viewer"))
        assertEquals("viewer", normalizeAccountRole("unknown"))

        assertEquals("Administrator", accountRoleDisplayLabel("admin"))
        assertEquals("Scheduler", accountRoleDisplayLabel("scheduler"))
        assertEquals("Viewer", accountRoleDisplayLabel("viewer"))

        assertEquals(0, accountRolePriority("admin"))
        assertEquals(1, accountRolePriority("scheduler"))
        assertEquals(2, accountRolePriority("viewer"))
    }

    @Test fun defaultApprovalRoleIsViewer() {
        assertEquals("viewer", defaultApprovalRole())
    }

    @Test fun lastActiveAdminGuardAllowsOnlyWhenAnotherActiveAdminExists() {
        val soleAdmin = account(1, "alice", status = "active", role = "admin")
        val disabledAdmin = account(2, "bob", status = "disabled", role = "admin")
        val requestedAdmin = account(3, "carol", status = "requested", role = "admin")
        val scheduler = account(4, "dave", status = "active", role = "scheduler")

        val singleAdminList = listOf(soleAdmin, disabledAdmin, requestedAdmin, scheduler)
        assertEquals(1, countActiveAdmins(singleAdminList))
        assertTrue(isLastActiveAdmin(soleAdmin, singleAdminList))
        assertFalse(isLastActiveAdmin(disabledAdmin, singleAdminList))
        assertFalse(isLastActiveAdmin(scheduler, singleAdminList))

        val secondActiveAdmin = account(5, "eve", status = "active", role = "admin")
        val multiAdminList = singleAdminList + secondActiveAdmin
        assertEquals(2, countActiveAdmins(multiAdminList))
        assertFalse(isLastActiveAdmin(soleAdmin, multiAdminList))
        assertFalse(isLastActiveAdmin(secondActiveAdmin, multiAdminList))
    }

    @Test fun sortAccountsPlacesRequestsFirstThenRolePriorityWithCurrentUserFirst() {
        val items = listOf(
            account(1, "zoe", "Zoe", status = "active", role = "viewer"),
            account(2, "ben", "Ben", status = "active", role = "scheduler"),
            account(3, "cara", "Cara", status = "active", role = "admin"),
            account(4, "dan", "Dan", status = "active", role = "admin"),
            account(5, "amy", "Amy", status = "requested", role = "viewer"),
            account(6, "ana", "Ana", status = "active", role = "viewer")
        )

        val sorted = sortAccountsForDisplay(items, currentUsername = "dan")
        assertEquals(
            listOf("amy", "dan", "cara", "ben", "ana", "zoe"),
            sorted.map { it.username }
        )
    }
}
