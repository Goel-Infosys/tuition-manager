# Software Requirements Specification - Tuition Manager (Android)

| | |
|---|---|
| Project | Tuition Manager, Android app for tuition teachers |
| Client | Goel Infosys own product (first user: Ankur) |
| Prepared by | Ankur, Goel Infosys |
| Version | 0.1 |
| Status | Draft |

## Revision history

| Version | Date | Changes | By |
|---|---|---|---|
| 0.1 | 19-12-2026 | First draft from the first request. Decided: v1 is single user, offline | Ankur / Claude |
| 0.30 | 28-12-2026 | Ankur: automatic attendance should record both timings, from and to. Read as the time the teacher reaches the student's place and the time of leaving, not the scheduled time (FR-86, BR-39). An automatic mark that the teacher has undone is not made again (BR-12) | Ankur / Claude |
| 0.29 | 28-12-2026 | Ankur: tutorial commission is sometimes paid late, so the app tracks what is unpaid (FR-84, BR-37). Either the teacher or the tutorial collects the fee, chosen per course. The app shows what the parent paid, the commission and what the teacher got (FR-85, BR-38). This replaces the decision of 24-12-2026 to keep only the tutorial's name | Ankur / Claude |
| 0.28 | 27-12-2026 | Ankur: show the total of active students on the Students page, and give filter and sort. The page shows the count on top and in each status, filters by fees and course (FR-82), and has four orders (FR-83). Newest starting date first stays the usual order (FR-73) | Ankur / Claude |
| 0.27 | 27-12-2026 | Ankur's screenshot: payments of August and September sat on December and January while October and November showed as due. The student page now says so and puts the payments in date order in one tap (BR-36). A second payment marked for a month that is already paid goes to the oldest unpaid fee, not to a later month (BR-20) | Ankur / Claude |
| 0.26 | 25-12-2026 | Ankur: the seven column page of v0.3.10 is not good, the earlier view was better. "Every week" is one card per day again (FR-78 changed); changing, adding, removing and one-date changes stay (FR-80, FR-81) | Ankur / Claude |
| 0.25 | 25-12-2026 | Ankur: the schedule should be on one page and managed from there. "Every week" shows all seven days side by side on one page (FR-78 changed), and regular classes are added, changed and removed there (FR-80, BR-34). Ankur also wants to move or cancel a class for one date from the same page (FR-81, BR-35) | Ankur / Claude |
| 0.24 | 24-12-2026 | Ankur: what a tutorial pays depends; most of the time it is 50 percent for the first month. A monthly tutorial course has its own first month fee, filled in as half and changeable per student (FR-79, BR-32). For tutorials that pay a different amount each time, the course can be set to no fixed fee (FR-79, BR-31). Ankur: a smaller amount is possible for any later month too, so each month's fee can be changed by itself (BR-33) | Ankur / Claude |
| 0.23 | 24-12-2026 | Ankur: for a student from a tutorial, store only the tutorial's name and the teacher's own fee. Commission tracking is removed (FR-76 changed; FR-77, BR-26 and BR-27 removed; open question 13 closed) | Ankur / Claude |
| 0.22 | 22-12-2026 | Ankur: the app should also show the general schedule for all seven days. Timetable has a second view, "Every week", with the regular classes of all seven days (FR-78, BR-30) | Ankur / Claude |
| 0.21 | 22-12-2026 | Ankur: a class moved to another time or date is the same box at its new place, with "Moved from" and the old time; nothing stays on the old time or day (BR-21). The student page shows the date of every class held, under its month, and a month opens to show times (FR-22) | Ankur / Claude |
| 0.20 | 22-12-2026 | Ankur: a fee is shown as the course name and the days it covers, "From 15 Nov 2026 to 14 Dec 2026", instead of the month name (BR-28). Cancelling a receipt no longer asks for a reason (FR-35, BR-02). Fee details and Payments on the student page are one list (BR-29) | Ankur / Claude |
| 0.19 | 22-12-2026 | Ankur: some tuitions come through a tutorial that takes a commission. A course can be linked to a tutorial with a share of each fee or a one-time amount, and the app tracks what is owed and paid (FR-76, FR-77, BR-26, BR-27, open question 13) | Ankur / Claude |
| 0.18 | 22-12-2026 | Ankur: a parent can move the monthly payment date by paying for the days in between (FR-74, BR-24); a student can take a break, such as for final exams, and start again on the same or another date, or not come back (FR-75, BR-25) | Ankur / Claude |
| 0.17 | 22-12-2026 | Ankur: correcting a receipt no longer asks for a reason; the date of the correction and the old values are still kept on it (FR-35, BR-22). Cancelling a receipt still asks for one (BR-02) | Ankur / Claude |
| 0.17.1 | 22-12-2026 | Ankur: receipt numbers are of no use, so they are not shown, searched or exported anywhere (FR-32, BR-01, BR-20, RP-01). With no number to protect, a corrected date may fall in any financial year (BR-22). Also Ankur: a corrected receipt does not keep when it was edited or what the old values were. Edit lines written by earlier versions are no longer shown (FR-35, BR-22) | Ankur / Claude |
| 0.16 | 22-12-2026 | Ankur: the Students list is sorted by starting date, newest first (FR-73) | Ankur / Claude |
| 0.15 | 22-12-2026 | Ankur: the fee reminder of a student shows by itself at the top of Home during their class (FR-72, BR-23), and "Collected this month" is removed from Home; it stays in Monthly summary and Reports (FR-60). Due now shows the total due till today and opens the dues student by student (FR-60, FR-33) | Ankur / Claude |
| 0.14 | 21-12-2026 | Missing features built: extra class from the Timetable (FR-21); move one class to another day or time, shown as "Moved" on the old day and "Moved here" on the new one, never charged twice (FR-20, BR-21); correct a receipt with a reason, the number stays and the date must stay in the same financial year (FR-35, BR-22); class history per month with attendance % (FR-02, FR-22); student photo and birthday, birthdays today on Home (FR-01, FR-60); logo for reports (FR-61); reports RP-01 to RP-04 on screen, as PDF and as Excel | Claude |
| 0.13 | 21-12-2026 | Review leftovers: restore checks the backup before replacing anything and keeps a copy of the current data ("Undo last restore"); a failed save shows a message instead of closing the app; joining date can be set; mobile numbers pasted with +91 or 0 are cleaned; Payments can be searched by name or receipt and filtered by month, and show the months each paid; a class must end by midnight; a corrected course start date moves its class days; past months in the summary count only payments made by then; course suggestions only from courses in use; amounts no longer count up from zero on every screen | Claude |
| 0.12 | 21-12-2026 | Ankur could not tell which payment paid which month. Each fee now shows the date and receipt that paid it, each payment shows the months it paid, and the teacher can choose the month when collecting or later (BR-20). Save place shows every result on the course card with a button to fix it. Smaller fixes: ₹ sign, amounts over ₹1 crore refused, Settings details save as you type (with address), forms keep what was typed when the phone turns, future classes cannot be marked held or absent, timetable marks past days with unmarked classes, advance counts only fees already due, fee notifications open the right screen | Ankur / Claude |
| 0.11 | 21-12-2026 | Ankur: a monthly fee starts from each student's own start date; there is no fixed fee day for all students; trial classes before the start date are not charged (BR-06, BR-07). New monthly courses no longer offer a due-day picker. A full course stopped early does not charge the parts after the stop date (BR-19, Ankur) | Ankur / Claude |
| 0.10 | 21-12-2026 | Money fixes from the deep pass, picked by Ankur: a fee change applies from a chosen date (BR-18); one tap records one payment and one class mark; delete a student (FR-05) or a course (FR-15) added by mistake | Ankur / Claude |
| 0.9 | 21-12-2026 | Fixes from test round 2, picked by Ankur: restarting a stopped course does not charge the break (BR-17); saving a place uses only a fresh location and needs precise location; Settings warns when automatic attendance has approximate location only (FR-23) | Ankur / Claude |
| 0.8 | 21-12-2026 | FR-68 changed at Ankur's request: a new student starts blank; school, class and board offer earlier values to type or pick, instead of being pre-filled with the most used | Ankur / Claude |
| 0.7 | 21-12-2026 | Fixes from the 20-12 app review, picked by Ankur: a course edit keeps past class days (FR-11), a student who leaves or completes ends their running courses (FR-03), money owed by students who left stays on the dues list and reminders (FR-33, FR-34), Home lists past classes not marked yet (FR-71), Home shows today's classes higher, a new student goes straight to Add course, the app asks for notification permission on Android 13+ (FR-34) | Ankur / Claude |
| 0.6 | 20-12-2026 | Smart features Ankur picked: smart defaults (FR-68), Today screen with one-tap Paid and smart reminders (FR-69, BR-14 to BR-16), monthly summary (FR-70). Voice entry was offered and not taken | Ankur / Claude |
| 0.5 | 20-12-2026 | FR-67: daily backup to the teacher's own Google Drive (Ankur chose "daily file in a Drive folder"). Internet is now used for this one feature only | Ankur / Claude |
| 0.4 | 20-12-2026 | FR-11: each class day can have its own time and length (Ankur) | Ankur / Claude |
| 0.3 | 19-12-2026 | Added FR-38 / BR-13 "count fees from" after Ankur's first test showed 15 months due for an existing student; clearer saved-place display | Ankur / Claude |
| 0.2 | 19-12-2026 | Fully free and open source (Apache 2.0), no Pro. Added prepaid/postpaid (BR-08, BR-09), fee reminders to the teacher (FR-34), automatic attendance by location (FR-23, BR-10 to BR-12) | Ankur / Claude |

---

## 1. Introduction

### 1.1 Background
Private tuition teachers keep student details, class timings, attendance and fees by hand. Most fees are paid in cash, so it is easy to lose track of who has paid.

The app is for tuition teachers in general (any subject). Ankur, who teaches programming and computer subjects to school and college students, is the first user. The app keeps everything on the teacher's phone for their own reference and shows who is due. Nothing is sent to students or parents.

### 1.2 Scope
Version 1 is for one-to-one tuition only (one teacher, one student per class). It covers students, courses, class schedules, attendance, fees with receipts, enquiries, a dashboard and backup. Everything works offline on one Android phone, used by one teacher. No account or sign-up is needed.

### 1.3 Not included in this version
- Group batches (more than one student in a class). One-to-one only (Ankur, 19-12-2026)
- Separate app or login for students and parents
- Online fee payment inside the app (UPI link in the reminder message is included)
- Sync between several phones, staff logins (decided 19-12-2026: v1 is one phone, offline; data design keeps room for sync later)
- iPhone version
- Any messages or alerts to students or parents (WhatsApp, SMS). Receipts are for Ankur's record only
- GST on receipts (not GST registered for tuition)

### 1.4 Terms used
| Term | Meaning |
|---|---|
| Course | Subject taught, e.g. "Python - Class 11" or "Maths - Class 10", with fee |
| Schedule | A student's fixed class days and time, e.g. "Mon, Wed, Fri 5-6 PM" |
| Class | One one-to-one session on a date: held, student absent, cancelled or rescheduled |
| Enrolment | One student joining one course, with its own schedule and fee |
| Tutorial | A tuition agency or centre that sends students to the teacher |
| Due | Fee amount that has reached its due date and is not paid |

## 2. Users and roles

| Role | Who | What they can do |
|---|---|---|
| Teacher | The tuition teacher who installed the app | Everything |

Users per install: 1   Students: up to about 1,000 records over the years

## 3. Functional requirements

Priority: M = must have, S = should have, C = could have

### 3.1 Students

| ID | Requirement | Priority |
|---|---|---|
| FR-01 | Add, edit and search students: name, photo, mobile, parent's mobile, school or college, class or year, board or university, joining date | M |
| FR-73 | Students list is sorted by starting date, newest first, in every filter and while searching, unless another order is chosen (FR-83). The starting date is the "Started on" date of the student's first course; a fee change, a restart or a second course does not move them. A student with no course yet uses their joining date. Same date: by name | M |
| FR-82 | The Students page shows the number of active students on top, and the number in each status (Active, Completed, Left, All) on its button. These numbers do not change with search or filters. The filter button narrows the list by fees (Fee due, Paid in advance, Nothing due, as of today) and by course. The course is the one running now; for a student with none running, any course they took. Filters work together with search, and one line shows how many match, with Clear. They are not kept after the app is closed, so no student stays hidden | M |
| FR-83 | Order of the Students list: Newest first (usual), Oldest first, Name A to Z, Most fee due. The chosen order is kept on the phone | M |
| FR-74 | Shift the payment date of a monthly course, when adding it or later. The app works out the fee for the days in between and the teacher can change it. A shift can be removed, and the date can be shifted again | M |
| FR-75 | Give a course a break, with or without a restart date. During it no classes are planned, no automatic attendance runs and no monthly fee is added. The student page shows the break, with "Set restart date" (or "Change restart date") and "Not coming back", which stops the course and, if it was their only running one, moves the student to Left | M |
| FR-02 | Student profile shows courses, schedule, classes taken, attendance %, fees paid and due, in one screen | M |
| FR-03 | Mark a student as left or completed; they stay in history but leave active lists. Their running courses end that day too, so no more classes are planned and no more fees are charged. Money they still owe stays on the dues list | M |
| FR-04 | Call a student or parent from the profile | S |
| FR-05 | Delete a student added by mistake or on request: their courses, classes, fees and contact details go; their receipts stay in the payments list under their name (BR-02) | M |

### 3.2 Courses and schedules

| ID | Requirement | Priority |
|---|---|---|
| FR-10 | Courses with name, level (school class or college year), fee, fee type: monthly, full course (paid at once or in parts), or per class and syllabus topics | M |
| FR-11 | Each enrolment has its own schedule: days of week, and for each day its own start time and length; mode (home visit, at teacher's place, online). A new course's days apply from its start date. A change to an existing course's days or times applies from today (or the start date, if later); past days keep the old schedule. Days set and corrected on the same day are simply replaced | M |
| FR-15 | Delete a course added by mistake: its class days, marked classes and fees go; payments stay with the student as advance | M |
| FR-12 | Warn when a new schedule clashes with another student's class | M |
| FR-13 | Mark syllabus topics completed per student, with a short note of what was taught | S |
| FR-14 | Weekly timetable view of all classes | M |
| FR-78 | Regular week: one page with a card for each day, Monday to Sunday, in one list. Each regular class shows start and end time, the student's full name and the course. Opened with "Every week" at the top of Timetable; "By date" goes back to the date view. A day without classes says so and today is outlined. A grid of seven columns was tried in v0.3.10 and dropped, as Ankur did not like it | M |
| FR-80 | Manage the regular week there. Tap a class: change its day, start time or length, remove it, or open the student. Tap + on a day: pick the student and course, one or more days, start time and length. A clash with another student is shown as a warning (FR-12). A change is for every week | M |
| FR-81 | One date from the same page: tap a class, then "One date", for its next four dates. Each can be moved to another day or time, or set to No class, and undone. The class shows "Moved" or "Off" with the date on the page when its next date (within seven days) is changed; the regular time stays as it is | M |

### 3.3 Attendance

| ID | Requirement | Priority |
|---|---|---|
| FR-20 | Today's classes come from the schedules; mark each as held, student absent, cancelled by teacher, or rescheduled, in one tap | M |
| FR-21 | Add an extra class outside the schedule | M |
| FR-22 | Class history per student: the date of every class held, under its month, with counts and attendance %. A month opens to show each class with its time and whether it was held, absent or no class | M |
| FR-23 | Automatic attendance by location: the teacher saves a student's place once while there; during that student's scheduled class the app marks the class held if the phone is at that place (BR-10 to BR-12). Can be turned off per student and for the whole app. A place is saved only from a location taken in the last 2 minutes and accurate to 150 m. Both need precise location: if only approximate is allowed, the app asks for precise, and Settings shows a warning with a button to the app's Android settings | M |
| FR-86 | Automatic attendance records from and to times: when the teacher reached the student's place and when they left (BR-39). Shown on the class (Home, Timetable) and in Class history under the scheduled time. Settings says whether the phone allows it | M |
| FR-24 | Every automatic mark is labelled "Auto" and can be undone in one tap; the teacher gets a quiet notification | M |

### 3.4 Fees

| ID | Requirement | Priority |
|---|---|---|
| FR-30 | Fee schedule is created on enrolment from the course fee type; fee amount can be changed per student (discount) | M |
| FR-36 | Per class fee: amount due is worked out from classes attended (or held, if the teacher chooses), shown as a running balance | M |
| FR-31 | Record a payment in a few taps: amount, date (today by default, any past date for old payments, no future dates), mode (cash default, UPI, bank), note | M |
| FR-32 | Each payment is kept for the teacher's record, known by its date, amount and student. No receipt number is shown; nothing is sent to the student | M |
| FR-33 | Dues list: who owes what, how many days late. Students who left or completed stay on it while they owe money, marked "(left)" or "(completed)" | M |
| FR-34 | Fee reminders as a daily notification on the teacher's phone at a chosen hour: fees due today, overdue fees, and per class prepaid advances running low. Nothing is sent to students or parents. On Android 13 and newer the app asks for notification permission when it opens, and Settings shows a warning with an "Allow notifications" button if notifications are blocked | M |
| FR-37 | Each enrolment is prepaid or postpaid, for every fee type (BR-08) | M |
| FR-38 | "Count fees from" date for a student who was already studying before the app was used (BR-13) | M |
| FR-35 | Correct or cancel a receipt, no reason needed; cancelled receipts stay visible | M |

| FR-76 | A course can carry the name of the tutorial the student came through (typed, or picked from earlier ones). The fee of the course is what the teacher gets; nothing is worked out for the tutorial. Blank for a direct student. The name shows on the student page and stays after a fee change or restart | M |
| FR-77 | Removed in 0.3.9 (Ankur, 24-12-2026). Was: commission tracking | - |
| FR-79 | For a course that came through a tutorial the teacher can set the fee for the first month, filled in as half of the monthly fee (BR-32), change the fee of any single month (BR-33), or turn off "The tutorial pays a fixed fee" and enter each amount when it is paid (BR-31) | M |
| FR-84 | Commission a teacher owes a tutorial: entered per student with an amount and the date it is owed from, more than once if needed, and marked paid with a date. Fees > Commission lists the unpaid ones by tutorial with a total for each, longest waiting first; paid ones show on tap. Undo makes one unpaid again | M |
| FR-85 | For each student from a tutorial: what the parent paid, the tutorial's commission and what the teacher got (BR-38), on the student page and in Fees > Commission | M |

### 3.5 Enquiries

| ID | Requirement | Priority |
|---|---|---|
| FR-40 | Record enquiries: name, mobile, course wanted, follow-up date, status | S |
| FR-41 | Convert an enquiry into a student in one tap | S |

### 3.6 Exams and certificates

| ID | Requirement | Priority |
|---|---|---|
| FR-50 | Record test marks per student | C |
| FR-51 | Course completion certificate PDF with institute name and logo | C |

### 3.7 Dashboard and settings

| ID | Requirement | Priority |
|---|---|---|
| FR-60 | Home screen: fee reminders at class time (FR-72), Due now (everything due up to today and unpaid, with the number of students; tap opens the dues list, student by student), today's classes in time order, follow-ups today, birthdays | M |
| FR-61 | Teacher or institute details set by the user: name, logo (optional), address, phone, used on reports and certificates | M |
| FR-66 | First-run setup: name, subjects, fee plan default, theme; sample data can be tried and cleared | S |
| FR-62 | Themes: light, dark, follow system, and at least four colour themes | M |
| FR-63 | App lock with PIN or fingerprint | S |
| FR-64 | Backup to a file and to Google Drive through the Android share screen; restore from a backup file | M |
| FR-65 | Automatic daily backup to phone storage, last 7 kept | S |
| FR-68 | Smart defaults: a new student starts blank, and school, class and board each offer a drop-down of values used before (most used first) that narrows as the teacher types; a new course starts with the fee type, prepaid/postpaid, fee, place and class length used most. When a day is ticked (new course) or clashes, free start times on that day are offered, nearest the hours the teacher usually teaches | M |
| FR-69 | Home works as a Today screen: today's classes with one-tap Held/Absent/Off, fee reminders with one-tap Paid (amount filled in), and a "Needs attention" list: dues building up (BR-16), late payers (BR-14), often absent (BR-15). The daily reminder notification adds dues building up every day, and late payers and frequent absence on Mondays only. Teacher only | M |
| FR-71 | Home lists "Not marked yet": planned classes from the last 14 days (not today) that nobody marked, oldest first, three shown with "Show all". Classes before the course was added to the app are not listed. Each can be marked in one tap | M |
| FR-72 | During a student's class, their fee reminder shows by itself at the top of Home: name, amount, days late, class time, with one-tap Collect. It goes when the fee is paid. Students whose class is not on stay in the Fee reminders list lower down. Teacher only | M |
| FR-70 | Monthly summary: collected, pending, classes taken, hours taught, absent/off, new students, each compared with the month before; collected per student; move back through past months | M |
| FR-67 | Daily backup to Google Drive: teacher signs in once in Settings; each day a backup file goes to a "Tuition Manager backups" folder in their Drive, last 7 kept; Back up now and Restore from Drive buttons; a notification if Google asks to sign in again | M |

## 4. Business rules

| ID | Rule | Example |
|---|---|---|
| BR-01 | The app keeps an internal running number per payment, without gaps per financial year. It is never shown | 2026-27/0001, 2026-27/0002 (internal) |
| BR-02 | A receipt is never deleted; it can be cancelled, no reason is asked | |
| BR-03 | Payment is adjusted against the oldest due first, unless the teacher chose the fee it is for (BR-20) | Rs. 1,500 paid clears January Rs. 1,000 and part of February |
| BR-04 | A due appears on the dues list from the day after its due date | |
| BR-06 | Monthly fee falls due on the course's start date each month (decided by Ankur 21-12-2026: no fixed fee day). Courses saved earlier with a picked due day keep it until it is cleared. Days 29 to 31 fall on the last day of shorter months | Started 12th: due 12th of every month |
| BR-07 | Per class fee = rate x classes held in the period, from the start date on (trial classes before it are free); absent and cancelled classes are not charged (absent can be charged only if the teacher turns it on for that student) | 12 classes x Rs. 300 = Rs. 3,600 |
| BR-08 | Prepaid: a fee is due at the start of its period. Postpaid: due one period later. Monthly postpaid: January's fee is due on the due day in February. Full course postpaid: each part is due one month after the prepaid date. Per class postpaid: classes of a month are billed on the bill day (default 1st) of the next month. Per class prepaid: each class is charged on its date against the advance | Monthly Rs. 2,500 postpaid, due day 5: January fee due 05-02 |
| BR-09 | Per class prepaid: remind the teacher when the advance covers fewer than 2 classes | Rate Rs. 400, advance Rs. 600: reminder |
| BR-10 | Automatic attendance marks a class only between 5 minutes after its start and its end, only for a student with a saved place, and only when the phone is within 150 m of that place with a location accurate to 150 m or better | |
| BR-11 | A visit with no class scheduled at that time marks nothing. Two students at the same place are each marked only for their own class time | Birthday party at a student's home: no mark |
| BR-12 | Automatic attendance only marks "held", never absent. It never changes a class the teacher has already marked; a teacher's mark replaces an automatic one. An automatic mark the teacher has undone is not made again for that class | |
| BR-14 | Late payer: over fees due in the last 6 months, paid on average more than 7 days after the due date (at least 2 fees). Payments clear the oldest fee first (BR-03); a fee still unpaid counts up to today | Fees due 7th, paid 20th, 25th, 17th: about 14 days late, flagged |
| BR-15 | Often absent: in the last 30 days, 3 or more absences, or absent in 30% or more of at least 4 classes. Classes marked Off are not counted | 3 absent out of 6: flagged |
| BR-16 | Dues building up: two or more fees due and unpaid, or one unpaid with the next due within 3 days | November unpaid and December due on the 7th, checked on the 5th: flagged |
| BR-13 | Fee periods (months, parts, classes) before the "count fees from" date are treated as settled and not charged. Blank means from the start date | Started 01-09-2025, count from 01-12-2026: only December onwards is charged |
| BR-17 | A stopped (left or completed) course that is set to Active again becomes a new enrolment, starting today or on the picked start date if that is after the stop date. The stopped one keeps its history and any money still owed. The months in between are never charged. The student becomes active again | Stopped 20-03, started again 01-07: April to June not charged |
| BR-18 | Changing a running monthly or per class course's fee, fee type, prepaid/postpaid, due day or absent charging applies from a date the teacher picks (today by default). The old terms stay for earlier periods, shown on the student page as "earlier fee ... until". Classes marked on or after that date move to the new terms. A full course change applies to the whole course | Rs. 1,000 a month, due 12th, raised to Rs. 1,200 from 20-04: January to April stay Rs. 1,000, May is Rs. 1,200 |
| BR-21 | A moved class is one class. It shows in one box, at its new day and time, with "Moved from" and the old time (and day, if different), and is marked there. The old time shows nothing; it is kept in the data as "rescheduled" (not charged, not counted as absent). Moved again, it still shows once and names its first time. Undo move puts it back at its first time; once it is marked, that mark is undone first. Moving it back to its first time by hand does the same | Mon 20:00 moved to Mon 18:05: one box at 18:05, "Moved from 8:00 PM". Mon 17:00 moved to Tue 18:00: nothing on Mon, one box on Tue |
| BR-22 | A receipt can be corrected: amount, date, mode and note can change, no reason is asked; the receipt shows only the new details, the date of the correction and the old values are not kept. The date can be any day up to today | Receipt for ₹5,000 corrected to ₹4,500: it shows ₹4,500, with no mention of ₹5,000 |
| BR-23 | The class time reminder shows from the start of the class until 30 minutes after it ends, if a fee is due today or overdue, or a per class advance is running low (BR-09). It does not show for a class marked absent, called off or moved. An extra or moved-here class counts like any other | Class 5-6 PM, ₹2,500 due: shows 5:00 to 6:30 PM, or until paid |
| BR-24 | Payment date shifted to a new date: full months that end before it stay as they are; the days left over become one part fee, due on the new date (prepaid and postpaid alike); from then the full fee follows the new day of the month. Part fee = monthly fee x days / days in that fee month, rounded to a whole rupee, unless the teacher types another amount. Prepaid: the first full fee is due on the new date too. Postpaid: one month after it. Money already paid beyond the part fee counts for the next month | Rs. 3,100 a month, started 16-12, shifted to 01-01: Rs. 1,600 for 16 to 31 Dec due 01-01. January is due 01-01 (prepaid) or 01-02 (postpaid) |
| BR-25 | Break: no monthly fee from its first day until the restart date. If it begins inside a fee month, the days before it are charged by days (or an agreed amount) on that month's usual due date. The full fee starts again on the restart date, and that day becomes the payment day; the teacher can choose to stay on the old day, which adds a shift (BR-24). With no restart date, nothing is added until one is set. Fees from before the break stay due. A shift that falls inside a break has no effect. Full course parts keep their dates; per class fees follow the classes held | Pays on the 16th, off 16-02 to 15-03, back 16-03: February's fee is skipped, next fee 16-03. Back on 20-03 instead: fee on the 20th from then, or the days to 15-04 and then the 16th |
| BR-26 | Removed in 0.3.9 with FR-77. Was: commission as a share of each fee | |
| BR-27 | Removed in 0.3.9 with FR-77. Was: one-time commission | |
| BR-29 | On the student page fees and payments are one list. Under each fee are the payments that paid it, with date, mode and a menu (change fee it paid, correct, cancel). A payment that paid several fees shows under each with its part ("₹2,500 of ₹5,000"); money no fee has used yet is at the top as Advance; cancelled receipts are behind "Show cancelled". No payment is ever left out | ₹6,000 paid for two fees of ₹2,500: "₹2,500 of ₹6,000" under both, Advance ₹1,000 |
| BR-28 | A fee is named by its course and, on the next line, the first and last day it covers; a month name is not used. The days follow the student's own fee dates, and a part month after a payment date shift (BR-24) or before a break (BR-25) shows its real days. A per class fee shows the class date, a full course fee shows the part. In reports it is one line | Computer science, started 15-11: "From 15 Nov 2026 to 14 Dec 2026". Break from 25-12: "From 15 Dec 2026 to 24 Dec 2026" |
| BR-30 | The regular week shows the class days as set in the course, not what happened on one date: extra, moved, held, absent and called off classes do not change it. A student on a break stays in their place, greyed, with "On break" and the restart date if known. A course not started yet shows "Starts" and the date. Students who left or completed are not listed. A fee change from a later date does not list the class twice | Mon 5 PM moved to Tue 6 PM for one week: the regular week still says Monday 5 PM |
| BR-34 | A change made in the regular week applies from today, or from tomorrow if today's class of that course is already marked, or from the start date of a course not started yet. Earlier days keep the old times. Fees, payment dates, breaks and marked classes do not change. A course has one class a day (FR-11). Days running out under an old fee (BR-18) are changed in the course | Mon 5 PM held today, then changed to 6 PM: today stays 5 PM Held, next Monday is 6 PM |
| BR-35 | When a regular class changes, coming dates already moved or called off stay so, for the class of the same week. A date moved to what becomes the regular day and time is an ordinary class again. When the regular class is removed, its called off dates go and a moved class stays where it was put | Mon 28-12 set to No class, then Monday 5 PM changed to Tuesday 6 PM: Tue 29-12 is No class |
| BR-31 | A course with no fixed fee never has anything due and gives no fee reminders. Each payment for it becomes a paid fee of the same amount, named "Received" and the date. It never pays the fee of another course and is never shown as advance. A payment counts for such a course when the teacher picked it, or when the student has no course with a fixed fee. Changing to or from a fixed fee follows BR-18 | Tutorial pays 1,800 on 02-12 and 2,250 on 21-12: two paid fees, nothing due |
| BR-32 | A monthly tutorial course can have its own fee for the first month. On a new course it is filled in as half of the monthly fee, in whole rupees; the teacher can change it. Empty = the full fee; 0 = "No fee" for that month. Every later month is the full fee unless changed (BR-33). A fee change or a restart does not start a new first month. If the payment date is shifted during the first month, the left-over days are worked out from the first month's fee and can be changed | 2,500 a month: first month 1,250, then 2,500 |
| BR-33 | For a monthly course through a tutorial, the fee of any one month can be changed from the student page. Only that month changes. 0 shows as "No fee". The amount stays with its month when the start date is corrected, and when the monthly fee changes later (BR-18). Money already paid above the new amount goes to the next fees or becomes advance | 2,500 a month, February changed to 1,000: January and March stay 2,500 |
| BR-37 | Each tutorial course says who collects the fee. "I do": the fee is what the parent pays, and a new monthly course starts with half of the first month as commission owed from the start date, which can be changed or left empty. "The tutorial": the fee is what the teacher gets (BR-31 to BR-33) and nothing is owed. Courses saved before 0.3.14 count as "The tutorial" until changed. Commission never changes the student's fees or dues. When the tutorial's name is corrected the unpaid commission follows it. Deleting a course or student removes unpaid commission; paid commission stays | Fee 2,500, I collect: due 2,500, commission 1,250 to pay |
| BR-38 | Teacher collects: parent paid = payments; got = payments less all commission entered, paid or not, never below 0. Tutorial collects: for each month the teacher has been paid in full, the tutorial kept the usual fee less the teacher's amount; parent paid = payments + kept; got = payments. With no fixed fee (BR-31) the kept part is not known, so parent paid shows only what was received | Tutorial collects 2,500, pays 1,250: parent paid 2,500, commission 1,250, got 1,250 |
| BR-39 | From = the first check that finds the phone at the place, from 20 minutes before the class. To = the first check that finds it away, up to 90 minutes after the end. Checks run about every minute, every 3 minutes in the middle of a class. Passing by before the class does not count, and a short trip out during the class does not end it. Two classes at one place without leaving: the first ends at its scheduled end, the next starts at its scheduled start. A time that is not known is left empty, never guessed. Only held classes have times, also when the teacher marked them by hand. Times change no fee and no "hours taught" | Class 4:00 to 5:00, reached 4:03, left 5:12: "From 4:03 PM to 5:12 PM" |
| BR-36 | When a payment with a chosen month sits on a later fee while an older one is due, the student page says so above Fees and payments and offers "Put in date order". It first shows how Due now changes, then clears the chosen months of that student, so the first payment pays the oldest fee, and so on. Nothing changes until the teacher taps it, as the month may be chosen on purpose. Not offered to a student with more than one course | Paid 06-08, 06-09, 05-10, 03-11 and 07-12, fees from 3 Jul: after the tap they pay July to November and nothing is due |
| BR-20 | When collecting, the teacher can choose which fee the payment is for ("Paid for"); it starts on the oldest unpaid fee. A chosen payment pays that fee, then the next fees of the same course; anything left joins the oldest-first rule. If other payments already paid the chosen fee in full, the payment goes by the oldest-first rule instead. The choice stays with its month after a fee change (BR-18), and is dropped when a course with no fixed fee gets one. The choice can be changed later from the payment ("Paid for"); amount and date do not change. Each fee lists the date it was paid, and each payment lists the fees it paid | Joined 06-08, Aug settled outside the app. Payment of 14-09 marked for Sep pays Sep; Aug stays due until recorded |
| BR-19 | A full course stopped early (left, completed or student left) does not charge parts that start after the stop date. Parts already due stay due (decided by Ankur 21-12-2026) | 3 parts from 12-01, stopped 20-02: parts 1 and 2 charged, part 3 not |
| BR-05 | A student can be in more than one course at the same time | Tally and MS Office together |

Rounding rule: whole rupees.
Numbering rule: see BR-01.
Financial year: April-March.
GST: not charged. Not GST registered for tuition (confirmed 19-12-2026).

## 5. Workflows

### 5.1 Admission to completion

```mermaid
stateDiagram-v2
    [*] --> Enquiry
    Enquiry --> Active: admitted
    Enquiry --> Closed: not interested
    Active --> Completed
    Active --> Left
    Completed --> [*]
```

## 6. Reports

| ID | Report | Filters | Output | Who uses it |
|---|---|---|---|---|
| RP-01 | Fee collection | Date range, mode, course | Screen, PDF, Excel | Owner |
| RP-02 | Dues | Course, days late | Screen, PDF | Owner |
| RP-03 | Classes taken | Student, month | Screen, PDF | Owner |
| RP-04 | Students | Status, course | Screen, Excel | Owner |

## 7. Non-functional requirements

| Area | Requirement |
|---|---|
| Platform | Android 8.0 and above, phones |
| Performance | App opens in under 1.5 seconds; lists of 1,000 students scroll smoothly |
| Look | Material 3 design, smooth screen transitions and animations, several themes |
| Security | App lock; data stays on the phone, except the backup file the teacher sends to their own Google Drive (FR-67). The app can only see files it created in Drive |
| Backup | Manual backup any time, automatic daily backup (FR-65), daily Google Drive backup (FR-67) |
| Data protection | Student and parent contact details are kept only for running classes. A student's data can be deleted on request; receipts are kept for accounts with the name only |
| Language | English (Hindi later if wanted) |
| Printing | Reports as PDF (A4) |

## 8. Integrations

| System | Purpose | Method | Who provides access |
|---|---|---|---|
| Google Drive | Backup (FR-64) | Android share screen | Phone's Google account |
| Google Drive | Daily backup (FR-67) | Google sign-in (drive.file permission) and Drive REST API | Teacher's own Google account; Goel Infosys sets up a free Google Cloud OAuth client once |

## 9. Data migration

None. No existing student list (confirmed 19-12-2026). Data is entered fresh.

## 10. Assumptions and constraints

- Free tools only, fit for commercial use: Kotlin, Jetpack Compose, Room (SQLite), all Apache 2.0.
- No paid code signing certificate. Android does not need one: the APK is signed with our own free keystore. The keystore must be backed up, as updates are impossible without it.
- APK and Play Store bundle (AAB) are built automatically by GitHub Actions on every release.
- Free and open source under the Apache 2.0 licence. Source on GitHub (Goel-Infosys/tuition-manager, public). Published free on Google Play (one-time developer account fee USD 25). No paid version.
- Automatic attendance needs "Allow all the time" location permission. Google Play asks for a declaration and a short video for background location before release.
- Internet is used only for the Google Drive backup the teacher turns on (FR-67). Google sign-in comes from Google Play services (free, Android SDK licence); this is the one exception to "no Play Services".
- From and to times (BR-39) need a service with a visible notification, because Android gives a closed app a location only a few times an hour. Android lets a closed app start it only when its battery use is set to Unrestricted. Without that, classes are still marked, but times are recorded only if the app is opened around the class.
- Android may delay background checks (battery saver), so an automatic mark can arrive up to about 15 minutes late or be missed; the teacher can always mark by hand.

## 11. Open questions

| # | Question | Asked to | Answer | Date |
|---|---|---|---|---|
| 1 | Only Ankur on one phone, or staff on other phones too (needs cloud sync)? | Ankur | Only Ankur, one phone, offline | 19-12-2026 |
| 2 | Courses offered and how fees are charged? | Ankur | Product is for any subject. Fee types: monthly, full course, per class (Ankur, 19-12-2026); monthly is the default | 19-12-2026 |
| 3 | Is the institute GST registered? Should receipts show GST? | Ankur | No and no | 19-12-2026 |
| 4 | Institute name and logo for receipts and certificates | Ankur | Set by each user in settings (FR-61) | 19-12-2026 |
| 5 | Any existing student list to import? | Ankur | No | 19-12-2026 |
| 6 | Own use only, or sell to other institutes later? | Ankur | For tuition teachers in general | 19-12-2026 |
| 10 | Per class fee: is a class charged when the student is absent without notice? | Ankur | Not charged. The per-enrolment switch stays, off by default | 19-12-2026 |
| 9 | Free, free with paid Pro, or paid? Play Store or direct APK? | Ankur | First: free now, Pro later. Changed same day: fully free, open source Apache 2.0, no Pro | 19-12-2026 |
| 11 | Prepaid or postpaid? | Ankur | Both, chosen per enrolment, for all fee types | 19-12-2026 |
| 13 | Tutorial commission: one time or a share of every fee? Who collects the fee from the parent? | Ankur | First answer: only the tutorial's name and the teacher's own fee. Changed on 28-12-2026: both can collect, and commission is tracked (FR-84, FR-85) | 24-12-2026 |
| 14 | For a tutorial student, is every month after the first the full fee? | Ankur | Usually, but a smaller amount is possible in any month, so each month can be changed (BR-33) | 24-12-2026 |
| 12 | Location attendance: two children at one place; visits for events | Ankur | Marked by each child's own class time; visits outside class time mark nothing | 19-12-2026 |
| 8 | WhatsApp alerts to parents? Receipts sent to parents? | Ankur | No. Receipts only for own record; most payments in cash | 19-12-2026 |
