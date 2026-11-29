# BuildTrack testing report — 25 October 2026

## Final verification

| Check | Actual result | Evidence |
|---|---|---|
| Existing project baseline | Build and existing JVM tests passed after genuine UI import/nullability corrections | buildtrack-current-baseline.log; historical buildtrack-baseline*.log |
| Android debug app build | PASS | buildtrack-final-validation.log; app/build/outputs/apk/debug/app-debug.apk |
| JVM tests | 48 passed, 0 failures | app/build/test-results/testDebugUnitTest; app/build/reports/tests/testDebugUnitTest/index.html |
| Android test APK compilation | PASS; execution is separate | assembleDebugAndroidTest in final validation log |
| Android lint | PASS, 0 errors; non-fatal warnings remain | app/build/reports/lint-results-debug.html and text report |
| Firebase Emulator rules | 37 passed, 0 failures; original sixteen cases retained and twenty-one added | project-security-final.log; security-tests/rules.test.mjs |
| Live Open-Meteo endpoint | PASS from development host using documented Colombo example coordinates | weather-live-smoke.json; response included temperature, humidity, precipitation and weather code |
| Current device availability | No connected Android device in final ADB inventory | adb devices returned an empty list |
| Current Room v3 / migration / Compose / camera device tests | COMPILED, NOT EXECUTED for final source | app/src/androidTest; connect a device and rerun |
| Production Firebase / Maps | NOT VERIFIED; no live rules deployed | Manual setup and approval required in FIREBASE_SETUP.md |

## JVM suite detail

- ValidationTest: 13 tests — account forms, defect input and QR handling.
- DefectFilterTest: 7 tests — project/category/priority/status/search/date behavior on fixtures.
- SyncStateTransitionTest: 7 tests — local state/revision/tombstone policy on model fixtures. These do not prove a WorkManager upload ran on a device.
- WeatherApiTest: 4 tests — typed JSON, required-field failure, Retrofit request parameters and HTTP failure using MockWebServer.
- WeatherUtilityTest: 3 tests — weather mappings/advisories and stable coordinate cache key.
- WorkflowTest: 6 tests — claims, roles, transitions, evidence and supervisor policy.
- ProjectManagementTest: 8 tests — project fields/dates/coordinates/status, deadline classification and independent inspection.

## Firebase Emulator coverage

The original sixteen test cases remain. Their write helpers now include metadata required by the extended contract rather than disabling assertions. Additional cases cover:

- Manager project creation with atomic initial membership/activity; Engineer/unauthenticated/incomplete creation denied.
- Project metadata updates, archive and schema validation.
- Trusted directory lookup; directory role writes and unbounded listing denied.
- Enrolled Engineer/Supervisor assignment; unregistered/inactive staff, unrelated Managers, inconsistent membership writes and role promotion denied.
- Atomic removal and subsequent access denial; Manager self-removal/promotion blocked.
- Future deadlines, reassignment and reasoned deadline adjustments with immutable history.
- Assigned staff start/progress/repair submission and protected states.
- Recorded submitter/description/server time; same repairer cannot approve or request rework as inspector.
- Independent Supervisor approval and rework.
- Storage membership/phase restrictions; retained earlier repair photographs and immutable evidence records.

Expected denied writes appear as PERMISSION_DENIED messages in emulator output. The earlier suite hit the rule expression limit on some denials; this has been fixed by conditional workflow dispatch and cached history document values. The current expanded suite passes 52/52 and the unchanged runner's expression-limit check. See EXPRESSION_LIMIT_FIX.md and expression-fix-run-3.log / expression-fix-run-4.log. No tests used the configured live Firebase project or deployed rules.

## Create Project permission regression verification

The focused permission fix passed **47/47 Firestore/Storage emulator tests** on isolated `demo-buildtrack`, including the original 16 tests, all previous 37 tests and 10 new creation regressions. The transaction parity test reads a missing UUID project and atomically creates the project, current Manager membership and CREATE activity. Denial cases cover ordinary roles, unauthenticated sessions, forged claims, invalid UUID/schema/dates/coordinates, forged creators/members, missing atomic records, standalone manager membership and duplicate creation. See `create-project-security-tests.log` and `CREATE_PROJECT_PERMISSION_FIX.md`.

The current JVM suite passed **49/49** tests. Android compilation verification succeeded; lint reported **0 errors and 67 warnings** (`create-project-build.log`). No live rules were deployed and no new on-device acceptance run was performed for this fix.

## Corrections made during verification

1. Fixed unresolved scroll imports and nullable detail access; the baseline failure occurred before tests.
2. Corrected malformed androidx.test runner/rules dependency coordinates.
3. Replaced an API-33-only InputStream call with bounded IO supported by minSdk 26.
4. Updated splash resources to use the compatibility splash theme and post-splash app theme.
5. Replaced composition reads of StateFlow.value with collected state where lint identified them.
6. Added safe v1→v2→v3 migrations instead of deleting cached data.
7. Reworked the migration test to build a historical database from the exported JSON SQL and open it through real Room validation. The earlier helper encountered a serializer/runtime AbstractMethodError; the test is retained, compiled, and still awaits execution on a connected device.

## Earlier device run — historical, not final acceptance

An earlier connected Samsung Android 13 run executed six tests: three Room integration tests passed, two Compose tests failed with no Compose hierarchy, and the then-current MigrationTestHelper failed with a serialization AbstractMethodError. Source/test setup has since changed; these earlier results do not establish the final v3 app launches correctly. No final connected-device rerun was possible because ADB subsequently reported no device. Those failures are not relabeled as passed.

## Pending device/manual checks

Run `.\gradlew.bat :app:connectedDebugAndroidTest` with an unlocked connected device. MigrationTest now tests historical v1 and v2 databases opening as v3. RoomIntegrationTest includes durable non-owner repair evidence/outbox persistence across database reopen. CameraDeviceTest captures and validates a real JPEG; it is not claimed passed. EmulatorWorkflowTest is opt-in and needs Auth/Firestore/Storage emulators, seeded accounts and USB reverse ports; it is not a production test.

Execute DEMO_GUIDE.md end-to-end: Manager creates project → assigns enrolled staff → Engineer reports defect → Manager assigns corrective work/date/time → assigned person starts and submits after-photo → different Supervisor approves or requests rework. Test offline app restart and WorkManager reconnection, camera/location denial, approximate GPS, optical QR scan, Maps key errors, rotation, small screens/tablets and dark mode.

No production readiness claim or guaranteed coursework grade is made. Dependency-version suggestions, deprecated test API suggestions and catalog/style warnings remain non-fatal; do not upgrade Firebase/Kotlin independently without testing compatibility.
