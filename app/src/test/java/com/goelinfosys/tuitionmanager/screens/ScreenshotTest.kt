package com.goelinfosys.tuitionmanager.screens

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.goelinfosys.tuitionmanager.TuitionApp
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.repo.TuitionRepository.SlotInput
import com.goelinfosys.tuitionmanager.data.settings.DarkMode
import com.goelinfosys.tuitionmanager.data.settings.Palette
import com.goelinfosys.tuitionmanager.data.repo.TuitionRepository
import com.goelinfosys.tuitionmanager.demo.DemoData
import com.goelinfosys.tuitionmanager.domain.fee.CourseBreak
import com.goelinfosys.tuitionmanager.domain.fee.DateChanges
import com.goelinfosys.tuitionmanager.domain.fee.Charge
import com.goelinfosys.tuitionmanager.feature.students.MonthFeeForm
import com.goelinfosys.tuitionmanager.ui.AppViewModel
import com.goelinfosys.tuitionmanager.ui.nav.AppNav
import com.goelinfosys.tuitionmanager.ui.theme.TuitionTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Clock
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Renders the main screens with made-up demo data in several themes.
 * Output: app/build/outputs/roborazzi/. Used for checking the look and for store screenshots
 * (marketing/scripts). Run: ./gradlew recordRoborazziDebug
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi", application = TestTuitionApp::class)
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var app: TuitionApp

    // Monday 21-12-2026, 4:10 PM: during Aarav's demo class, so Home shows his fee reminder (FR-72).
    @Before fun seed() = runBlocking {
        val zone = ZoneId.systemDefault()
        Dates.clock = Clock.fixed(LocalDateTime.of(2026, 12, 21, 16, 10).atZone(zone).toInstant(), zone)
        app = ApplicationProvider.getApplicationContext()
        if (app.repo.snapshotNow().students.isEmpty()) DemoData.load(app.repo)
        app.settings.update { it.copy(setupDone = true, teacherName = "Ankur") }
    }

    @After fun resetClock() { Dates.clock = Clock.systemDefaultZone() }

    private fun shoot(palette: Palette, dark: DarkMode, prefix: String) {
        val vm = AppViewModel(app)
        val snap = runBlocking { app.repo.snapshot.first() }
        val settings = runBlocking { app.settings.current() }.copy(palette = palette, darkMode = dark)
        compose.setContent { TuitionTheme(palette, dark) { AppNav(vm, snap, settings) } }
        compose.waitForIdle()
        compose.onNodeWithText("Fee to collect from Aarav Mehta").assertIsDisplayed()
        compose.onAllNodesWithText("Collected this month").assertCountEquals(0)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/${prefix}_1_home.png")
        // FR-60: Due now opens the dues, student by student.
        compose.onNodeWithText("Due now").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Total to collect").assertIsDisplayed()
        compose.onNodeWithText("Aarav Mehta").assertIsDisplayed()
        compose.onAllNodesWithText("Home").onFirst().performClick()
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Monthly summary"))
        compose.onAllNodesWithText("Monthly summary").onFirst().performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/${prefix}_1b_summary.png")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        listOf("Students" to "2_students", "Timetable" to "3_timetable", "Fees" to "4_fees", "Settings" to "5_settings").forEach { (tab, name) ->
            compose.onAllNodesWithText(tab).onFirst().performClick()
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("build/outputs/roborazzi/${prefix}_$name.png")
        }
        // FR-78: the regular week, all seven days.
        compose.onAllNodesWithText("Timetable").onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Every week").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Monday").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/${prefix}_3b_week.png")
        // FR-80: change a class, or add one, right there.
        compose.onAllNodesWithText("Rohan Gupta").onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Open student").assertExists()
        compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/${prefix}_3c_week_change.png")
        // FR-81: or only one of its coming dates.
        compose.onNodeWithText("One date").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Tue, 22 Dec").assertExists()
        compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/${prefix}_3e_week_date.png")
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Add class on Tuesday").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Choose student").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Aarav Mehta · Python - Class 11").performClick()
        compose.waitForIdle()
        compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/${prefix}_3d_week_add.png")
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        // All seven days are in the list, down to Sunday.
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Sunday"))
        compose.waitForIdle()
        compose.onNodeWithText("Sunday").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/${prefix}_3f_week_end.png")
        compose.onAllNodesWithText("Students").onFirst().performClick()
        compose.onAllNodesWithText("Aarav Mehta").onFirst().performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/${prefix}_6_profile.png")
        // FR-22: the dates of all classes held, then one month with its times.
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("Show class times"))
        compose.onAllNodes(hasContentDescription("Show class times")).onFirst().performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/${prefix}_6a_classes.png")
        // BR-29: fees and payments in one list.
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("Payment options"))
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/${prefix}_6b_fees.png")
        compose.onNode(hasScrollToNodeAction()).performScrollToIndex(0)
        compose.waitForIdle()
        compose.onAllNodesWithText("Python - Class 11").onFirst().performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/${prefix}_7_enrol.png")
        // FR-74, FR-75: the two dialogs that move the payment date.
        listOf("  Shift payment date" to "8_shift", "  Add a break" to "9_break").forEach { (button, name) ->
            compose.onNodeWithText(button).performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/${prefix}_$name.png")
            compose.onNodeWithText("OK").performClick()
            compose.waitForIdle()
        }
        compose.onNodeWithText("  Add a break").performScrollTo()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/${prefix}_9b_changes.png")
        // FR-76: pick a tutorial used before.
        // Scroll to the field above it first, so the chip is not left behind the top bar.
        compose.onNodeWithText("Course or subject *").performScrollTo()
        compose.onNodeWithText("Bright Tutorials").performClick()
        compose.waitForIdle()
        // BR-37: a direct course that gets a tutorial starts with "I do".
        compose.onAllNodesWithText("Turn off if the amount is different each time.", useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithText("The tutorial").performClick()
        compose.waitForIdle()
        // BR-31: this course has a fixed fee, so it stays on; turned off, the fee boxes go.
        compose.onNodeWithText("Turn off if the amount is different each time.", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Usually half. Leave empty if you get the full fee.", useUnmergedTree = true).assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/${prefix}_9c_tutorial.png")
        compose.onNodeWithText("The tutorial pays a fixed fee").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("Fee type").assertCountEquals(0)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/${prefix}_9d_not_fixed.png")
    }

    // FR-78: a full week, with a break, and one class off and one moved for one date.
    @Test fun busyWeek() {
        val snap = runBlocking {
            val before = app.repo.snapshotNow()
            val model = before.enrolments.first { it.status == "active" }
            val now = Dates.nowUtc()
            listOf(
                Triple("Aarav Singh", listOf(1, 2, 3, 4, 5, 6), "15:00" to "16:00"), Triple("Meera Nair", listOf(1, 3, 5), "17:15" to "18:15"),
                Triple("Venkatesh Rao", listOf(2, 4, 6, 7), "08:00" to "09:30"), Triple("Zoya Ali", listOf(1, 3, 5, 7), "19:30" to "20:00"),
            ).forEachIndexed { i, (name, days, time) ->
                val s = app.repo.newStudent(name).also { app.repo.saveStudent(it) }
                val e = model.copy(id = "busy-$i", studentId = s.id, tutorialId = null, firstMonthPaise = null, createdAt = now, updatedAt = now)
                app.repo.saveEnrolment(e, days.map { SlotInput(it, LocalTime.parse(time.first), LocalTime.parse(time.second)) },
                    if (i == 1) DateChanges(breaks = listOf(CourseBreak(Dates.today()))) else DateChanges())
            }
            // One class off and one moved, for one date only.
            val today = Dates.today()
            app.repo.mark(app.repo.snapshotNow().classesOn(today.plusDays(2)).first { it.enrolmentId == "busy-0" }, "cancelled")
            app.repo.reschedule(app.repo.snapshotNow().classesOn(today.plusDays(3)).first { it.enrolmentId == "busy-2" }, today.plusDays(4), LocalTime.of(9, 0))
            app.repo.snapshotNow()
        }
        val vm = AppViewModel(app)
        val settings = runBlocking { app.settings.current() }.copy(palette = Palette.INDIGO, darkMode = DarkMode.LIGHT)
        compose.setContent { TuitionTheme(Palette.INDIGO, DarkMode.LIGHT) { AppNav(vm, snap, settings) } }
        compose.waitForIdle()
        compose.onAllNodesWithText("Timetable").onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Every week").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/busy_week_top.png")
        // Wednesday at the top (after the hint, Monday and Tuesday), clear of the bottom bar.
        compose.onNode(hasScrollToNodeAction()).performScrollToIndex(3)
        compose.waitForIdle()
        compose.onNodeWithText("Off 23 Dec").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/busy_week.png")
        compose.onNodeWithText("Off 23 Dec").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("One date").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Undo").assertExists()
        compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/busy_week_date.png")
    }

    // BR-21: a class moved within the day has one box, at the new time, on Home and Timetable.
    @Test fun movedClass() {
        val today = Dates.today()
        runBlocking {
            val dc = app.repo.snapshotNow().classesOn(today).last()
            app.repo.reschedule(dc, today, dc.start.plusMinutes(35))
        }
        val vm = AppViewModel(app)
        val snap = runBlocking { app.repo.snapshot.first() }
        val settings = runBlocking { app.settings.current() }.copy(palette = Palette.INDIGO, darkMode = DarkMode.LIGHT)
        compose.setContent { TuitionTheme(Palette.INDIGO, DarkMode.LIGHT) { AppNav(vm, snap, settings) } }
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Undo move"))
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/moved_1_home.png")
        compose.onAllNodesWithText("Timetable").onFirst().performClick()
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Undo move"))
        compose.waitForIdle()
        compose.onAllNodesWithText("Moved").assertCountEquals(0)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/moved_2_timetable.png")
    }

    // BR-39: from and to times on the class, and in the student's class history.
    @Test fun classTimes() {
        val today = Dates.today()
        val dc = runBlocking {
            val c = app.repo.snapshotNow().classesOn(today).first()
            app.repo.mark(c, "held")
            app.repo.setClassTimes(c, c.start.plusMinutes(3), c.end.plusMinutes(6))
            c
        }
        val vm = AppViewModel(app)
        val snap = runBlocking { app.repo.snapshot.first() }
        val settings = runBlocking { app.settings.current() }.copy(palette = Palette.INDIGO, darkMode = DarkMode.LIGHT)
        val times = "From ${Dates.showTime(dc.start.plusMinutes(3))} to ${Dates.showTime(dc.end.plusMinutes(6))}"
        compose.setContent { TuitionTheme(Palette.INDIGO, DarkMode.LIGHT) { AppNav(vm, snap, settings) } }
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(times))
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/times_1_home.png")
        compose.onNodeWithText(times).performClick()
        compose.waitForIdle()
        val month = Dates.showMonth(java.time.YearMonth.from(today))
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(month))
        compose.onNodeWithText(month).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(times).performScrollTo().assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/times_2_history.png")
    }

    // FR-82, FR-83: the active count, a filter and another order.
    @Test fun studentFilters() {
        runBlocking {
            val s = app.repo.snapshotNow().students.single { it.name == "Rohan Gupta" }
            app.repo.saveStudent(s.copy(status = "left"))
        }
        val vm = AppViewModel(app)
        val snap = runBlocking { app.repo.snapshot.first() }
        val settings = runBlocking { app.settings.current() }.copy(palette = Palette.INDIGO, darkMode = DarkMode.LIGHT)
        compose.setContent { TuitionTheme(Palette.INDIGO, DarkMode.LIGHT) { AppNav(vm, snap, settings) } }
        compose.waitForIdle()
        compose.onAllNodesWithText("Students").onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("active students").assertIsDisplayed()
        compose.onNodeWithText("Active 4").assertIsDisplayed()
        compose.onNodeWithText("Left 1").assertIsDisplayed()
        compose.onNodeWithContentDescription("Filter").performClick()
        compose.waitForIdle()
        // Once on the student's card, once as a course to filter by.
        compose.onAllNodesWithText("C Programming").assertCountEquals(2)
        compose.onNodeWithText("Fee due").performClick()
        compose.waitForIdle()
        compose.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/students_2_filter_choices.png")
        compose.onNode(hasText("Show ", substring = true) and hasText("student", substring = true)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("of 4 · Fee due", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Newest first").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Most fee due").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Most fee due").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/students_1_filtered.png")
        compose.onNodeWithText("Clear").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("of 4 · Fee due", substring = true).assertCountEquals(0)
    }

    // BR-31: a tutorial student without a fixed fee: the page, the payment sheet and the course.
    @Test fun noFixedFee() {
        val today = Dates.today()
        runBlocking {
            val snap = app.repo.snapshotNow()
            val id = snap.students.single { it.name == "Rohan Gupta" }.id
            val e = snap.enrolments.single { it.studentId == id }
            val slots = snap.slots.filter { it.enrolmentId == e.id && it.validTo == null }
                .map { TuitionRepository.SlotInput(it.weekday, java.time.LocalTime.parse(it.startTime), java.time.LocalTime.parse(it.endTime)) }
            app.repo.saveEnrolment(e.copy(feeType = "NOT_FIXED", amountPaise = 0, dueDay = null), slots)
            app.repo.recordPayment(id, 180000, "upi", today.minusDays(20), "", e.id, today.minusDays(20))
            app.repo.recordPayment(id, 225000, "bank", today.minusDays(1), "", e.id, today.minusDays(1))
        }
        val vm = AppViewModel(app)
        val snap = runBlocking { app.repo.snapshot.first() }
        val settings = runBlocking { app.settings.current() }.copy(palette = Palette.INDIGO, darkMode = DarkMode.LIGHT)
        compose.setContent { TuitionTheme(Palette.INDIGO, DarkMode.LIGHT) { AppNav(vm, snap, settings) } }
        compose.waitForIdle()
        compose.onAllNodesWithText("Students").onFirst().performClick()
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Rohan Gupta"))
        compose.onAllNodesWithText("Rohan Gupta").onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Received so far").assertIsDisplayed()
        compose.onNodeWithText("No fixed fee").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/tutorial_1_profile.png")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("Payment options"))
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/tutorial_2_fees.png")
        compose.onNode(hasScrollToNodeAction()).performScrollToIndex(0)
        compose.waitForIdle()
        compose.onAllNodesWithText("Java").onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("No fee is asked for. Enter each amount when the tutorial pays.", useUnmergedTree = true).assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/tutorial_3_course.png")
    }

    // BR-32, BR-33: a monthly tutorial student with half for the first month; one month's fee is changed.
    @Test fun monthFee() {
        runBlocking {
            val snap = app.repo.snapshotNow()
            val e = snap.enrolments.single { it.studentId == snap.students.single { s -> s.name == "Rohan Gupta" }.id }
            val slots = snap.slots.filter { it.enrolmentId == e.id && it.validTo == null }
                .map { TuitionRepository.SlotInput(it.weekday, java.time.LocalTime.parse(it.startTime), java.time.LocalTime.parse(it.endTime)) }
            app.repo.saveEnrolment(e.copy(feeType = "MONTHLY", billing = "PREPAID", amountPaise = 300000, dueDay = null, firstMonthPaise = 150000), slots)
        }
        val vm = AppViewModel(app)
        val snap = runBlocking { app.repo.snapshot.first() }
        val settings = runBlocking { app.settings.current() }.copy(palette = Palette.INDIGO, darkMode = DarkMode.LIGHT)
        compose.setContent { TuitionTheme(Palette.INDIGO, DarkMode.LIGHT) { AppNav(vm, snap, settings) } }
        compose.waitForIdle()
        compose.onAllNodesWithText("Students").onFirst().performClick()
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Rohan Gupta"))
        compose.onAllNodesWithText("Rohan Gupta").onFirst().performClick()
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("Change this month's fee"))
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/tutorial_4_months.png")
    }

    // BR-36: payments on later months while older ones are due, before and after "Put in date order".
    @Test fun paymentsOutOfOrder() {
        runBlocking {
            val today = Dates.today()
            val start = today.withDayOfMonth(1).minusMonths(3)
            val snap = app.repo.snapshotNow()
            val e = snap.enrolments.single { it.studentId == snap.students.single { s -> s.name == "Rohan Gupta" }.id }
            val slots = snap.slots.filter { it.enrolmentId == e.id && it.validTo == null }
                .map { TuitionRepository.SlotInput(it.weekday, java.time.LocalTime.parse(it.startTime), java.time.LocalTime.parse(it.endTime)) }
            snap.payments.filter { it.studentId == e.studentId }.forEach { app.repo.cancelPayment(it.id) }
            app.repo.saveEnrolment(e.copy(feeType = "MONTHLY", billing = "PREPAID", amountPaise = 250000, dueDay = null, startOn = start.toString()), slots)
            app.repo.recordPayment(e.studentId, 250000, "upi", start.plusDays(4), "", e.id, start.plusMonths(3))
            app.repo.recordPayment(e.studentId, 250000, "upi", start.plusMonths(1).plusDays(4), "")
        }
        val vm = AppViewModel(app)
        val settings = runBlocking { app.settings.current() }.copy(palette = Palette.INDIGO, darkMode = DarkMode.LIGHT)
        compose.setContent {
            val snap by app.repo.snapshot.collectAsState(runBlocking { app.repo.snapshot.first() })
            TuitionTheme(Palette.INDIGO, DarkMode.LIGHT) { AppNav(vm, snap, settings) }
        }
        compose.waitForIdle()
        compose.onAllNodesWithText("Students").onFirst().performClick()
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Rohan Gupta"))
        compose.onAllNodesWithText("Rohan Gupta").onFirst().performClick()
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Put in date order"))
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/order_1_note.png")
        compose.onNodeWithText("Put in date order").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Put payments in date order?").assertIsDisplayed()
        compose.onNodeWithText("Keep as it is").performClick()
    }

    /** What the pencil opens. Shown without its dialog, as the test tool never comes to rest with a text box in one. */
    @Test fun monthFeeForm() {
        val charge = Charge("e", "Java, from 1 Dec 2026 to 31 Dec 2026", java.time.LocalDate.parse("2026-12-01"), 300000, course = "Java",
            detail = "From 1 Dec 2026 to 31 Dec 2026")
        compose.setContent {
            TuitionTheme(Palette.INDIGO, DarkMode.LIGHT) {
                var amount by remember { mutableStateOf("3000") }
                Surface { MonthFeeForm(charge, 300000, amount) { amount = it } }
            }
        }
        compose.onNodeWithText("3000").performTextReplacement("12x50")
        compose.onNodeWithText("1250").assertIsDisplayed()
        compose.onNodeWithText("Only this month changes. The usual fee is", substring = true, useUnmergedTree = true).assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/tutorial_5_month_fee.png")
    }

    // FR-84: unpaid commission by tutorial, marked paid with a date.
    @Test fun commission() {
        val today = Dates.today()
        runBlocking {
            val snap = app.repo.snapshotNow()
            val other = app.repo.tutorialByNameOrNew("City Classes")
            val rohan = snap.enrolments.single { it.studentId == snap.students.single { s -> s.name == "Rohan Gupta" }.id }
            val aarav = snap.enrolments.single { it.studentId == snap.students.single { s -> s.name == "Aarav Mehta" }.id }
            val slots = snap.slots.filter { it.enrolmentId == aarav.id && it.validTo == null }
                .map { TuitionRepository.SlotInput(it.weekday, java.time.LocalTime.parse(it.startTime), java.time.LocalTime.parse(it.endTime)) }
            app.repo.saveEnrolment(aarav.copy(tutorialId = other.id), slots)
            app.repo.addCommission(rohan.id, 150000, today.minusDays(50))
            app.repo.addCommission(rohan.id, 60000, today.minusDays(5))
            app.repo.addCommission(aarav.id, 125000, today.minusDays(20))
            app.repo.setCommissionPaid(app.repo.snapshotNow().commissions.first().id, today.minusDays(2))
        }
        val vm = AppViewModel(app)
        val snap = runBlocking { app.repo.snapshot.first() }
        val settings = runBlocking { app.settings.current() }.copy(palette = Palette.INDIGO, darkMode = DarkMode.LIGHT)
        compose.setContent { TuitionTheme(Palette.INDIGO, DarkMode.LIGHT) { AppNav(vm, snap, settings) } }
        compose.waitForIdle()
        compose.onAllNodesWithText("Fees").onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Commission").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("City Classes").assertIsDisplayed()
        compose.onNodeWithText("Show paid").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/commission_1_tab.png")
        compose.onAllNodesWithText("Mark paid").onFirst().performClick()
        compose.waitForIdle()
        compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/commission_2_paid.png")
        compose.onNodeWithText("Close").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("Students").onFirst().performClick()
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Rohan Gupta"))
        compose.onAllNodesWithText("Rohan Gupta").onFirst().performClick()
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Mark paid"))
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/commission_3_student.png")
    }

    @Test fun indigoLight() = shoot(Palette.INDIGO, DarkMode.LIGHT, "indigo_light")
    @Test fun tealDark() = shoot(Palette.TEAL, DarkMode.DARK, "teal_dark")
    @Test fun saffronLight() = shoot(Palette.SAFFRON, DarkMode.LIGHT, "saffron_light")
}
