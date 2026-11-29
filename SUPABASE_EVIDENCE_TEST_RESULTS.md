# Supabase evidence integration validation

## Current Android/device verification (26 October 2026)

See `ANDROID_SUPABASE_VERIFICATION.md` for the complete current report. Fresh Gradle validation completed with **89 tasks executed**, **61 JVM tests passed**, and lint **0 errors / 70 warnings**. The connected Samsung passed **9 local device tests**, a real authenticated **Engineer upload/download/retry/403 test**, and a real authenticated **Manager download test**. The source and downloaded JPEG hashes matched; confirmed retry issued no PUT and unauthenticated public read was denied.

Wall Crack's pre-update row was already deleted. Per the user's explicit choice, it remains deleted and unchanged; the retained **1,686,111-byte** original photograph has the same path and SHA-256 as the pre-update backup. Exactly one labelled test fixture was created and retained for audit. No authentication preferences or tokens were exported. No backend changes, SQL execution or billing changes were performed by this follow-up.

The bucket's Public switch was verified OFF, its 5 MB size limit and JPEG/PNG MIME settings were observed, and the dashboard listed no bucket/global Storage policies. Physical network-reconnection WorkManager testing, the full live repair/inspection cycle and a separate Supervisor viewing session remain unverified. Earlier pending/deployment statements below are historical.

## Latest: 5 MB migration and image-limit correction (26 October 2026)

No migration was run and no backend was deployed. No bucket setting or existing device evidence was modified.

- **16 policy/static configuration tests passed**, including 5,000,000-byte acceptance, 5,000,001-byte rejection, matching SQL/Android/Edge limits, transaction boundaries, no Storage-table updates and trigger-function privilege revocation.
- **3 Deno handler tests passed**, with type-checking. The HTTP-boundary fixture explicitly checks that wrong actual byte sizes, wrong SHA-256 digests and non-JPEG content leave `confirmed_at` unset; correct stored bytes are confirmed on a retry without a new upload.
- **58 Android JVM tests passed**, including an exact-limit upload and rejection of an oversized file before any network request, with its local file retained.
- `assembleDebug`, `assembleDebugAndroidTest` and `lintDebug` passed. Lint: **0 errors, 70 warnings**. Log: `evidence-5mb-validation.log`.
- New `EvidenceCompressionTest` compiles in the instrumentation APK. It exercises actual JPEG compression, dimension/byte bounds, EXIF rotation and unchanged source bytes. It was **not executed**: `adb devices` reported no device/emulator.
- SQL validation is static only. PostgreSQL privileges, trigger execution and transaction behavior have not been exercised against a database because the migration must not be run yet. Live authenticated Supabase upload/download/retry remains pending deployment and a test session.

The effective limit is decimal **5 MB = 5,000,000 bytes**. The SQL no longer configures the bucket. Set the private bucket limit/MIME restrictions separately through Supabase Storage settings. Android now bounds uploads/downloads and encoded JPEG outputs to this limit; new camera captures are normalized before attachment. Existing oversized evidence is preserved and is not automatically rewritten to fit.

Local validation performed 25 October 2026, Asia/Colombo.

## Subsequent Edge Function security review

The follow-up review changed only backend code, backend tests, the pending SQL migration and these documentation files. No Android code, Firebase rules, Room migration, WorkManager code, signing configuration or production resource was changed.

- Policy suite: **14 passed**, 0 failed (`evidence-policy-tests.log`).
- Deno handler suite/type-check: **3 passed**, 0 failed (`evidence-handler-tests.log`). Real test RSA signatures are verified; Firestore/PostgREST/Storage responses remain mocked.
- Existing Firebase rules suite against local Firestore/Storage emulators: **52 passed**, 0 failed (`evidence-review-firestore.log`). Expected PERMISSION_DENIED messages are negative-test output. No rules were deployed.
- Existing `assembleDebug` and `testDebugUnitTest`: **BUILD SUCCESSFUL**, all tasks up-to-date (`evidence-review-android.log`). The cached test report contains **57 passed**, 0 failed; Android unit tests were not forced to execute again because Android source was unchanged.

New assertions cover wrong issuer/audience (including an audience array), expiry and missing claims, forged signatures, rejected HMAC algorithms, malformed timestamps and role claims, inactive/mismatched memberships, Firestore permission denial, coercible array identifiers/hashes, exact original ownership, exact repair records, failed Storage reads without URL issuance, incorrect stored hashes, and bounded streamed UTF-8 bodies. Existing lost-response and immutable-operation retry tests continue to pass.

The pending SQL now revokes PUBLIC access as well as anon/authenticated grants and makes confirmation timestamps immutable after first confirmation. No live PostgreSQL migration or storage overwrite test was performed. These and authenticated production/device checks still require the later manual rollout described in `SUPABASE_EVIDENCE_SETUP.md`.

The unsigned PowerShell wrapper for rules tests was blocked by Windows execution policy. The installed Firebase emulator CLI was run directly instead; no execution-policy change was made.

## Executed

| Check | Result |
| --- | --- |
| `assembleDebug` | Passed; APK at `app/build/outputs/apk/debug/app-debug.apk` |
| `testDebugUnitTest` | 57 tests passed, 0 failed, 0 skipped |
| New `EvidenceClientTest` | 8 tests passed using a local HTTPS MockWebServer |
| `assembleDebugAndroidTest` | Passed; instrumentation test APK compiled |
| `lintDebug` | Passed: 0 errors, 70 warnings |
| `node --test security-tests/evidence-policy.test.mjs` | 10 passed |
| Deno type-check of Edge Function `index.ts` | Passed |
| Deno handler HTTP-boundary test | 1 passed, with multiple authorization/retry assertions |
| `tools/check-evidence-migration.py` | Passed against exported Room v3/v4 schemas and actual migration SQL |
| Live Edge Function request without Firebase token | HTTP 401 |
| Live Edge Function request with invalid Firebase token | HTTP 401 |
| `adb devices` | No connected device or emulator |

The HTTPS client tests verify Firebase bearer placement, token refresh on 401, immutable PUT bytes, unchanged operation/hash during lost-response retry, 403 handling, rejection of old signer responses, signed-host restrictions, conflict confirmation, and private atomic downloads. Tokens in these tests are fake fixture strings. They do not authenticate with Firebase production.

The Deno handler test verifies real RSA-signed fixture JWTs with mocked Google JWKS, Firestore, Supabase PostgREST and Storage HTTP responses. It confirms that an assigned IN_PROGRESS repairer cannot mint an uncommitted object path, that only the committed repair/evidence slot can reserve bytes, and that prepare/confirm recover an already-uploaded object without signing another PUT. It also checks pending-download rejection, immutable manifest conflicts, unrelated paths, reassignment and deletion. It does not exercise production Firestore rules, PostgreSQL constraints or the Supabase storage server.

The desktop SQLite test preserves a synthetic Wall Crack draft, revision and photo record/path while running the actual 3→4 migration statements, then compares all table columns to the exported v4 schema. Android instrumentation additionally includes historical 1/2/3 migration cases, including a Wall Crack fixture, but these could only be compiled here.

## Not executed / approval-dependent

- No backend deployment or SQL migration was run. The deployed function still contains the supplied version 1 authorization logic until the reviewed correction is approved and deployed.
- No actual Firebase-authenticated Supabase upload, signed download or storage retry was run. No valid authenticated test session was available and the corrected backend is not deployed. Requirement 18 is therefore still pending.
- No device instrumentation, physical offline/reconnect WorkManager scenario, cross-role repair submission/inspection, in-place update or actual Wall Crack data inspection was run. No device was connected.
- Existing `EmulatorWorkflowTest` expects Firebase Storage uploads and needs a local evidence service adaptation. Emulator JWTs are intentionally prevented from reaching the production Supabase function.
- No live PostgreSQL/RLS migration verification, inventory of existing Storage policies, legacy Firebase-to-Supabase object migration or audit of previously issued URLs/orphans was performed. These require authorized backend access and review.
- Nothing was installed or uninstalled. Existing private device files/databases and signing configuration were not changed. Firebase billing was not modified.

The authentication-free live smoke checks used `tools/evidence-smoke.mjs`; its log explicitly records that authenticated tests were not run. The same script includes an opt-in authenticated original-photo fixture test after deployment. Device and after-repair role tests remain separate.

## Logs and reports

- `supabase-validation.log`: final Gradle build/unit/instrumentation-compilation/lint run.
- `app/build/reports/tests/testDebugUnitTest/index.html`: detailed unit results.
- `app/build/reports/lint-results-debug.html`: lint report.
- `evidence-policy-tests.log`: pure backend authorization tests.
- `evidence-handler-tests.log`: handler test and type-check.
- `evidence-backend-check.log`: standalone Edge Function type-check.
- `evidence-migration-tests.log`: desktop migration preservation test.
- `evidence-live-tests.log`: live unauthenticated/invalid-token checks and explicit authenticated-test skip.

An initial HTTPS test run failed because the mock certificate lacked the loopback IP SAN; the certificate fixture was corrected and all eight transport tests subsequently passed. Initial handler-test iterations corrected response-body typing and incomplete mock HTTP paths; the final handler test passed. These were test-fixture repairs, not successful production integration tests.

See `SUPABASE_EVIDENCE_SETUP.md` for the exact backend changes requiring approval and the rollout/live-test procedure.
