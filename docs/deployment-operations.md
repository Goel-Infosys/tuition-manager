# Build, Release and Installation

| | |
|---|---|
| Project | Tuition Manager (Android) |
| Version | 0.1 |
| Last updated | 19-12-2026 |

## 1. Tools

JDK 21, Android Studio (latest stable), Git, pre-commit. All free.

## 2. Build

CI (GitHub Actions) builds a debug APK on every push to dev and main. Release bundle: `./gradlew bundleRelease` on Ankur's PC or a release workflow added later.

## 3. Signing (no paid certificate)

Android does not use paid code signing certificates. We create our own upload key once:

```
keytool -genkeypair -v -keystore tuition-upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

- keystore.properties (ignored by Git) points to the keystore and holds its passwords.
- Play App Signing keeps the final app signing key; if the upload key is lost, Google can reset it.
- Keep two copies of the keystore and passwords outside Git (business-continuity locations).

## 3a. Google Drive backup setup (one time, free)

Drive backup (FR-67) only works after an OAuth client exists in Google Cloud. Done once by Goel Infosys, not by teachers.

1. Open https://console.cloud.google.com/ with the Goel Infosys Google account and create a project "Tuition Manager".
   Essential contacts (asked when the project is made; set by Ankur 20-12-2026, per GI/STD/2026/13):

| Category | Address |
|---|---|
| Suspension, Technical, Legal, Product updates | dev@ |
| Security | security@ |
| Billing | accounts@ |

2. APIs & Services > Library: enable **Google Drive API**.
3. Google Auth Platform > Branding: app name "Tuition Manager", user support email support@ (teachers asking for help; Google lists only the signed-in account or a Google Group it manages, so if support@ is not offered use the account email and change it later), developer contact email dev@, home page https://github.com/Goel-Infosys/tuition-manager, privacy policy https://github.com/Goel-Infosys/tuition-manager/blob/dev/docs/privacy-policy.md (switch to main after the first release). No logo (a logo needs Google verification).
4. Audience: External, then **Publish app** (to production). drive.file is not a sensitive scope, so no verification is needed.
5. Data access: add the scope `.../auth/drive.file`.
6. Clients > Create client > Android:

| Build | Package name | SHA-1 |
|---|---|---|
| Debug (CI and PC builds) | com.goelinfosys.tuitionmanager.debug | AD:A1:7F:6B:D3:34:B8:DE:32:F1:84:AB:6E:C0:2A:A4:B2:65:EC:2F |
| Release (Play Store) | com.goelinfosys.tuitionmanager | App signing key SHA-1 from Play Console > Test and release > App integrity (add at first Play release) |
| Release (direct APK) | com.goelinfosys.tuitionmanager | Upload key SHA-1 (`keytool -list -v -keystore tuition-upload.jks`) |

No client id goes into the code: Google matches the app by package name and SHA-1.

The debug keystore (app/debug.keystore, password "android") is committed on purpose so every debug build has the SHA-1 above. Never use it for a release.

## 4. Version numbers

versionName follows MAJOR.MINOR.PATCH and the Git tag. versionCode = MAJOR*10000 + MINOR*100 + PATCH.

## 5. Publishing

| Channel | Steps |
|---|---|
| Google Play | One-time developer account (USD 25). Internal testing track first, then production. Listing text from marketing/listing.md |
| Direct APK | Signed APK on GitHub Release with SHA-256, for testers |

## 6. Backup and restore

Teachers back up from Settings > Backup (FR-64). Daily auto backup keeps the last 7 (FR-65). Google Drive backup (FR-67): Settings > Google Drive backup, sign in once; a file a day, last 7 kept, restore from the list. If Drive sign-in fails with "developer error" (code 10), the package/SHA-1 pair is missing in section 3a. Restore replaces all data after a confirmation. Before replacing, it checks the backup database (opens, PRAGMA integrity_check is ok, has the app tables, user_version not newer than the app) and writes the current data to files/before-restore.zip; Settings > Undo last restore puts that back (E2).

## 7. Support

[Support email per email standard GI/STD/2026/13.]

## Google Play declarations for location

Before the first Play release, fill in the declaration for background location, and the one for the foreground service of type location (ClassTimeService, FR-86). Both ask for a short video of automatic attendance working.
