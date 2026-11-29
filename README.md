# BuildTrack

Construction defect reporting and repair management for Android.

BuildTrack helps construction teams document site defects, assign corrective work, and verify completed repairs. Reports and photographs are saved locally so field teams can continue working when connectivity is limited.

## Features

- **Defect reporting:** Capture photographs, categorize issues, set priorities, and record building, floor, room, and site coordinates.
- **Project management:** Manage projects, enroll project members, assign repair tasks, and track deadlines.
- **Repair verification:** Record progress, submit after-repair evidence, and request an independent supervisor's approval.
- **Offline synchronization:** Store reports in Room and synchronize through WorkManager with retry and conflict recovery.
- **Site tools:** Locate defects on maps, share defect QR codes, and view live or cached weather.
- **Access control:** Enforce project membership and staff roles through Firebase claims, Firestore rules, and the evidence service.

## Repair workflow

```text
Pending → Assigned → In Progress → Ready for Inspection → Resolved
                           ↑                |
                           └── Rework ──────┘
```

Managers can also reject pending or assigned reports with a reason. Repair submissions retain their evidence and activity history.

| Role | Responsibilities |
| --- | --- |
| Site Engineer | Report defects and carry out assigned repairs. |
| Head Office Manager | Manage projects and teams, review reports, assign work, and set deadlines. |
| Site Supervisor | Carry out assigned repairs and independently inspect completed work. |

Privileged actions require both an appropriate role claim and active project membership. The person who submits a repair cannot approve that same repair.

## Architecture

Jetpack Compose screens observe state from ViewModels and repositories. Room provides account-specific local persistence, while WorkManager coordinates pending changes with Firestore and the evidence service.

| Area | Technologies |
| --- | --- |
| Android application | Kotlin, Jetpack Compose, Material 3 |
| Local persistence | Room, schema version 4 with explicit migrations |
| Background synchronization | WorkManager, Kotlin coroutines and Flow |
| Authentication and project data | Firebase Authentication, Cloud Firestore |
| Photo evidence | Supabase Storage and a Firebase-authenticated Edge Function |
| Device and site tools | CameraX, Google Maps, location services, ML Kit, ZXing |
| Weather | Open-Meteo through Retrofit, OkHttp, and Moshi |

## Getting started

### Requirements

- Android Studio with its bundled JDK.
- Android SDK 37 and an Android device or emulator running API 26 or later.
- A Firebase project with Email/Password authentication and Cloud Firestore.
- A Supabase project configured for the BuildTrack evidence service.
- A restricted Maps SDK for Android key to enable map tiles.
- Node.js and npm for administration and Firebase rules tests; Deno for Edge Function tests.

The repository pins Gradle 9.5.0, Android Gradle Plugin 9.3.2, and Kotlin 2.2.10. Application bytecode targets Java 17.

### 1. Clone the repository

```bash
git clone https://github.com/shaheem0369/Build-Track.git
cd Build-Track
```

Open the repository root in Android Studio.

### 2. Configure the services

1. Register the Android package `com.shaheem.buildtrack` in Firebase and save its configuration as `app/google-services.json`.
2. Create `local.properties` using [local.properties.example](local.properties.example). Set your Android SDK path, Maps key, and deployed evidence endpoint.
3. Configure authentication, Firestore rules, and initial staff roles using the [Firebase setup guide](docs/firebase-setup.md).
4. Configure private photo storage and the Edge Function using the [evidence setup guide](docs/evidence-setup.md). Its Firebase project ID must match the Android configuration.

Local configuration, signing keys, and service credentials are excluded from version control. New accounts need project membership before they can access project data.

### 3. Build and run

Sync Gradle, select the `app` configuration and a device, then run the application.

To build from PowerShell with the appropriate JDK configured:

```powershell
.\gradlew.bat :app:assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. On macOS or Linux, use `./gradlew` for Gradle commands.

## Testing

Run Android unit tests and lint:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug
```

Run the default instrumentation suite with a connected device or emulator:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest
```

Run Firebase rules tests against the isolated `demo-buildtrack` emulator project:

```powershell
.\run-security-tests.ps1
```

See the [testing guide](docs/testing.md) for evidence-policy tests, Edge Function tests, and device-test requirements.

## Repository structure

```text
app/
  schemas/                    Exported Room schema history
  src/main/                   Application code and Android resources
  src/test/                   JVM unit tests
  src/androidTest/            Database, UI, and device tests
docs/                         Setup, design, workflow, and validation guides
gradle/                       Version catalog and Gradle wrapper
security-tests/               Firebase rules and evidence-policy tests
supabase/
  functions/                  Photo evidence Edge Function and tests
  migrations/                 Evidence reservation database migration
tools/                        Administration and device verification utilities
firestore.rules               Project and defect authorization rules
storage.rules                 Legacy Firebase Storage policy regression coverage
```

## Documentation

| Guide | Contents |
| --- | --- |
| [Firebase setup](docs/firebase-setup.md) | Authentication, staff enrollment, Firestore, and Maps configuration |
| [Evidence service](docs/evidence-setup.md) | Supabase storage, deployment configuration, and upload authorization |
| [Application workflow](docs/workflow.md) | Project setup, defect reporting, repairs, and inspection |
| [Database design](docs/database-design.md) | Room schemas, Firestore collections, and synchronization |
| [Testing](docs/testing.md) | Automated checks and device validation |
| [UI design](docs/ui-design.md) | Screen structure, visual design, and accessibility |

For configuration and synchronization issues, see [troubleshooting](docs/troubleshooting.md).

## Operational notes

- Initial sign-in, project administration, and inspection require connectivity. Previously authenticated users can work with cached authorized projects while offline.
- Metadata synchronization and photo delivery are tracked separately. Inspection requires confirmed photo evidence.
- Evidence images use JPEG format with a maximum size of 5,000,000 bytes per image. Existing oversized local evidence is retained for recovery.
- Automated storage retention, large-dataset pagination, push notifications, and localization are not implemented.
- BuildTrack supports defect reporting and coordination; it does not replace qualified structural assessment or site safety procedures.
