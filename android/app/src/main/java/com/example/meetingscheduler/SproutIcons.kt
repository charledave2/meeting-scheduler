package com.example.meetingscheduler

import androidx.compose.ui.graphics.vector.ImageVector
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Fill
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.fill.*
import com.adamglin.phosphoricons.regular.*

/**
 * Phosphor Regular supplies action icons and unselected destinations.
 * Selected destinations use the matching filled glyph.
 */
internal object SproutIcons {
    val Add: ImageVector get() = PhosphorIcons.Regular.Plus
    val AddAPhoto: ImageVector get() = PhosphorIcons.Regular.CameraPlus
    val AdminPanelSettings: ImageVector get() = PhosphorIcons.Regular.ShieldStar
    val ArrowBack: ImageVector get() = PhosphorIcons.Regular.ArrowLeft
    val ArrowDropDown: ImageVector get() = PhosphorIcons.Regular.CaretDown
    val ArrowForward: ImageVector get() = PhosphorIcons.Regular.ArrowRight
    val Assignment: ImageVector get() = PhosphorIcons.Regular.ClipboardText
    val AutoStories: ImageVector get() = PhosphorIcons.Regular.BookOpenText
    val Block: ImageVector get() = PhosphorIcons.Regular.Prohibit
    val CalendarMonth: ImageVector get() = PhosphorIcons.Regular.CalendarDots
    val Check: ImageVector get() = PhosphorIcons.Regular.Check
    val CheckCircle: ImageVector get() = PhosphorIcons.Regular.CheckCircle
    val Close: ImageVector get() = PhosphorIcons.Regular.X
    val CloudUpload: ImageVector get() = PhosphorIcons.Regular.CloudArrowUp
    val DarkMode: ImageVector get() = PhosphorIcons.Regular.Moon
    val Delete: ImageVector get() = PhosphorIcons.Regular.Trash
    val Description: ImageVector get() = PhosphorIcons.Regular.FileText
    val Edit: ImageVector get() = PhosphorIcons.Regular.PencilSimple
    val ErrorOutline: ImageVector get() = PhosphorIcons.Regular.WarningCircle
    val Fingerprint: ImageVector get() = PhosphorIcons.Regular.Fingerprint
    val Groups: ImageVector get() = PhosphorIcons.Regular.UsersThree
    val History: ImageVector get() = PhosphorIcons.Regular.ClockCounterClockwise
    val Home: ImageVector get() = PhosphorIcons.Regular.House
    val LightMode: ImageVector get() = PhosphorIcons.Regular.Sun
    val Lock: ImageVector get() = PhosphorIcons.Regular.LockKey
    val Logout: ImageVector get() = PhosphorIcons.Regular.SignOut
    val ManageAccounts: ImageVector get() = PhosphorIcons.Regular.UserGear
    val MoreVert: ImageVector get() = PhosphorIcons.Regular.DotsThreeVertical
    val NotificationsActive: ImageVector get() = PhosphorIcons.Regular.BellRinging
    val Person: ImageVector get() = PhosphorIcons.Regular.User
    val PersonAdd: ImageVector get() = PhosphorIcons.Regular.UserPlus
    val Preview: ImageVector get() = PhosphorIcons.Regular.FileMagnifyingGlass
    val Refresh: ImageVector get() = PhosphorIcons.Regular.ArrowClockwise
    val ScheduleTools: ImageVector get() = PhosphorIcons.Regular.SquaresFour
    val Search: ImageVector get() = PhosphorIcons.Regular.MagnifyingGlass
    val Settings: ImageVector get() = PhosphorIcons.Regular.Gear
    val Share: ImageVector get() = PhosphorIcons.Regular.ShareNetwork
    val Sort: ImageVector get() = PhosphorIcons.Regular.FadersHorizontal
    val SwitchWorkspace: ImageVector get() = PhosphorIcons.Regular.Swap
    val SystemUpdateAlt: ImageVector get() = PhosphorIcons.Regular.ArrowCircleDown
    val Visibility: ImageVector get() = PhosphorIcons.Regular.Eye
    val VisibilityOff: ImageVector get() = PhosphorIcons.Regular.EyeSlash
    val Warning: ImageVector get() = PhosphorIcons.Regular.Warning

    fun destination(screen: Screen, selected: Boolean): ImageVector = when (screen) {
        Screen.HOME -> if (selected) PhosphorIcons.Fill.House else Home
        Screen.DETAILS -> if (selected) PhosphorIcons.Fill.BookOpenText else AutoStories
        Screen.HISTORY -> if (selected) PhosphorIcons.Fill.ClockCounterClockwise else History
        Screen.ASSIGNMENTS -> if (selected) PhosphorIcons.Fill.ClipboardText else Assignment
        Screen.PREVIEW -> if (selected) PhosphorIcons.Fill.FileMagnifyingGlass else Preview
        Screen.PARTICIPANTS -> if (selected) PhosphorIcons.Fill.UsersThree else Groups
        Screen.ACCOUNTS -> if (selected) PhosphorIcons.Fill.User else Person
    }

    fun tools(selected: Boolean): ImageVector =
        if (selected) PhosphorIcons.Fill.SquaresFour else ScheduleTools
}
