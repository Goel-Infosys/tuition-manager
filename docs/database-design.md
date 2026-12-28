# Database Design

| | |
|---|---|
| Project | Tuition Manager (Android) |
| Database | Room over SQLite, file tuition.db |
| Version | 0.10 (schema version 9) |
| Last updated | 28-12-2026 |

Common columns on every table: `id` TEXT UUID primary key, `created_at` and `updated_at` TEXT (UTC ISO 8601), `is_deleted` INTEGER 0/1. Money is INTEGER paise. Dates are TEXT YYYY-MM-DD, times TEXT HH:MM (local).

## 1. Entity relationship diagram

```mermaid
erDiagram
    student ||--o{ enrolment : has
    course ||--o{ enrolment : "taught in"
    enrolment ||--o{ schedule_slot : "meets on"
    enrolment ||--o{ class_session : has
    enrolment ||--o{ commission : "owed for"
    tutorial ||--o{ commission : "owed to"
    enrolment ||--o{ month_fee : "one month's own fee"
    enrolment ||--o{ fee_shift : "payment date moved"
    enrolment ||--o{ course_break : "on break"
    enrolment ||--o{ fee_due : "charged by"
    tutorial |o--o{ enrolment : "sent by"
    student ||--o{ payment : pays
    course ||--o{ syllabus_topic : has
    enrolment ||--o{ topic_progress : tracks
    syllabus_topic ||--o{ topic_progress : ""
    enquiry |o--o| student : "becomes"
```

## 2. Tables

### student
| Column | Type | Notes |
|---|---|---|
| name | TEXT | Required |
| mobile, parent_mobile | TEXT | Optional |
| school_college, class_year, board | TEXT | Optional |
| address, notes | TEXT | Optional |
| photo | TEXT | Optional. File name in files/photos (resized to 512 px). Schema 4 |
| birthday | TEXT | Optional date of birth. Home shows birthdays today. Schema 4 |
| joined_on | TEXT | Date |
| status | TEXT | active / completed / left |

### course
| Column | Type | Notes |
|---|---|---|
| name | TEXT | e.g. "Python - Class 11" |
| level | TEXT | Optional |
| default_fee_type | TEXT | monthly / full_course / per_class |
| default_amount_paise | INTEGER | Monthly fee, full course fee, or rate per class |
| is_active | INTEGER | |

### enrolment
| Column | Type | Notes |
|---|---|---|
| student_id, course_id | TEXT | FK, RESTRICT |
| fee_type | TEXT | MONTHLY, FULL_COURSE, PER_CLASS, or NOT_FIXED with amount_paise 0 (BR-31) |
| amount_paise | INTEGER | Agreed amount for this student (discount allowed) |
| instalments | INTEGER | Full course only: number of parts, 1 = paid at once |
| due_day | INTEGER | Monthly: day of month (BR-06) |
| billing | TEXT | PREPAID / POSTPAID (BR-08) |
| charge_absent | INTEGER | Per class: charge when student absent without notice (open question 10) |
| mode | TEXT | home / teacher_place / online |
| start_on, end_on | TEXT | end_on optional |
| status | TEXT | active / completed / left |
| place_lat, place_lng | REAL | Student's place for automatic attendance, saved by the teacher. Only these two numbers are kept; no location history |
| auto_attendance | INTEGER | Per enrolment on/off (FR-23) |
| place_saved_at | TEXT | When the place was saved (UTC), shown on the student page. Schema 2 |
| fees_from | TEXT | Date; periods before it are not charged (BR-13). Null = from start_on. Schema 2 |

| tutorial_id | TEXT | Tutorial the course came through (FR-76). Null = direct. No foreign key in SQLite, so adding it did not rebuild the table. Schema 6 |
| commission_share, commission_once_paise, commission_key | INTEGER, INTEGER, TEXT | Not used since 0.3.9 (commission removed). Old values are left as they are. Schema 6 |
| first_month_paise | INTEGER | The teacher's fee for the first month of a monthly tutorial course (BR-32). Null = same as every month. Schema 7 |
| collected_by | TEXT | Who gets the fee from the parent: me or tutorial (BR-37). Null = direct student, or a course saved before 0.3.14 (counts as tutorial). Schema 8 |

### commission
What the teacher owes or paid a tutorial for one student (FR-84). Schema 8. Columns: student_id, enrolment_id, tutorial_id TEXT (foreign keys, indexed), amount_paise INTEGER, owed_on TEXT, paid_on TEXT (null = unpaid). Not related to the old commission_payment table, which stays unused.

### month_fee
The fee of one month when it is not the usual one (BR-33). Schema 7. Columns: enrolment_id TEXT (foreign key, indexed), period_on TEXT (the day that month's fee starts), amount_paise INTEGER. The first month is kept in enrolment.first_month_paise instead.

### tutorial
Tutorials that send students (FR-76). Schema 6. Column: name TEXT.

### commission_payment
Not used since 0.3.9: never read or written. Rows saved by 0.3.4 to 0.3.8 stay. Kept, with the enrolment columns above, so the update needs no migration and no table is rebuilt. Schema 6.

### fee_shift
Payment date shifts of a monthly course (BR-24). Schema 5.

| Column | Type | Notes |
|---|---|---|
| enrolment_id | TEXT | FK |
| on_date | TEXT | New payment date; its day of the month is used from then on |
| part_paise | INTEGER | Fee agreed for the days left over. Null = worked out by days |

### course_break
Breaks in a course (BR-25). Schema 5.

| Column | Type | Notes |
|---|---|---|
| enrolment_id | TEXT | FK |
| from_date | TEXT | First day of the break |
| back_on | TEXT | Restart date. Null = not known yet |
| part_paise | INTEGER | Fee agreed for the days of the running month before the break. Null = worked out by days |

### schedule_slot
| Column | Type | Notes |
|---|---|---|
| enrolment_id | TEXT | FK |
| weekday | INTEGER | 1 = Monday ... 7 = Sunday |
| start_time, end_time | TEXT | HH:MM |
| valid_from, valid_to | TEXT | So a time change does not rewrite history. New course: from its start date. Changed days: old slots end the day before today (or the start date, if later), new ones start then. Days set and corrected the same day are replaced (is_deleted). Data saved before v0.2.2 is repaired on start (TuitionRepository.repairData) |

### class_session
| Column | Type | Notes |
|---|---|---|
| enrolment_id | TEXT | FK |
| on_date, start_time, end_time | TEXT | |
| status | TEXT | held / absent / cancelled / rescheduled (moved, BR-21) / planned (an extra or moved class not marked yet; shown as unmarked) |
| is_extra | INTEGER | Added outside the schedule (FR-21) |
| marked_by | TEXT | teacher / auto (BR-12). A removed row, or an extra class back to planned, that says auto is an automatic mark the teacher undid |
| arrived_at, left_at | TEXT | HH:MM, when the teacher reached and left the student's place (BR-39). Null = not recorded, or not left yet. Held classes only. Schema 9 |
| note | TEXT | What was taught. A class moved away says "moved to <date> <time>"; the class at the new time has "moved:<old session id>", which it keeps if it is moved again. ScheduleEngine.linkMoves follows these links so a moved class shows once |

Only marked classes, extra classes and moved classes are stored. Unmarked scheduled classes are worked out by ScheduleEngine.

### Fee charges (not a table)
Charges are worked out by FeeEngine from the enrolment (fee type, billing, amount, due day, parts), its fee_shift and course_break rows, and the class marks. Nothing is stored, so changing prepaid/postpaid or a due day needs no data change. A later waiver table can be added if discounts after enrolment are needed.

### payment
| Column | Type | Notes |
|---|---|---|
| receipt_no | TEXT | Unique, e.g. 2026-27/0001 (BR-01). Internal, never shown; kept so older backups restore |
| fy, seq | TEXT, INTEGER | Financial year at the time of recording and number inside it, not changed when the date is corrected; next number = max(seq) + 1 in the same transaction |
| student_id | TEXT | FK |
| enrolment_id | TEXT | Optional. With for_period: the course the payment is for (BR-20). If empty, applied oldest due first across enrolments (BR-03) |
| for_period | TEXT | Optional. Start of the fee period (month, part or class date) the payment is for (BR-20). Can be changed later; nothing else on a receipt changes |
| paid_on | TEXT | Date |
| amount_paise | INTEGER | > 0 |
| mode | TEXT | cash / upi / bank |
| note | TEXT | |
| cancelled_on, cancel_reason | TEXT | cancelled_on is set instead of deleting (BR-02). cancel_reason is not used since 0.3.6; older rows keep theirs, not shown |

### Not built yet
syllabus_topic, topic_progress, enquiry, test_mark: added with a migration when FR-13, FR-40 and FR-50 are built.

## 2a. Migrations

| Version | Change | How |
|---|---|---|
| 1 | First schema | - |
| 2 | enrolment.place_saved_at, enrolment.fees_from | Room AutoMigration (new nullable columns) |
| 3 | payment.for_period (BR-20) | Room AutoMigration (new nullable column). Old payments keep the oldest-first rule |
| 4 | student.birthday, student.photo | Room AutoMigration (new nullable columns) |
| 5 | New tables fee_shift (BR-24) and course_break (BR-25) | Room AutoMigration (new tables, no change to old ones) |
| 6 | New tables tutorial and commission_payment; enrolment.tutorial_id, commission_share, commission_once_paise, commission_key (BR-26, BR-27) | Room AutoMigration (new tables and nullable columns) |

## 3. Deletion rules

| Table | Rule |
|---|---|
| payment | Never deleted; cancelled only |
| student | Soft delete (Delete this student, FR-05): personal fields are cleared, the name is kept for receipts, all their enrolments are soft deleted. Snapshot.names keeps the names of deleted students for the payments list |
| enrolment | Soft delete (Delete this course, FR-15) with its schedule_slot and class_session rows. Status "changed" = ended by a fee change (BR-18); its slots still show up to end_on |
| fee_shift, course_break | Soft delete when removed in the course form or changed (a new row is added). At a fee change (BR-18) each row goes to the old or new enrolment; a break running on that date is kept on both |
| others | Soft delete (is_deleted = 1); RESTRICT on all foreign keys |

## 4. Accounting and audit

The internal payment number is gapless per financial year (April-March), taken inside the same transaction that saves the payment. No GST. Rounding: whole rupees on screen.

## 5. Access control

Single user. App lock only.

## 6. Design decisions

| Decision | Why |
|---|---|
| UUID text ids | Sync-ready, no id clashes when merging later |
| All charges computed, not stored | One source of truth: enrolment terms and class marks |
| schedule_slot has valid_from/valid_to | Timetable changes keep old history correct |

## 7. Indexes and heavy queries

| Index | Used by |
|---|---|
| class_session(enrolment_id, on_date) | Class history, per class charges |
| payment(student_id, paid_on) | Student profile, collection report |
| student(status, name) | Student list and search |

## 8. Seed data

None in the real database. A demo data set (made-up names) is used for screenshots and first-run "try sample data" (FR-66).
