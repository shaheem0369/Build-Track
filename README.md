# BuildTrack — Construction Site Defect Reporting and Management

NIBM Higher National Diploma in Software Engineering · Mobile Application Development · Batch 26.1FT.

BuildTrack helps authorized construction teams record defects with photographs, indoor location details and site coordinates, work offline, assign repairs, and independently verify completion. This is an educational application, not a structural assessment or site safety authority.

## Start here

1. Open **D:\FixMyTown** in Android Studio. This is the existing project; its directory was intentionally not renamed.
2. Use Android Studio's bundled Gradle JDK. The wrapper uses Gradle 9.5.0, AGP 9.3.2 and Kotlin 2.2.10; install Android SDK 37 and Build Tools 36.0.0. Minimum device API is 26.
3. Keep `app/google-services.json` local. The inspected configuration contains the correct `com.shaheem.buildtrack` Android client. Cloud enablement, deployed rules, billing and memberships require the console steps in [FIREBASE_SETUP.md](FIREBASE_SETUP.md).
4. Put the restricted Maps SDK key in `local.properties` as `MAPS_API_KEY=...`. Do not commit this file.
5. Sync Gradle, select the `app` run configuration, select a device, and press Run. First registration/login requires internet.
6. Ask the trusted administrator to enroll real staff accounts and initial global roles. Managers can then create projects and assign enrolled staff in the app. A fresh user has Site Engineer privileges and no projects until assigned. No sample project is presented as real data.

PowerShell build:

```powershell
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
.\gradlew.bat :app:connectedDebugAndroidTest
```

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`. Build/test evidence and limitations are in [TESTING_REPORT.md](TESTING_REPORT.md). Do not treat an older FixMyTown archive or old build log as BuildTrack verification.

## What the application implements

- Firebase email/password registration, sign-in, password reset, persistent sessions and profile updates.
- Three claim-backed roles: SITE_ENGINEER, HEAD_OFFICE_MANAGER and SITE_SUPERVISOR. No demo role selector or self-promotion.
- Authorized projects from Firestore, cached in Room, with descriptions, addresses, coordinates, building information, status and project personnel.
- Three-step defect entry with 12 construction categories, four priorities, CameraX/gallery photograph, building/floor/room, GPS or manual coordinates and location confirmation.
- Local-first create/read/update/delete. A report saves to Room before upload. Owner edits/deletions are restricted to Pending defects.
- WorkManager network constraints, exponential backoff, stable defect IDs, distinct operation IDs, compare-and-set acknowledgement and restart recovery.
- Project-scoped maps, priority markers and a list for defects sharing site coordinates; QR generation and CameraX/ML Kit scanning.
- Manager assignment to a real project member, future deadline, instructions and rejection with reason.
- Assigned engineer or supervisor starts a repair and submits after-repair evidence; a supervisor approves or requests rework. Cloud status/history are committed together.
- Live Open-Meteo weather through Retrofit/OkHttp/Moshi with Room cache and timestamps. Weather failure does not prevent reporting.
- Light/dark/system themes, status and priority chips, before/after images with zoom, filters, offline feedback and sync-conflict recovery in Profile.

## Architecture for a beginner

A Composable renders state and forwards an action. `AppViewModel` holds session and screen state. `DefectRepository` validates access, reads/writes Room, calls Firebase and schedules synchronization. DAOs contain SQL. A `SyncWorker` invokes the same repository when a network is available. Room Flow changes drive the screen. The server rules independently enforce authorization: hiding a button is not security.

Constructor injection through the application container is retained; Hilt is not used. There is one Android app module. Some small screen-specific loading operations use Compose effects; the actual persistence and network operations remain in repositories.

```text
D:\FixMyTown
├── app/
│   ├── build.gradle.kts
│   ├── schemas/                        Room v1/v2/v3 schema history
│   └── src/
│       ├── main/java/com/shaheem/buildtrack/
│       │   ├── BuildTrackApp.kt         Account DB/Firebase dependency container
│       │   ├── MainActivity.kt          Android entry point and splash
│       │   ├── domain/                  Enums, validation, QR and workflow policy
│       │   ├── data/local/              Entities, DAOs, migration
│       │   ├── data/remote/             Retrofit weather API and cache
│       │   ├── data/repository/         Defect/project workflow and evidence files
│       │   ├── data/sync/               WorkManager worker and scheduling
│       │   └── ui/                      Existing screens, hardware, project UI, theme
│       ├── debug/                      Local-emulator HTTP manifest override
│       ├── test/                       JVM tests
│       └── androidTest/                Room, migration, UI, device/emulator tests
├── gradle/                             Version catalog and wrapper
├── firestore.rules / storage.rules     Server authorization and validation
├── firebase.json / firestore.indexes.json
├── tools/admin/                        Trusted project/member provisioning
├── security-tests/                     Local Firebase emulator tests
└── *.md                                Setup, audit, coursework and demo guides
```

## Roles and workflow

| Action | Authorized actor | Required state | Result |
|---|---|---|---|
| Create defect | Authenticated project member | Active project | Pending |
| Edit/delete | Owner, still a member | Pending | Updated / tombstone |
| Assign/reassign | Claim-backed manager in project | Pending or Assigned | Assigned |
| Reject report | Claim-backed manager in project | Pending or Assigned | Rejected |
| Start repair | Assigned Engineer or Supervisor | Assigned | In Progress |
| Submit repair evidence | Assigned Engineer or Supervisor | In Progress, after photo and notes | Ready for Inspection after sync |
| Verify | Claim-backed project supervisor | Ready for Inspection | Resolved |
| Request rework | Claim-backed project supervisor | Ready for Inspection | In Progress |

Managers do not bypass independent supervisor verification. A global role claim and a matching active project member record are required for privileged Firestore transitions. Claim-backed Managers create/edit/archive managed projects and assign enrolled Engineers/Supervisors through atomic Firestore transactions. Only trusted administration grants global roles and enrolls the staff directory.

## Offline behavior and privacy

An account-specific SHA-256-named Room database isolates cached data. Photos live in app-private storage; the app does not publish tokenized download URLs. Sign-out cancels that user's queued work and clears visible session state, while preserving unsynced work for that same account. Backup is disabled.

Previously authenticated users can read cached authorized projects and save defects offline. First authentication, assignment and verification require connectivity. Repair evidence can be queued. Maps tiles and fresh weather need internet. Cloud access revocation is enforced immediately by rules; a fully offline device cannot discover new revocations until reconnecting.

Conflict handling: administrator-controlled fields remain server-authoritative. Unsynced local text/photos are retained. A reviewed defect cannot be silently overwritten by an old owner edit. Profile shows failed operations, including hidden deletion tombstones, with retry or confirmed use-server-version recovery. Never uninstall or clear storage while unsynced evidence matters.

## Database and cloud structure

Room v3 contains `defects`, `projects`, `project_members`, `users`, `defect_photos`, `defect_history`, `weather`. The explicit v1→v2 migration adds authorization/outbox metadata and preserves existing records. Old seeded projects become unauthorized until confirmed by Firestore. The old FixMyTown app has a different Android package and sandbox; its database is not automatically imported into BuildTrack.

Firestore contains `users/{uid}`, `projects/{projectId}`, `projects/{projectId}/members/{uid}`, `defects/{id}`, `defects/{id}/history/{operationId}`. Storage uses `projects/{projectId}/defects/{id}/{uploaderUid}/{before|after}_{operationId}.jpg`. See [DATABASE_DESIGN.md](DATABASE_DESIGN.md).

## Current scope and limitations

- Production Firebase access, configured project memberships and Maps key are external setup; an Android JSON file alone does not prove those integrations work.
- One primary before image and one after image per repair submission are supported. Earlier after-repair evidence remains viewable. Simultaneous multiple before-image capture is not implemented.
- Mobile Manager project and team administration is implemented. Global roles and initial directory enrollment remain trusted Admin SDK operations.
- Replaced images and deletion tombstones are retained for audit/retry safety. Automated backend retention/garbage collection is not implemented; configure a reviewed administrative retention process before production.
- Lists are appropriate for coursework-sized projects; pagination and large-dataset map clustering are not implemented. A site list handles overlapping markers.
- Saved form state supports rotation and Android-managed process recreation; a never-submitted draft is not guaranteed after force-stop/task removal. Submitted unsynced records persist in Room.
- Registration verification email, push notifications, multi-language translations and production abuse protections are outside this implementation.
- Existing pinned dependencies were preserved after verifying compatibility. Firebase 35 was previously incompatible with Kotlin 2.2 metadata; do not upgrade the BOM alone.

Read [PROJECT_COMPLETION_AUDIT.md](PROJECT_COMPLETION_AUDIT.md), [REQUIREMENTS_CHECKLIST.md](REQUIREMENTS_CHECKLIST.md), [DEMO_GUIDE.md](DEMO_GUIDE.md), [PRESENTATION_GUIDE.md](PRESENTATION_GUIDE.md) and [VIVA_QUESTIONS.md](VIVA_QUESTIONS.md).

## Project management and repair tasks

Manager → Manage projects → Add project creates a real project, initial Manager membership and immutable activity in one online transaction. The form validates dates, status, building information and coordinates; Maps configuration is optional. Managers search/filter projects, edit settings, archive with a reason, and add/remove enrolled Engineers/Supervisors through Manage Project Team. Staff lookup uses a protected directory, not the Firebase Auth user-list API.

`tools/admin/enroll-staff.mjs` verifies an EXISTING Auth UID, assigns its initial role claim, and enrolls the business staff-directory entry. Android membership management cannot grant claims or introduce new privileged roles. No Cloud Function or automatic billing activation was added. Production rules were not deployed.

My Assigned Tasks shows real assignee, assignment time, deadline, instructions, priority, remaining time and overdue state. A date/time picker uses the device timezone. Managers reassign or adjust deadlines with a reason and immutable history. Overdue is a display calculation and never automatically rejects a defect.

Only the assigned Engineer or Supervisor can start and submit corrective work. After-photo and notes persist offline in the account Room outbox. Ready for Inspection appears after confirmed cloud synchronization. The server records submitter and submission time; only a DIFFERENT authorized Supervisor can approve or request rework. Previous after-images and history remain traceable.

The explicit v1→v2→v3 migrations preserve existing records and add project dates, member assignment metadata, repair submitter/description/time and verification metadata. See TESTING_REPORT.md for actual verification and pending device checks.
