# Test Plan and Report

| | |
|---|---|
| Project | Tuition Manager (Android) |
| Version | 0.1 |
| Last updated | 19-12-2026 |

## 1. What is tested

All M and S requirements in srs.md, the fee rules BR-01 to BR-07, backup and restore, and every theme.

## 2. Test environment

| Item | Value |
|---|---|
| Phones | Ankur's phone [model, Android version]; one low-end Android 8/9 phone or emulator |
| Builds | Debug APK from CI; release bundle through Play internal testing |

## 3. Functional test cases

| ID | Test | FR / BR | Expected | Result |
|---|---|---|---|---|
| TC-01 | Monthly fee, joined 12th | BR-06 | Due on 12th each month | |
| TC-02 | Per class fee, 12 held, 2 absent, 1 cancelled, rate Rs. 300 | BR-07 | Rs. 3,600 due (absent not charged by default) | |
| TC-03 | Full course fee in 3 parts | FR-30 | Three dues on agreed dates | |
| TC-04 | Payment Rs. 1,500 against dues of 1,000 and 1,000 | BR-03 | First cleared, Rs. 500 against second | |
| TC-05 | Cancel a receipt | BR-02 | No reason asked. Shows as cancelled, due comes back | |
| TC-06 | Record a payment, then look at the student page, Fees > Payments, a payment's dialogs and the Fees collected report (screen, PDF, Excel) | BR-01, FR-32 | No receipt number anywhere | |
| TC-07 | Schedule clash | FR-12 | Warning shown | |
| TC-08 | Backup, uninstall, reinstall, restore | FR-64 | All data and settings back | |
| TC-09 | Every screen in every theme | FR-62 | Readable, no hard-coded colours (screenshot test in CI) | |
| TC-10 | Monthly postpaid, due day 5 | BR-08 | January fee due 05-02 | Automated |
| TC-11 | Per class prepaid, advance less than 2 classes | BR-09 | Reminder "advance running low" | Automated |
| TC-12 | Two siblings, same home, 4-5 PM and 5-6 PM, phone there at 4:30 and 5:10 | BR-11 | First marked at 4:30, second at 5:10 | Automated |
| TC-13 | Phone at a student's home at 8 PM with no class | BR-11 | Nothing marked | Automated |
| TC-14 | Class already marked absent, phone at the place | BR-12 | Stays absent | Automated |
| TC-15 | Auto attendance on a real phone with battery saver on | FR-23 | Marked within about 15 minutes, or teacher marks by hand | |
| TC-17 | Existing student started 01-09-2025, monthly postpaid Rs. 5,000, count fees from 01-12-2026 | BR-13 | Nothing due today; first due 07-01-2027 | Automated |
| TC-18 | Install schema 1 build, add data, install schema 2 build | DB-01 | Data kept, app opens | |
| TC-19 | Turn on Drive backup, pick account, allow | FR-67 | Folder "Tuition Manager backups" created with one file; last backup time shown | |
| TC-20 | Back up now 9 times | FR-67 | Only the newest 7 files left in Drive | |
| TC-21 | Fresh install, sign in, Restore from Drive, pick newest | FR-67 | All students, classes and payments back | |
| TC-22 | Drive backup on, phone offline at backup time | FR-67 | Backup runs when the phone is next online | |
| TC-23 | Student details: tap Address, Notes; Course: tap fee amount; Payment: tap amount | S-forms | Field and Save stay visible above the keyboard | |
| TC-24 | Fees due 7th, paid 13, 18 and 10 days late | BR-14 | Shown as late payer | Automated |
| TC-25 | 3 absent of 6 classes in 15 days; 1 of 5; 5 absences 40 days ago | BR-15 | Flagged; not flagged; not flagged | Automated |
| TC-26 | Two months unpaid; one unpaid with next due in 2 days / in 18 days | BR-16 | Flagged; flagged; not flagged | Automated |
| TC-27 | December with payments, held/absent/off classes, one new student | FR-70 | Figures match; change from November in % | Automated |
| TC-28 | Add a 4th student after 3 from the same school | FR-68 | School, class, board filled in | |
| TC-29 | Tap Paid on a fee reminder on Home | FR-69 | Payment sheet opens with the due amount | |
| TC-30 | Edit a course's days, then open a past day of last week in Timetable | FR-11 | No crash; last week shows the old days only, this week the new ones | Automated (engine) |
| TC-31 | Open an older install whose course was edited before v0.2.2 | FR-11 | Past weeks show each class once; repaired on start | Automated (engine) |
| TC-32 | Set a student with a running monthly course to Left, owing one month | FR-03, FR-33 | Message "Their course is stopped too"; no more classes or fees; still on Dues as "(left)" | |
| TC-33 | Leave yesterday's class unmarked; open Home | FR-71 | Shown under Not marked yet with yesterday's date; one tap marks it and it leaves the list | Automated (engine) |
| TC-34 | Add a new student and save | S-06 | Add course opens; Back shows the student's profile | |
| TC-35 | Android 13+, reminders on, notifications not yet allowed; open the app | FR-34 | Android asks to allow notifications | |
| TC-36 | Course stopped 20-03 with March unpaid; set Active again on 01-07 | BR-17 | New course from 01-07; March still due; April to June not charged; student active again | Automated (engine) |
| TC-37 | Tap "I'm here" right after driving to a student (no fresh fix in 25 s) | FR-23 | Not saved from a fix older than 2 minutes; "Could not find your location" | |
| TC-38 | Location allowed as Approximate only; tap "I'm here" | FR-23 | Android asks for precise; if refused, message and the app's settings page open | |
| TC-39 | Automatic attendance on, location Approximate only; open Settings | FR-23 | Red warning with "Open app settings"; goes away on return once precise is on | |
| TC-40 | Monthly Rs. 1,000 due 12th, paid Jan to Apr; raise to Rs. 1,200 from 20-04 | BR-18 | Jan to Apr stay paid; May due Rs. 1,200; profile shows "earlier fee Rs. 1,000 a month until 19-04" | Automated (engine) |
| TC-41 | Tap Save payment twice quickly | D2 | One payment, one receipt | |
| TC-42 | Tap Held twice quickly; and mark Absent while auto attendance is checking | E1, BR-12 | One class row; the teacher's mark stays | |
| TC-43 | Delete a course with marked classes and a payment | FR-15 | Course, classes and fees gone; payment shows as advance | |
| TC-44 | Delete a student with one receipt | FR-05 | Student gone from lists; receipt still in Payments under their name; tapping it opens nothing | |
| TC-45 | Monthly course starting 12th; per class course with a trial class before the start date | BR-06, BR-07 | Fees due on the 12th each month; the trial class is not charged | Automated (engine) |
| TC-47 | Monthly from 12-01. Payment of 22-02 marked for Feb, payment of 24-03 not marked | BR-20 | Feb paid by the 22-02 payment; the 24-03 payment pays Jan; Mar due. A payment marked for Mar worth two months pays Mar and Apr | Automated (engine) |
| TC-48 | Tap "I'm here: save this place" with location off, with permission refused twice, and with only approximate location | FR-71 | Each case shows a message on the course card with a button (Turn on location / Open settings) and Try again; never nothing | Manual |
| TC-49 | Mobile pasted as "+91 98765 43210" or "098765-43210" | FR-01 | Saved as 9876543210 | Automated |
| TC-50 | Restore a damaged file, a backup from a newer app, then a good backup, then Undo last restore | FR-64 | First two refused with a clear message and nothing changed; good one replaces data; Undo puts back the data from before | Manual |
| TC-51 | Course start date moved from 01-12 to 15-12 | FR-10 | No classes listed before 15-12 | Manual |
| TC-52 | Move Monday 17:00 class to Tuesday 18:00, then Undo move | FR-20, BR-21 | Nothing on Monday; Tuesday shows the class to mark with "Moved from" Monday; Undo move puts it back on Monday | Automated |
| TC-53 | Add extra class for a course on a past day | FR-21 | Shows on that day unmarked and under Not marked yet; Held charges it under per class fee | Manual |
| TC-54 | Correct a receipt amount; open the dialog without changing anything; try a date in another financial year | FR-35, BR-22 | Amount changes, no reason asked, nothing on the receipt mentions the edit or the old amount, the teacher's own note stays; Save stays off until something changes; the date is accepted | Automated (note text) + manual |
| TC-55 | Save each report as PDF and Excel | RP-01 to RP-04 | Files open in a PDF viewer and in Excel / Google Sheets, totals match the screen | Manual (Excel writer checked with openpyxl) |
| TC-56 | Student with birthday today, photo set; back up and restore | FR-01, FR-60 | Home shows the birthday; photo comes back after restore | Manual |
| TC-57 | Class 17:00 to 18:00, fee due: look at Home at 16:59, 17:00, 18:29 and 18:30 | FR-72, BR-23 | Reminder on top of Home from 17:00 to 18:29 only; appears without reopening the app | Automated (engine, Home screenshot) + manual |
| TC-58 | During the class mark it Held, Absent, No class or move it; collect the fee | FR-72, BR-23 | Stays for Held; goes for the others and once paid | Automated (engine) + manual |
| TC-59 | Open Fees on the Payments tab, go Home, tap Due now | FR-60, FR-33 | Fees opens on Dues, one line per student; the total there matches Home | Automated (Home screenshot test, opening) + manual |
| TC-60 | Students with different start dates, one with a later fee change, one with no course, two on the same date | FR-73 | Newest start first; the fee change does not move the student; no course uses the joining date; same date by name | Automated |
| TC-61 | Monthly Rs. 3,100 from 16-12, payment date shifted to 01-01, prepaid and postpaid | FR-74, BR-24 | Rs. 1,600 for 16 to 31 Dec due 01-01 in both; January due 01-01 prepaid, 01-02 postpaid; then the 1st of every month | Automated |
| TC-62 | Full December fee paid on 16-12, then shift to 01-01 | BR-24 | The rest of the payment counts for January | Automated |
| TC-63 | Shift with a typed amount; a second shift; shift to the 31st; fee change before, on and after the shift | BR-18, BR-24 | Typed amount kept; second counts from the first; short months use the last day; no days charged twice | Automated |
| TC-64 | Break from a payment date for one month, back on the same date; break inside a month, back on another date, and staying on the old day | FR-75, BR-25 | Month skipped; days before the break charged; fee follows the new day, or a part fee and then the old day | Automated |
| TC-65 | Break without a restart date, then Not coming back, then the course started again | FR-75, BR-17, BR-25 | No fees or classes added in the break; old dues stay; student moves to Left; the new start is charged from its date | Automated (database test in CI) |
| TC-66 | Update a phone from version 0.3.2 to 0.3.3 | DB-01 | All data kept, app opens | |
| TC-67 | Course with a tutorial name, then a fee change, a stop and a restart; a direct student | FR-76 | Name stays on the running course; nothing shown for the direct student | Automated (database test in CI) |
| TC-68 | Update a phone that has commission details saved by 0.3.8 | FR-76, DB-01 | Students, fees and payments unchanged; tutorial name still shown; no Commission tab | Automated (fees, in CI) + manual |
| TC-71 | Update a phone from version 0.3.3 to 0.3.6 | DB-01 | All data kept, every course direct | Automated (schema 5 to 7, in CI) + manual |
| TC-72 | Monthly course from 15-11; look at the student page, Collect, Change fee it paid, Fees > Payments and the Fees collected report (screen, PDF, Excel) | BR-28 | Course name and "From 15 Nov 2026 to 14 Dec 2026" everywhere, no month name; nothing cut off in the PDF | Automated (engine) + manual |
| TC-73 | Student page with a part payment, one payment for two fees, an advance and a cancelled receipt | BR-29 | One section "Fees and payments"; each payment under the fee it paid, advance on top, cancelled ones after tapping Show cancelled; the menu works from each payment | Automated (list) + manual |
| TC-74 | Move a 20:00 class to 18:05 on the same day, then mark it Held | FR-20, BR-21 | One box at 6:05 PM with "Moved from 8:00 PM", on Home and Timetable; nothing at 8:00 PM; Held stays on that box | Automated |
| TC-75 | Move a class twice, including one moved twice before v0.3.7, then Undo move | FR-20, BR-21 | One box naming the first time; Undo move puts it back there | Automated |
| TC-76 | Undo a move after the class was marked | BR-21 | The mark is undone first, then Undo move shows, so the class is never there twice | Automated |
| TC-77 | Open a student with classes held in several months | FR-22 | Every held date shows under its month; a tap on the month lists times, absent and no class | Automated + manual |
| TC-78 | Classes on some days, two on the same day; open Timetable, Every week | FR-78, BR-30 | All seven days Monday to Sunday, classes in time order, days without classes say "No classes", + on every day | Automated (engine, screenshot) |
| TC-79 | One course on a break with a restart date, one without, one whose break is over | BR-30 | "On break, back 18 Jan"; "On break"; no note | Automated (engine) |
| TC-80 | Change a course's days; add a course starting next week; change a fee from a later date | BR-18, BR-30 | Only the new days; "Starts" with the date; the class listed once | Automated (engine) |
| TC-81 | On By date pick another day, switch to Every week and back; tap a class in Every week, then Open student | FR-78 | The picked day is still selected; the student page opens | Manual |
| TC-82 | New monthly course through a tutorial, fee 2,500; then a fee change to 3,000 | FR-79, BR-32 | First month filled in as 1,250 and can be typed over; later months 2,500, then 3,000 | Automated (engine, database) + manual |
| TC-83 | Tutorial course with no fixed fee: two payments on one day, one later; a second course with a monthly fee | FR-79, BR-31 | Nothing due, no advance; each payment is its own paid fee; the monthly course is paid only by its own payments | Automated (engine, database, screenshot) |
| TC-84 | Change a course from a fixed fee to no fixed fee and back | BR-18, BR-31 | Earlier fees stay; money received before does not pay the new fee | Automated (database) |
| TC-85 | Monthly tutorial course: change one month from the student page, then change the monthly fee from a later date | FR-79, BR-33 | Only that month changes and keeps its amount; 0 shows "No fee"; no pencil for direct students | Automated (engine, database, screenshot) + manual |
| TC-86 | In Every week change a class's time, move it to another day, add one on two days, remove one | FR-80, BR-34 | The page shows the new week at once; last week in By date keeps the old times; fees and payment dates unchanged | Automated (database) + manual |
| TC-87 | Mark today's class Held, then change its weekly time | BR-34 | Today keeps one box, Held at the old time; the new time starts next week; the message says from which date | Automated (engine, database) |
| TC-88 | Add a class over another student's; add on a day the course already has; end after midnight | FR-12, FR-80 | Clash warning, can still be saved; that day cannot be picked; Save stays off | Automated (engine, database) + manual |
| TC-89 | Every week: tap a class, One date; set one date to No class, move another, undo both | FR-81 | Only those dates change in By date and on Home; the page says Off or Moved with the date for the next one; Undo puts them back | Automated (database, screenshot) + manual |
| TC-90 | With one date off and one moved, change the regular day and time; move a date to 6 PM, then change the week to 6 PM; remove the class | BR-35 | No class shows twice; the off date stays off; the moved one stays moved, or is an ordinary class when it matches | Automated (database) |
| TC-91 | Rs. 2,500 a month from 03-07, postpaid; five payments, the first two marked for December and January; open the student page and tap Put in date order | BR-36 | Note shown; the dialog says due goes from Rs. 5,000 to Rs. 0; payments then pay July to November; the note goes. No note without chosen months or with two courses | Automated (engine, database, screenshot) + manual |
| TC-92 | Two payments marked for the same month; one payment for two months next to one marked for the second | BR-20 | The second goes to the oldest due; the marked month keeps its own payment, the rest goes to the month after | Automated (engine) |
| TC-93 | Payment marked for a month, then the fee changes from before it; no fixed fee changed to a monthly fee | BR-18, BR-20 | The mark stays on its month; money received earlier pays the oldest month | Automated (database) |
| TC-94 | Students of every status; look at the count on top and on the status buttons, also while searching | FR-82 | Active count matches; numbers stay the same while searching or filtering | Automated |
| TC-95 | Filter by Fee due, Paid in advance, Nothing due, and by course, alone and together; then Clear | FR-82 | Only matching students; the line shows "2 of 5"; Clear brings everyone back | Automated |
| TC-96 | Pick each order; close and open the app | FR-83 | List in that order; the order is still chosen, filters are off | Automated (order) + manual |
| TC-97 | Unpaid commission for three students of two tutorials; mark one paid, undo, correct a tutorial's name, delete a student | FR-84, BR-37 | Listed by tutorial with totals; fees and dues do not change; the unpaid part follows the name; the paid one stays | Automated (database, screenshot) |
| TC-98 | One student whose fee the teacher collects and one whose fee the tutorial collects | FR-85, BR-38 | Parent paid, commission and got add up for both | Automated (engine, database) |
| TC-99 | New course with a tutorial: switch between I do and The tutorial | BR-37 | I do: full fee and half as commission. The tutorial: half as the first month's fee, no commission box | Manual |
| TC-46 | Full course in 3 parts from 12-01, stopped 20-02 | BR-19 | Parts 1 and 2 charged, part 3 not | Automated (engine) |
| TC-16 | Reminder at 9 am with notifications allowed / denied | FR-34 | Shown / silently skipped | |
| TC-100 | Reach at 4:03 for a 4:00 to 5:00 class, leave at 5:12 | FR-86, BR-39 | From 4:03 PM to 5:12 PM; early and late arrival, passing by, a short trip out and lost location handled | Automated |
| TC-101 | Two classes at one place, one after the other | BR-39 | First ends and second starts at the scheduled time if the teacher stayed; real times if they left in between | Automated |
| TC-102 | Phone closes the app during a class | BR-39 | From time kept; To recorded if seen leaving, else empty | Automated |
| TC-103 | Undo an automatic mark, then the next check runs | BR-12 | Not marked again; the teacher can still mark it | Automated (database) |
| TC-104 | Real phone, battery Unrestricted, app closed, drive to a class and leave | FR-86 | Notification during the class; both times right within about 2 minutes |  |
| TC-105 | Real phone, battery Optimised | FR-86 | Class marked as before; the notification says times were not recorded; Settings shows how to allow it |  |

## 4. Database and data tests

| ID | Test | Expected | Result |
|---|---|---|---|
| DB-01 | Migration from every released schema | No data lost | |
| DB-02 | Two payments saved at the same moment | Internal numbers unique, no gap | |

## 4a. Automated tests

FeeEngine and ScheduleEngine have unit tests for every BR above. Room DAOs and migrations have instrumented tests. CI runs unit tests and lint on every push.

## 5. Other checks

| Check | Target |
|---|---|
| Cold start | Under 1.5 seconds on a mid-range phone |
| Scroll | 1,000 students, no dropped frames |
| Animation off | Works with system animations turned off |

## 5a. Review checks

Per ai-review.md: self-check on every change, independent review before each release.

## 6. Defects

| # | Found in | Description | Status |
|---|---|---|---|

## 7. Summary

[Filled at release.]
