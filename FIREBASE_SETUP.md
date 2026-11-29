# Firebase and Google Maps setup — BuildTrack

## Firebase console

1. Open your Firebase project. Register an Android app with package **com.shaheem.buildtrack**. Download its configuration into **app/google-services.json**. The existing local JSON has a matching client; do not invent or publish credentials.
2. Authentication → Sign-in method → enable Email/Password. Create/register real test accounts using the app, and copy their Firebase UIDs for project provisioning.
3. Create a Cloud Firestore database. Do not leave permissive test-mode rules enabled.
4. Enable Cloud Storage and create the bucket referenced by your Android configuration. Firebase currently requires the Blaze billing plan for Cloud Storage; check quotas and billing before enabling it. [Official Storage setup](https://firebase.google.com/docs/storage/android/start).
5. From the repository root, with Firebase CLI installed and authenticated, review the target project ID and deploy:

```powershell
firebase deploy --project YOUR_FIREBASE_PROJECT_ID --only firestore:rules,firestore:indexes,storage
```

This command is a manual console step; the implementation session did not deploy to your live project. The new rules target BuildTrack, not old FixMyTown collections. If you still run FixMyTown in the same Firebase project, use a separate development Firebase project or deliberately merge its rules before deployment.

6. Storage rules read Firestore membership/defect documents. Accept the Firebase console/CLI permission prompt to enable that integration if shown. Storage reads require active project access and a path referenced by the current defect. Do not use public download-token URLs.

## Trusted enrollment and in-app project management

For the focused Create Project permission fix, exact Android write fields, test results and the Firestore-rules-only deployment command for the configured project `fixmytown-d6b91`, see [CREATE_PROJECT_PERMISSION_FIX.md](CREATE_PROJECT_PERMISSION_FIX.md). No live deployment has been performed. The required trusted claim is `{"role":"HEAD_OFFICE_MANAGER"}`; a dashboard label or boolean claim does not authorize creation.

New public accounts start as Site Engineer. The Android app cannot grant claims or list Firebase Authentication users. A protected staffDirectory contains only real registered accounts enrolled by a trusted operator.

1. Register the actual staff/test accounts and complete their display names. Copy their Firebase Auth UIDs from the console.
2. On a trusted machine, keep Admin SDK credentials outside this repository. Configure GOOGLE_APPLICATION_CREDENTIALS or supported application-default credentials.
3. In tools/admin run npm install. Run `node enroll-staff.mjs REAL_UID SITE_ENGINEER`, `SITE_SUPERVISOR`, or `HEAD_OFFICE_MANAGER`. The tool verifies the Auth account, sets its claim, and creates its directory entry. Review existing memberships if changing a global role.
4. Sign out/in to refresh claims. Use separate real accounts; emulator test passwords do not authenticate to live Firebase.
5. A Manager now uses **Manage projects → Add project**, enters real project information/dates, and becomes the initial Manager. Open **Manage Project Team**, search an enrolled employee email, enter a reason and add an Engineer or Supervisor.
6. Staff see the project through the membership listener and Room cache. Removal updates the member array and record atomically. Review and reassign open tasks before removing someone.

Project creation/settings/archive/team changes use validated Firestore transactions and immutable project activity records. No paid Cloud Function is required. The existing provision.mjs remains for trusted bulk development provisioning. The obsolete FixMyTown admin-flag script refuses obsolete use.

Live rule deployment requires your explicit approval. This session only changed local files and ran demo emulators. Do not deploy into a shared production project without reviewing compatibility and target project ID.
## Google Maps

1. In Google Cloud, enable Maps SDK for Android and satisfy the project's billing requirements.
2. Create an API key restricted to Android applications. Add package `com.shaheem.buildtrack` and the debug signing certificate SHA-1 from `gradlew.bat signingReport`.
3. Restrict the API to Maps SDK for Android. Add the release certificate separately before distributing a release-signed app.
4. Add `MAPS_API_KEY=YOUR_KEY` to `local.properties` (or set the environment variable), then rebuild.
5. A missing key is shown as a setup message. Coordinates and manual entry still work. The app cannot reliably distinguish every invalid-key/network error; it displays a map loading timeout message.

[Official Maps SDK setup](https://developers.google.com/maps/documentation/android-sdk/get-api-key).

## Isolated Firebase emulator tests

No production accounts are needed for these tests. Use `demo-buildtrack`; do not substitute your live project ID.

```powershell
cd security-tests
npm install
.\node_modules\.bin\firebase.cmd emulators:exec --project demo-buildtrack --only firestore,storage "node --test rules.test.mjs"
```

For the Android SDK-to-emulator workflow test, start the emulators in one terminal:

```powershell
.\node_modules\.bin\firebase.cmd emulators:start --project demo-buildtrack --only auth,firestore,storage
```

In a second terminal, run `node seed-device.mjs` from `security-tests`. For a USB device, use Android SDK `adb reverse tcp:8080 tcp:8080`, and similarly 9099 and 9199. Then from the project root:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest -PfirebaseEmulatorHost=127.0.0.1 -Pandroid.testInstrumentationRunnerArguments.class=com.shaheem.buildtrack.EmulatorWorkflowTest
```

For an Android Emulator, use host `10.0.2.2` instead. Debug builds allow HTTP for local emulators; release does not. Emulator configuration is opt-in and namespaced to a separate FirebaseApp; omit the property to return to the existing live configuration. Rebuild `assembleDebug` without the property before delivering a normal APK. Emulator account passwords are test fixtures only and cannot authenticate to a live service.

## Device launch

Enable Developer options and USB debugging, connect the device, accept its debugging prompt, select it in Android Studio and press Run. For a virtual device choose a Google Play system image API 26 or newer. Test camera capture on a physical device. Location permissions are requested only on demand; no background-location permission is used.

