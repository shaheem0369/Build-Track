# BuildTrack offline synchronization verification — 26 October 2026

## Findings

* Connectivity: the ViewModel used synchronous `activeNetwork`/`getNetworkCapabilities` reads inside callbacks. Android documents that this is prone to races. Replaced this with an application-scoped default-network monitor using the delivered capability snapshot, requiring both INTERNET and VALIDATED. Late callbacks for an old route cannot invalidate a new route. Service errors do not change device connectivity.
* Mall / cracked wall: the real failure was **prepare HTTP 403**, before reservation or PUT. A live Firebase check passed defect existence, non-deletion, ownership, committed object path and project memberUids checks; the active membership and role checks failed. Firebase Console independently showed that `projects/fae1480a-69db-4b6b-963d-233ad0253362/members/FZU4Ya6ffeXdbZh8qWEA6pZYSHc2` did not exist. The Manager correction test stopped before any write because trusted staff-directory enrollment was also unavailable. Do not weaken the Edge Function to accept this inconsistent data.
* The old photo label implied a transient connection problem even for authorization failures. Photo failures now say they are saved on device; the defect details show the safe stage/error and separate metadata/photo status.
* Existing offline draft edits were rejected until full synchronization. Text/location/classification edits now work on unsent drafts while preserving their attached photo. A committed/unconfirmed photo must finish synchronization before replacement.
* After explicit user approval, soft deletion of an owned pending report retains the row, photos and queued tombstone. Server ownership/status checks still apply when syncing. Deletion acknowledgement uses NOT_REQUIRED rather than falsely claiming a photograph upload.

## Kotlin files changed in this follow-up

Production files under `app/src/main/java/com/shaheem/buildtrack/`:

* `data/sync/InternetMonitor.kt` — new default-route monitor and independently tested transition state.
* `BuildTrackApp.kt` — application-scoped monitoring, token-safe connectivity log, reconnect scheduling.
* `ui/AppViewModel.kt` — observe shared monitor; retain cached role presentation offline.
* `data/sync/SyncWorker.kt` — coalesced validated-reconnect worker with existing CONNECTED constraints, exponential backoff and account checks.
* `data/repository/DefectRepository.kt` — permitted offline draft edits, approved non-destructive tombstones, correct deletion evidence acknowledgement.
* `data/local/Database.kt` — acknowledgement query accepts evidence status; **no schema/version change or migration**.
* `data/remote/EvidenceFailure.kt` — separate allowlisted Firestore authorization failure explanation.
* `domain/EvidenceStatus.kt` — Pending Sync, Syncing, Metadata Synced / Photo Pending, Fully Synced and Sync Failed labels; cloud references alone do not claim verified upload.
* `ui/DefectScreens.kt`, `ui/ProjectScreens.kt` — combined status and safe error visibility.

Tests:

* `app/src/test/java/com/shaheem/buildtrack/InternetStateTest.kt`
* `app/src/test/java/com/shaheem/buildtrack/SynchronizationLabelTest.kt`
* `app/src/androidTest/java/com/shaheem/buildtrack/OfflineDeviceTest.kt`
* `app/src/androidTest/java/com/shaheem/buildtrack/LiveEvidenceTest.kt`

Helpers: `tools/backup-evidence-device.py`, `tools/run-offline-device.py`, `tools/verify-offline-fixture-viewer.py`. They copy only databases/photos or test-specific journals, never Firebase authentication preferences. Backups remain in ignored `build/device-evidence-backups/` and should not be published.

## Results

Fresh command, with Java from Android Studio:

```powershell
cd D:\FixMyTown
$env:JAVA_HOME='C:/Program Files/Android/Android Studio/jbr'
.\gradlew.bat assembleDebug testDebugUnitTest assembleDebugAndroidTest lintDebug --rerun-tasks --no-build-cache --console=plain
```

Final source build: **BUILD SUCCESSFUL, 89 tasks executed, 67 JVM tests passed, lint 0 errors / 70 warnings**. Log: `offline-final-build.log`. An earlier run crashed internally in lint while source editing was in progress; two subsequent stable-source fresh runs succeeded. Existing deprecation/JDK-target notices remain.

Final-installed device: Samsung SM-G986U1, USB serial R5CN20W1GZJ. APKs installed using `adb install -r -t`; no uninstall, data clear, destructive migration or package/signing configuration change.

* Final Room/migration/JPEG device suite: **9 passed**, `offline-final-local-device.log`.
* Physical airplane-mode creation: **passed**. Real CameraX capture, Room save, offline text edit and a separate retained soft-delete fixture. `offline-device-create.log`.
* Process force-stop and offline reopen: **passed**. Same report, photo hash and retained tombstone. `offline-device-verifyOffline.log`.
* Restore internet: **passed**. The test did not call `synchronize()`; WorkManager automatically committed Firestore metadata, obtained prepare 200, PUT 200 and confirm 200, updated Room to Fully Synced, then downloaded identical actual bytes. `offline-device-online.log`. The phone's original airplane-mode setting was restored in `finally`.
* Ajith / Head Office Manager: **passed** signed download and SHA-256 verification of that offline-captured photo. `offline-manager-view.log`.
* Evidence policy tests: **16 passed**, `offline-policy-tests.log`.
* Fresh deployed endpoint denial checks: missing Firebase token **401**, invalid Firebase token **401**, `offline-live-anonymous.log`. That CLI script intentionally skipped authenticated tests; actual authentication and transfer verification ran inside Android instead.
* Desktop actual Room 3→4 migration SQL verification: **passed**; device migration tests also passed.
* Initial existing-report diagnostic: intentionally failed because active membership/role checks were false; original photo retained. `offline-existing-diagnosis.log`.
* Manager membership restoration attempt: stopped at the trusted-directory precondition, before writes. `offline-mall-membership.log`.

The offline camera fixture is explicitly labelled `[Offline test] Persistent photo sync`; the separate tombstone is labelled `[Offline test] Retained tombstone`. They are test records, not construction defects. Their retained photos are not deleted after the test.

## Safe update

The current application APK is `D:\FixMyTown\app\build\outputs\apk\debug\app-debug.apk` and has already been installed in place on the connected device. For another in-place update using this checkout's existing signing identity:

```powershell
& 'C:/Users/shahe/AppData/Local/Android/Sdk/platform-tools/adb.exe' -s R5CN20W1GZJ install -r -t 'D:/FixMyTown/app/build/outputs/apk/debug/app-debug.apk'
& 'C:/Users/shahe/AppData/Local/Android/Sdk/platform-tools/adb.exe' -s R5CN20W1GZJ shell am start -n com.shaheem.buildtrack/.MainActivity
```

Never uninstall or clear app storage to resolve an install failure. Resolve any signing mismatch first. Room remains version 4 with existing additive migrations.

## Boundaries and remaining checks

Firebase Auth, project roles, Firestore rules, private Supabase access and reservation/hash/size/confirmation protocol are preserved. No backend code, migration, billing or Storage setting was deployed/changed in this follow-up. Firebase tokens stay inside the Android process.

The full physical offline roundtrip is now verified, including a Manager viewer. Actual Wi-Fi↔mobile handover/captive Wi-Fi was covered by transition tests rather than switching the physical phone between those networks. A separate Supervisor login and full live after-repair submission/inspection cycle remain untested in this follow-up. Existing assigned IN_PROGRESS repair evidence can be queued locally; starting repair and standalone progress-history actions still use their existing online transactions.

After explicit action-time user approval, the missing Vijay membership document was saved through Firebase Console with fullName Vijay, role SITE_ENGINEER, active true, and assignedAt/updatedAt timestamps dated 26 October 2026 (console default time 00:00 local). The saved fields were read back and verified. Only this document was administratively changed; no security rules, custom claims, staff-directory record, project memberUids, defect metadata or Storage configuration was edited. Trusted staff-directory enrollment and Mall's other project memberships still require administrator review; they must not be bypassed by relaxing authorization.

### Mall correction verified live

Vijay signed in normally. WorkManager automatically finished the existing Mall report: Room metadata SYNCED, evidence UPLOADED, no sync error. The first diagnostic needed a test-only correction because a successful server merge clears the transient outbox operation ID. The test now recovers the original operation from the canonical committed photo path; it does not generate a new upload identity.

`diagnoseExistingOriginal` then verified all seven authorization checks and all three Firestore REST reads (HTTP 200). One confirm request returned HTTP 503; retrying the **same operation/path** passed. Final result: **OK (1 test)** in `offline-original-final-retry.log`, including authorized confirmation, actual signed download, matching SHA-256 and unchanged source photograph.

The corresponding fresh app/test/unit build passed: **80 tasks executed**, `offline-membership-verification-build.log`. Only instrumentation code changed after the previously successful production build/lint.

Final backup `build/device-evidence-backups/20261026T111648` confirms both original report IDs, deletion flags, local image paths and SHA-256 hashes match the pre-update backup. Mall's 34,058-byte photo is confirmed uploaded and Fully Synced; deleted Wall Crack's 1,686,111-byte photo remains unchanged.

Fresh final access/retry verification on the existing active offline fixture: **OK (1 test)**, `offline-final-access-retry.log`. Actual signed download matched its retained source; retry of confirmed evidence issued **no PUT**; an unlinked download path and an uncommitted upload operation both returned **403**; unsigned public access was denied. An older deleted fixture was left deleted. The test-only selection update compiled freshly with **57 tasks executed**, `offline-fixture-test-build.log`. BuildTrack was reopened signed in as Vijay.

Final backup comparison before the pending membership correction: **both original rows retained, both deletion flags unchanged, both local photo paths and SHA-256 hashes unchanged**. Wall Crack remains deleted with its 1,686,111-byte photo; Mall's cracked wall remains active with its 34,058-byte photo. Backups: `build/device-evidence-backups/20261026T104209` (before) and `build/device-evidence-backups/20261026T110606` (after offline tests). These archives contain private application data and are not release artifacts.
