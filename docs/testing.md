# Testing

BuildTrack separates Android tests, backend policy checks, and live device validation. Run the commands below from the repository root unless otherwise stated.

## Android unit tests and lint

Use Android Studio's bundled JDK or configure a compatible `JAVA_HOME` before invoking the wrapper.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

The JVM suite covers validation, filters, workflow authorization, project deadlines, synchronization state, weather requests, and the evidence client. Lint and unit-test reports are generated under `app/build/reports`.

## Instrumentation tests

Connect an Android device or start an emulator running API 26 or later:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest
```

The instrumentation sources cover Room persistence, migrations from schema versions 1–3 to version 4, Compose UI, camera capture, and evidence compression. Some tests require a physical device or explicit test arguments.

Live evidence and physical offline roundtrips are opt-in. Review their source, required instrumentation arguments, and target accounts before using them with real projects.

## Firebase rules tests

On Windows, run:

```powershell
.\run-security-tests.ps1
```

The runner installs missing npm dependencies, launches Firestore and Storage emulators under `demo-buildtrack`, runs the rules suite, and checks the output for Firestore expression-limit failures.

For a manual run, change into `security-tests`:

```powershell
npm ci
.\node_modules\.bin\firebase.cmd emulators:exec --project demo-buildtrack --only firestore,storage "node --test rules.test.mjs"
```

The suite loads the repository's rules and exercises project membership, role claims, atomic workflow/history changes, project administration, and legacy Storage permissions.

## Evidence service tests

Run the Node.js policy and static configuration checks:

```powershell
node --test security-tests/evidence-policy.test.mjs
```

Run the Edge Function handler tests with Deno:

```powershell
deno test --allow-env --allow-net --allow-read supabase/functions/buildtrack-evidence/handler_test.ts
```

The handler tests use controlled service fixtures to exercise request validation, authorization, reservations, byte confirmation, and retry behavior. They do not verify a deployed PostgreSQL instance or bucket policy.

## Android-to-emulator workflow

1. From `security-tests`, install dependencies and start the isolated services:

```powershell
npm ci
.\node_modules\.bin\firebase.cmd emulators:start --project demo-buildtrack --only auth,firestore,storage
```

2. In another terminal in `security-tests`, run `node seed-device.mjs`.
3. For a USB device, reverse ports 8080, 9099, and 9199 with Android SDK `adb reverse`.
4. From the repository root, run:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest -PfirebaseEmulatorHost=127.0.0.1 -Pandroid.testInstrumentationRunnerArguments.class=com.shaheem.buildtrack.EmulatorWorkflowTest
```

Use `10.0.2.2` as the host for an Android Emulator. Rebuild without `firebaseEmulatorHost` when returning to the normal service configuration. This legacy emulator workflow is separate from end-to-end Supabase evidence validation.

## Manual acceptance

Follow the [application workflow](workflow.md), including offline restart and reconnection, independent inspection, denied permissions, and failed-upload recovery. Recheck access removal and conflicting edits with separate accounts.

## Reports

Generated logs, APKs, and test reports are excluded from Git. Regenerate them when validating the current source and record the tested revision, environment, commands, and results in the relevant issue or pull request.
