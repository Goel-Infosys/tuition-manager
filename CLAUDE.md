# CLAUDE.md

Project: Tuition Manager (offline-first Android app for one-to-one tuition teachers)
Client: Goel Infosys own product. First user: Ankur.
Stack: Kotlin, Jetpack Compose (Material 3), Room (SQLite), DataStore, Navigation Compose, WorkManager. AGP 9 (built-in Kotlin), JDK 21 to build (Java 17 bytecode). Exact versions in gradle/libs.versions.toml.
Licence: Apache 2.0, public repo github.com/Goel-Infosys/tuition-manager. Free app, no paid version.

This repository follows the Goel Infosys project standard (skill: gi-project-docs).

## Layout

- docs/srs.md - requirements (FR-xx), business rules (BR-xx), reports, open questions. Read before changing behaviour.
- docs/architecture-api.md - stack, components, packages, storage, signing, decisions (no API: the app has no server)
- docs/database-design.md - Room tables, indexes, deletion rules
- docs/screens.md - screen list (S-xx), navigation, themes, motion
- docs/test-plan.md - test cases, review checks (section 5a)
- docs/deployment-operations.md - build, signing, Play Store, sideload, backup and restore
- docs/user-manual.md - teacher's guide
- app/src/main/java/com/goelinfosys/tuitionmanager/ - code (packages in architecture-api.md section 3)
- app/schemas/ - exported Room schemas
- marketing/ - store listing, screenshots, release notes

## Rules while working

- Offline first. INTERNET is used only for the Google Drive backup (FR-67, backup/DriveBackup.kt); no other network code. No analytics, ads, Firebase or crash SDKs. The only Play Services library is play-services-auth for Drive sign-in. Location comes from Android's own LocationManager.
- One-to-one tuition only in v1 (no batches). Nothing is ever sent to students or parents (no WhatsApp, no SMS).
- Money is stored as INTEGER paise. Shown as whole rupees (BR rounding rule).
- Receipts are never deleted, only cancelled (BR-02); no reason is asked for a correction or a cancellation. The receipt number (BR-01) is internal: never show it.
- Every table has a UUID text id, created_at, updated_at (UTC ISO 8601) and is_deleted, so sync can be added later without a rewrite.
- Every schema change: raise the Room version, add a Migration, keep the exported schema. Never edit a released schema.
- Fee rules live in domain/fee/FeeEngine.kt and schedule/location rules in domain/schedule/ (pure Kotlin, unit tested). Change rules there, with a test, never in screens.
- Automatic attendance (BR-10 to BR-12): only inside a scheduled class, only marks held, never overrides a teacher's mark, no location history stored. From and to times (BR-39) come from domain/schedule/ClassVisits.kt, run by work/ClassTimeService.kt; an unknown time stays empty.
- Every screen supports all themes (light, dark, system, colour themes). No hard-coded colours or UI strings.
- When a change adds or alters a table, rule, screen or build step, update the matching doc in the same change. New behaviour not in docs/srs.md: say it may be a change request before building it.
- Upload keystore and passwords never in Git (keystore.properties is ignored). app/debug.keystore is committed on purpose: its SHA-1 is registered for Drive sign-in (deployment-operations.md section 3a). Do not regenerate it.

## Commands

- Test: ./gradlew testDebugUnitTest (includes Robolectric screenshot tests)
- Screenshots: ./gradlew recordRoborazziDebug, output app/build/outputs/roborazzi/ (demo data only)
- Lint: ./gradlew lintDebug
- Build debug APK: ./gradlew assembleDebug
- Build release bundle: ./gradlew bundleRelease (needs keystore.properties)

## Project notes

- Claude cloud workspace: dl.google.com is allowed, so the Android SDK can be installed there (sdkmanager, platform android-37.2). gcp.mirrors.maven.org is not allowed, so Robolectric screenshot tests run only on GitHub Actions. Artifact downloads are blocked from the cloud workspace: run the manual screenshots workflow, which pushes the PNGs to the `screenshots` branch.
- Pushes from the cloud workspace do not always start CI; dispatch ci.yml manually if no run appears.
- compileSdk is 37.2 (Compose needs 37.1+): set with `compileSdk { version = release(37) { minorApiLevel = 2 } }`.
- Decisions so far are in docs/srs.md revision history and open questions.
