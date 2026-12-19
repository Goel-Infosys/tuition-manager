# Build, Release and Installation

| | |
|---|---|
| Project | Tuition Manager (Android) |
| Version | 0.1 |
| Last updated | 19-12-2026 |

## 1. Tools

JDK 17, Android Studio (latest stable), Git, pre-commit. All free.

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

## 4. Version numbers

versionName follows MAJOR.MINOR.PATCH and the Git tag. versionCode = MAJOR*10000 + MINOR*100 + PATCH.

## 5. Publishing

| Channel | Steps |
|---|---|
| Google Play | One-time developer account (USD 25). Internal testing track first, then production. Listing text from marketing/listing.md |
| Direct APK | Signed APK on GitHub Release with SHA-256, for testers |

## 6. Backup and restore

Teachers back up from Settings > Backup (FR-64). Daily auto backup keeps the last 7 (FR-65). Restore replaces all data after a confirmation.

## 7. Support

[Support email per email standard GI/STD/2026/13.]
