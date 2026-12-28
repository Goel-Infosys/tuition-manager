# Architecture

| | |
|---|---|
| Project | Tuition Manager (Android) |
| Version | 0.2 |
| Last updated | 19-12-2026 |

Internal document. Store listing and user manual never name the libraries.

## 1. Technology

All parts are free and allowed for commercial use. The app itself is open source under Apache 2.0. Exact versions live in gradle/libs.versions.toml (AGP 9.5, Kotlin 2.5, Gradle 9.9, compileSdk 37.2, targetSdk 37).

| Layer | Choice | Licence | Reason |
|---|---|---|---|
| Language | Kotlin | Apache-2.0 | Google's standard Android language |
| UI | Jetpack Compose, Material 3 | Apache-2.0 | Native speed, built-in animation and dynamic theming |
| Navigation | Navigation Compose | Apache-2.0 | Type-safe routes, animated screen transitions |
| Database | Room over SQLite | Apache-2.0 / public domain | Offline data, compile-time checked queries |
| Settings | DataStore Preferences | Apache-2.0 | Teacher details, theme, reminder hour, auto attendance switch, order of the Students list |
| App lock | AndroidX Biometric | Apache-2.0 | Fingerprint or device PIN |
| Background work | WorkManager | Apache-2.0 | Daily fee reminder (FR-34), 15 minute attendance check (FR-23) which starts the class time service (FR-86), later auto backup (FR-65) |
| Location | Android LocationManager via AndroidX Core (built in) | Part of Android / Apache-2.0 | One fix when a class is running; no Play Services |
| Drive backup | Google Identity Services authorisation (play-services-auth) + Drive v3 REST over HttpURLConnection | Android SDK licence (free) | Sign in once with drive.file scope; no Drive client library needed (FR-67) |
| Screenshot tests | Robolectric, Roborazzi | MIT / Apache-2.0 | Every screen rendered in CI with demo data |
| PDF reports | Android PdfDocument (built in) | Part of Android | No extra library |
| Excel export | CSV with UTF-8 BOM | - | Opens in Excel; no library needed |
| Build | Gradle + Android Gradle Plugin, JDK 17 | Apache-2.0 | CI on GitHub Actions (free for private repos within monthly minutes) |
| Min / target Android | minSdk 26 (Android 8.0), target the level Play Store requires at release | | Covers nearly all phones in use |

No Firebase, analytics, ads or billing. The only network code is the Google Drive backup (FR-67), and the only Play Services part is Google sign-in for it.

## 2. Components

```mermaid
flowchart LR
    U[Teacher] --> UI[Compose screens]
    UI --> VM[ViewModels]
    VM --> REPO[Repositories]
    REPO --> DB[(Room\ntuition.db)]
    VM --> SET[SettingsRepository]
    SET --> DS[(DataStore)]
    REPO --> FEE[FeeEngine]
    VM --> BK[BackupManager]
    BK --> FILE[(Backup file\nshare / phone storage)]
    VM --> PDF[ReportWriter]
    BK --> DRV[DriveBackup]
    DRV --> GD[(Teacher's Google Drive\nTuition Manager backups)]
```

| Component | Responsibility |
|---|---|
| Compose screens | All UI, themes, animations |
| ViewModels | Screen state |
| Repositories | Students, courses, enrolments, schedules, classes, payments, enquiries |
| FeeEngine | Works out what is due per enrolment for all three fee types (BR-03, BR-06, BR-07), and for courses with no fixed fee (BR-31). Pure Kotlin, fully unit tested |
| ScheduleEngine | Builds today's and the week's classes from schedules; clash check (FR-12); the regular week (FR-78, BR-30) |
| WeekClock | Overlap of a regular class with a time, for the clash warning when managing the week (FR-80). Pure Kotlin, unit tested |
| BackupManager | Writes and restores a single backup file (database plus settings), daily auto backup, keeps last 7 |
| ReportWriter | PDF and CSV for RP-01 to RP-04 (not built yet) |
| AutoAttendance | Pure rule: which running class (if any) to mark from one location fix (BR-10 to BR-12) |
| ClassVisits | Pure rule: when the teacher reached and left, from a row of location checks (BR-39). Remembers today's classes in memory only |
| PhoneLocation | One location fix without Play Services: a fresh good last-known fix if there is one, else asks fused (Android 12+), GPS and network together and takes the first fix within 50 m, or the best within 25 seconds. Accepts precise or approximate permission. Saving a student's place refuses fixes worse than 150 m |
| AutoAttendanceWorker | Every 15 minutes: starts ClassTimeService if a class with a saved place is on or starts within 20 minutes. If Android refuses, takes one location fix and applies AutoAttendance, without times |
| ClassTimeService | Foreground service (type location) from 20 minutes before a class until the teacher leaves. Checks the place about every minute, marks the class and saves its from and to times. Also started when the app is opened near a class |
| FeeReminderWorker | Once a day at the chosen hour: notification listing dues, overdue fees and low advances (FR-34, BR-09) |
| Notifier | Notification channels "Fee reminders" and "Automatic attendance"; teacher only |
| DriveBackup | Google sign-in (AuthorizationClient, drive.file), finds or creates the "Tuition Manager backups" folder, uploads a backup file, keeps the newest 7, lists and restores files |
| DriveBackupWorker | Once a day when online: uploads a backup if Drive backup is on; if Google wants a fresh sign-in, shows a notification instead |
| Suggest, Patterns, Summary (domain/smart) | Pure rules for smart defaults and free times (FR-68), late payer / often absent / dues building up (BR-14 to BR-16), month figures (FR-70). Unit tested |
| SmartSnapshot (data/repo) | Applies those rules to the current data for Home, the enrol form and the daily notification |
| DemoData | Made-up students for screenshots and sample data (FR-66) |

## 3. Modules (source packages)

Base package: com.goelinfosys.tuitionmanager

| Package | Contents |
|---|---|
| data.db | Room database, entities, DAOs, migrations |
| data.repo | Repositories |
| domain.fee | FeeEngine |
| domain.schedule | ScheduleEngine |
| feature.home | Dashboard |
| feature.students | Students, profile, enquiries |
| feature.classes | Today, timetable, class marking |
| feature.fees | Payments, receipts, dues |
| feature.reports | Reports screen; ReportExport writes PDF (Android PdfDocument) and .xlsx (plain zip of XML), no library |
| domain.report | Report table model (data.repo.ReportData builds RP-01 to RP-04) |
| feature.settings | Settings, themes, app lock, backup |
| ui.theme | Colour themes, typography, motion specs |
| domain.schedule | ScheduleEngine, WeekClock, AutoAttendance, ClassVisits |
| work | Workers, Scheduler, Notifier, PhoneLocation |
| backup | BackupManager |
| demo | DemoData |
| core | Date, id and money helpers |

## 4. Authentication and permissions

One teacher per install, no login. Optional app lock (FR-63, not built yet). Runtime permissions, each asked only when the feature is turned on: notifications (Android 13+) for reminders; fine/coarse location when saving a student's place; background location ("Allow all the time") for automatic attendance. The class time service uses FOREGROUND_SERVICE_LOCATION and WAKE_LOCK, which Android grants by itself. INTERNET is used only by the Drive backup (FR-67).

## 5. Storage layout on the device

| Item | Location |
|---|---|
| Database | App private storage, tuition.db |
| Student photos and logo | App private storage, files/photos (student photos resized to 512 px, logo.png). Included in backup files under photos/ |
| Settings | DataStore in app private storage |
| Auto backups | App-specific external folder, last 7 files |
| Manual backup | Wherever the teacher saves or shares it (Drive, Files) |

Android's own cloud backup (Auto Backup) is turned on for the database and settings as a second safety net.

## 6. Release and signing

No paid certificate is needed. The app is signed with our own upload key (free keystore made with keytool) and Play App Signing holds the final key. Details in deployment-operations.md section 3.

## 7. API

None. The app has no server in v1.

## 8. Decisions

| Date | Decision | Why |
|---|---|---|
| 19-12-2026 | Native Android with Kotlin and Compose | Free, fast start-up, smooth animation, small APK |
| 19-12-2026 | Offline, one phone, one teacher | Ankur's choice for v1; no running cost |
| 19-12-2026 | UUID ids and updated_at/is_deleted on every table | Sync can be added later |
| 19-12-2026 | Fully free, open source Apache 2.0, public repo | Ankur's choice (replaced "Pro later" the same day) |
| 19-12-2026 | Fee dues worked out on the fly by FeeEngine, not stored | One source of truth; prepaid/postpaid change needs no data rewrite |
| 20-12-2026 | Google Drive backup with drive.file scope and plain REST calls | Ankur wanted automatic Drive backup. drive.file is a non-sensitive scope (no Google verification), and the app sees only its own files. REST over HttpURLConnection avoids the large Drive client library |
| 20-12-2026 | Shared debug keystore committed (app/debug.keystore) | Google sign-in checks the app's SHA-1; every debug build, from CI or a PC, must have the same one. It is only a debug key, not the release key |
| 19-12-2026 | Auto attendance by periodic check, not geofencing | Geofencing needs Play Services; a 15 minute check during class time is enough and uses little battery |
| 28-12-2026 | From and to times by a foreground service, started by the periodic check | A closed app gets a location only a few times an hour, too rough for times. Geofencing needs Play Services. The app opens its own settings page for "Unrestricted" battery use, as Google Play restricts asking for it directly |
| 19-12-2026 | AGP 9 with built-in Kotlin | Latest stable at project start |
| 19-12-2026 | One-to-one only, no batches | Ankur teaches one-to-one only |
| 19-12-2026 | No messages to students or parents | Ankur's choice; receipts are for the teacher's record |
