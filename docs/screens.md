# Screen List and UI Design

| | |
|---|---|
| Project | Tuition Manager (Android) |
| Version | 0.1 |
| Last updated | 19-12-2026 |

## 1. Screens

| ID | Screen | FR |
|---|---|---|
| S-01 | First-run setup | FR-61, FR-66 |
| S-02 | App lock | FR-63 |
| S-03 | Home / Today, top to bottom: greeting, fee reminder of the student whose class is on now (with Collect), due now with number of students (tap opens Fees on the Dues tab), birthdays today (if any), today's classes with "N of M marked" (one-tap mark), Not marked yet (past classes, with date), monthly summary card, Needs attention, fee reminders with one-tap Paid | FR-60, FR-69, FR-71, FR-72 |
| S-04 | Students list: number of active students and the order (Newest first, Oldest first, Name A to Z, Most fee due) on top, search, status buttons with their numbers, filter button (fees, course) with a badge, and "2 of 5" with Clear while a filter is on | FR-01, FR-03, FR-73, FR-82, FR-83 |
| S-05 | Student profile: photo, courses, save place (every outcome shown on the card with a fix button), break with Set restart date and Not coming back, class history by month (date of every class held, attendance %, tap a month for times, with the real from and to times when recorded; last 6 months, then Show all), Fees and payments in one list (each fee with its days and the payments that paid it, advance on top, Show all, Show cancelled; for a monthly tutorial course a pencil on each month changes only that fee, BR-33, when the tutorial collects); Commission for tutorial students, right after the courses: parent paid, commission, I got, then each commission with Mark paid, Edit and Undo; a note with Put in date order when a later month is paid while an older one is due, BR-36; menu on each payment: change fee it paid, correct amount or date, cancel | FR-02, FR-04, FR-22, FR-35, FR-75 |
| S-06 | Add / edit student: photo (system photo picker), joined on, birthday; school, class and board are type-or-pick boxes listing earlier values. Saving a new student opens Add course (S-07); Back goes to their profile | FR-01, FR-68 |
| S-07 | Enrol in course: fee type, prepaid/postpaid, amount, place, auto attendance, schedule with a time and length per day, clash warning, free time chips, usual fee pre-filled, due day picked from a grid (no typing), Shift payment date (new date, fee for the days in between), Add a break (first day, restart date or not known, payment day after it), Tutorial, if any (name only, typed or picked), under the course name; with a name filled in: who collects the fee; if the teacher does, the commission to pay on a new course (half of the first month, changeable); if the tutorial does, "The tutorial pays a fixed fee" (on by default, off hides the fee boxes) and the fee for the first month (half, changeable) | FR-10, FR-11, FR-12, FR-30, FR-37, FR-68, FR-74, FR-75, FR-76, FR-79 |
| S-08 | Weekly timetable, two views switched at the top. By date: red dot on past days with unmarked classes, Add extra class at the top of each day. Every week: one card per day, Monday to Sunday, with the regular classes; today outlined, notes for break, start, last day, and a date that is off or moved. Tap a class for a dialog with Every week (day, time, length, Remove) and One date (next four dates: Move, No class, Undo), and Open student; + on a day for a new weekly class | FR-14, FR-21, FR-78, FR-80, FR-81 |
| S-09 | Mark class (held / absent / no class, undo; future classes can only be called off), move icon opens Move this class (day and time), shown on Home and Timetable. A moved class has one box at its new time with "Moved from ..." and Undo move; nothing stays on the old day | FR-20, FR-24 |
| S-10 | Record payment: amount, mode, date, "Pays" line with Paid for picker | FR-31, FR-32, BR-20 |
| S-11 | Fees: Dues list, and Payments with search by name, month filter and the days each payment covers, and Commission (only with tutorial students): unpaid by tutorial, paid on tap, and parent paid, commission and I got for each student | FR-33, FR-84, FR-85 |
| S-12 | Courses and syllabus | FR-10, FR-13 |
| S-13 | Enquiries | FR-40, FR-41 |
| S-14 | Reports: Fees collected (date range, mode), Dues (days late), Classes (month), Students (status); table on screen, PDF and Excel buttons. Opened from Monthly summary and Settings | RP-01 to RP-04 |
| S-16 | Monthly summary: month switcher (slides), six figures with change from last month (green when better, red when worse), collected per student | FR-70 |
| S-15 | Settings: details saved as you type (with address and logo), reports, theme, fee reminders, automatic attendance (says if from and to times can be recorded, with a button to the battery setting), backup | FR-23, FR-86, FR-34, FR-61 to FR-65 |

## 2. Navigation

Bottom bar: Home, Students, Timetable, Fees, Settings. Floating "Add student" button on Home and Students. Notifications open Fees (reminders) or Home (automatic marks).

## 3. Visual design

Material 3. Themes: Light, Dark, Auto (follow system), and colour themes Indigo, Teal, Saffron, Rose, plus "Match my wallpaper" on Android 12+. Theme changes fade over 400 ms. Rounded cards, clear amounts in rupees, red only for overdue.

## 4. Motion

Screens fade and slide in (220-260 ms). Amounts count up, counts slide. Class rows change colour when marked and the mark buttons turn into a status pill with Undo. Timetable days slide left or right; By date and Every week fade into each other. Bottom bar and button slide or scale in and out. Splash stays until data is read, so there is no blank frame. Android's "remove animations" setting turns these off.

## 5. Layout sizes

Forms (student, course, settings, setup, payment) move up with the keyboard: the field being typed in always stays above it (imePadding on the scrolling form). Added 20-12-2026 after the Address field was hidden on Ankur's phone.


Phones from 360 dp width. Tablets get a two-pane list and detail layout (later).
