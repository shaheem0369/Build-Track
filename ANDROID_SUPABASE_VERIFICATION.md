# Android Supabase verification — 26 October 2026

The updated APK has been installed in place on the connected Samsung SM-G986U1. Its certificate matched the previously installed APK. No uninstall, app-data reset, Firebase billing change, SQL execution or backend deployment was performed.

## Implemented Android corrections

- Reused the existing protocol-v2 client and Firebase Auth session. `getIdToken()` stays inside Android; tokens are sent only to the HTTPS Edge Function. They are never exported to the terminal or saved in the live-test journal.
- Added typed, sanitized photo errors with fixed stage/problem labels and numeric HTTP status. The app logs no bearer token, signed URL, raw response body, raw exception cause or secret. Reservation/migration failures, Storage configuration failures, authorization rejection, network interruptions and byte conflicts have distinct explanations.
- An uncertain PUT response now attempts confirmation of the same immutable manifest immediately. If confirmation fails, Room/WorkManager retains the operation for a later retry. A retry never enables overwrites or changes the operation/hash to evade a conflict.
- Added per-report WorkManager retries and an explicit retry for older nondeleted rows marked synced without confirmed photo evidence. Metadata must still be authorized and committed before original-photo upload.
- Photo views refresh when connectivity/evidence state changes and expose a manual Retry photograph button. Manager/Supervisor downloads use their own current Firebase session and the same authorized signed-download protocol.
- Preserved additive Room migrations and private photo paths. Server-refresh pruning now requires completed metadata and confirmed/remote evidence, protecting legacy rows and pending repair outboxes belonging to another reporter.

Files changed in this follow-up:

1. `app/src/main/java/com/shaheem/buildtrack/BuildTrackApp.kt`
2. `app/src/main/java/com/shaheem/buildtrack/data/remote/EvidenceClient.kt`
3. `app/src/main/java/com/shaheem/buildtrack/data/remote/EvidenceFailure.kt` (new)
4. `app/src/main/java/com/shaheem/buildtrack/data/repository/DefectRepository.kt`
5. `app/src/main/java/com/shaheem/buildtrack/data/sync/SyncWorker.kt`
6. `app/src/main/java/com/shaheem/buildtrack/data/local/Database.kt` (DAO queries only; no new schema version)
7. `app/src/main/java/com/shaheem/buildtrack/ui/AppViewModel.kt`
8. `app/src/main/java/com/shaheem/buildtrack/ui/DefectScreens.kt`
9. `app/src/main/java/com/shaheem/buildtrack/ui/ProjectScreens.kt`
10. `app/src/test/java/com/shaheem/buildtrack/EvidenceClientTest.kt`
11. `app/src/androidTest/java/com/shaheem/buildtrack/RoomIntegrationTest.kt`
12. `app/src/androidTest/java/com/shaheem/buildtrack/LiveEvidenceTest.kt` (new)
13. This guide, `SUPABASE_EVIDENCE_SETUP.md`, and `SUPABASE_EVIDENCE_TEST_RESULTS.md`.

No Supabase function, SQL migration, Firebase rules, authentication configuration, application ID or signing configuration was changed in this follow-up.

## Server configuration checks

Observed read-only in the signed-in Supabase dashboard:

- Correct project and bucket: `bddwlcznllmcskisgjrz` / `defect-evidence`.
- **Public OFF**; file-size restriction enabled at **5 MB**.
- MIME restriction enabled with **image/jpeg, image/png**. No setting was changed. Android produces JPEGs and the function checks JPEG bytes. Narrowing the bucket to JPEG-only remains a separate optional settings change.
- No bucket-specific policies and no other policies under `storage.objects` or `storage.buckets` were listed.
- `public.buildtrack_evidence_uploads` exists. The user separately confirmed successful execution of the reviewed 5,000,000-byte migration. Catalog-level trigger/grant/RLS definitions were not independently queried.
- The live endpoint returns protocol version **2**, and missing/invalid Firebase tokens returned **401**.
- Successful real prepare, PUT, confirm and signed download demonstrate that the deployed function can access its reservation registry and Storage with its server-side configuration. No secret values were opened or displayed.

## Wall Crack preservation and revised test scope

The pre-update backup contained one Wall Crack row in Vijay's Site Engineer database. It was already `isDeleted = 1`, status PENDING, sync status SYNCED, and had an empty remote photo path. Its private photo was **1,686,111 bytes**. That pre-existing deletion explains why My Defects did not display it.

The user explicitly chose **keep Wall Crack deleted and test with a separate fixture**. No undelete, copy of the report, or upload of its photograph was performed. Final device checks confirmed:

- Same original local report ID and deleted state.
- Same private photo path.
- Same SHA-256 and photo byte count as the pre-update backup.

The private backup and before/after preservation manifest are under the ignored `build/device-evidence-backups/` directory. They exclude authentication preferences. Do not publish these private backups.

## Executed results

| Check | Result |
| --- | --- |
| Fresh `assembleDebug testDebugUnitTest assembleDebugAndroidTest lintDebug --rerun-tasks --no-build-cache` | **BUILD SUCCESSFUL; 89/89 tasks executed** |
| JVM unit tests | **61 passed, 0 failed, 0 skipped** |
| Lint | **0 errors, 70 warnings** |
| Device Room migrations/persistence/outbox pruning + JPEG compression/EXIF test | **9 passed** |
| Real Firebase-authenticated Site Engineer fixture test | **1 passed** |
| Real Firebase-authenticated Head Office Manager viewer test | **1 passed** |
| Missing Firebase token against deployed function | **HTTP 401** |
| Invalid Firebase token against deployed function | **HTTP 401** |
| Authenticated request for unlinked photo download | **HTTP 403** |
| Authenticated request for an uncommitted upload operation | **HTTP 403; no PUT attempted** |
| Unauthenticated public object URL for the actual uploaded fixture | **Denied** |
| Confirmed retry of the same operation | **No additional PUT** |

The labelled `[Evidence test] Supabase synchronization` fixture uses a generated JPEG, not an actual construction defect photo. There is exactly **one** active fixture in the reporter's Room database, with metadata SYNCED and evidence UPLOADED. It is retained for audit. Its ID is recorded locally in `build/live-evidence-fixture-id.txt`; the private Android test journal reuses that identity on subsequent runs.

Live checks covered prepare → actual Supabase PUT → actual byte confirmation → signed download, SHA-256 equality, an idempotent retry, denied arbitrary paths, and Manager viewing. Unit tests additionally cover lost PUT responses, failed confirmation followed by retry, 5 MB bounds and token-safe error handling.

Not live-tested: a physical network disconnect/reconnect through WorkManager, a complete after-repair submission/inspection cycle, and Supervisor viewing with a separate Supervisor session. Repair authorization/schema policy and transport are implemented and have local coverage from the earlier suites; do not describe these remaining scenarios as live successes.

Two early diagnostic test attempts failed before uploads: a JUnit return-type error (corrected), then a search for a nondeleted Wall Crack row. The latter led to discovery of its pre-existing tombstone and the user's explicit fixture decision. The final selected tests above passed.

## Exact installation and testing steps

The APKs are already installed on the connected phone. To reproduce from PowerShell in `D:\FixMyTown`:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat assembleDebug testDebugUnitTest assembleDebugAndroidTest lintDebug --rerun-tasks --no-build-cache --console=plain

$adb = 'C:\Users\shahe\AppData\Local\Android\Sdk\platform-tools\adb.exe'
& $adb devices -l
& $adb -s R5CN20W1GZJ install -r -t 'D:\FixMyTown\app\build\outputs\apk\debug\app-debug.apk'
& $adb -s R5CN20W1GZJ install -r -t 'D:\FixMyTown\app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk'
& $adb -s R5CN20W1GZJ shell am start -n com.shaheem.buildtrack/.MainActivity
```

Use the actual device serial if different. Keep `-r` for an in-place update and `-t` for this test-enabled debug build. If signing is incompatible, stop and use the existing signing identity; never uninstall or clear app data to resolve it.

1. Sign in normally as Vijay (Site Engineer). The app obtains Firebase tokens internally.
2. Run the explicitly opted-in live fixture test:

   ```powershell
   & $adb -s R5CN20W1GZJ shell am instrument -w -e class 'com.shaheem.buildtrack.LiveEvidenceTest#authenticatedFixtureUploadDownloadUnauthorizedAccessAndRetry' -e allowLiveEvidence true com.shaheem.buildtrack.test/androidx.test.runner.AndroidJUnitRunner
   ```

   Require the output `OK (1 test)`; ADB can return exit code zero even when JUnit reports a failure. Repeated tests for this account reuse the labelled fixture and confirmed photo operation.
3. Sign out normally and sign in as Ajith (Head Office Manager), then verify staff viewing:

   ```powershell
   $fixtureId = (Get-Content 'D:\FixMyTown\build\live-evidence-fixture-id.txt' -Raw).Trim()
   & $adb -s R5CN20W1GZJ shell am instrument -w -e class 'com.shaheem.buildtrack.LiveEvidenceTest#authorizedManagerOrSupervisorCanViewEvidence' -e allowLiveEvidence true -e defectId $fixtureId com.shaheem.buildtrack.test/androidx.test.runner.AndroidJUnitRunner
   ```

4. In the app, open the fixture through its authorized project; a Manager's My Defects list need not contain another user's report. Tap Retry photograph if a prior view attempted to load before the upload finished. Report outbox errors separately identify metadata and photo states.
5. For an additional manual offline test, create a new clearly labelled fixture as an Engineer while offline, retain its local image, reconnect and use Retry this report. Confirm both statuses finish and the object path does not change. Do not use Wall Crack for this scenario.

Only the opt-in tests write a new labelled fixture. Normal test discovery skips them unless `allowLiveEvidence=true`; no login credentials or tokens are passed as instrumentation arguments.

## Evidence files

- `android-supabase-fresh-validation.log`
- `android-evidence-local-device.log`
- `android-evidence-live-device.log`
- `android-evidence-manager-device.log`
- `evidence-live-tests.log`
- `app/build/reports/tests/testDebugUnitTest/index.html`
- `app/build/reports/lint-results-debug.html`
# Latest follow-up

See [OFFLINE_SYNC_VERIFICATION.md](OFFLINE_SYNC_VERIFICATION.md) for the 26 October physical offline camera/reopen/automatic WorkManager roundtrip, approved Mall membership correction, successful original cracked wall confirmation/download, and fresh unauthorized-access/no-duplicate retry results. Older limitations below describe the earlier verification stage.

