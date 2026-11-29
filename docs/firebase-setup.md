# Firebase and Maps setup

BuildTrack uses Firebase Authentication for staff identity and Cloud Firestore for projects, membership, defects, and activity history. Photo evidence uses the separate [Supabase evidence service](evidence-setup.md).

Commands in this guide run from the repository root.

## Android registration

1. Create or select the Firebase project for this installation.
2. Register the Android application with package ID `com.shaheem.buildtrack`.
3. Download `google-services.json` into `app/google-services.json`.
4. Enable the Email/Password sign-in provider in Firebase Authentication.
5. Create a Cloud Firestore database and review the repository's rules and indexes.

The Android configuration file is local and excluded from Git. The evidence function's Firebase project ID must match this configuration.

## Firestore configuration

The repository includes `firestore.rules` and `firestore.indexes.json`. After running the local rules tests and reviewing the target project, deploy them with an authenticated Firebase CLI:

```powershell
firebase deploy --project YOUR_FIREBASE_PROJECT_ID --only firestore:rules,firestore:indexes
```

Use an explicit project ID and review compatibility before deploying to a project shared with other applications. See [project permission diagnostics](troubleshooting.md#project-creation-denied) for the creation transaction and authorization contract.

Firebase Storage is not the Android application's current photo backend. The retained `storage.rules` file and Storage emulator tests provide legacy policy regression coverage.

## Staff enrollment

Application profiles do not grant privileged roles. A trusted administrator enrolls existing Firebase users in `staffDirectory` and sets their role claims.

1. Register each staff account and complete its display name.
2. Copy the account's actual Firebase Authentication UID.
3. Configure application-default credentials on a trusted workstation, using an Admin SDK credential stored outside this repository.
4. Install the administration dependencies:

```powershell
npm --prefix tools/admin ci
```

5. Enroll the user with an appropriate role:

```powershell
node tools/admin/enroll-staff.mjs REAL_AUTH_UID SITE_ENGINEER
```

Supported roles are `SITE_ENGINEER`, `HEAD_OFFICE_MANAGER`, and `SITE_SUPERVISOR`. Users must sign out and back in after claim changes. Review existing memberships when changing a global role.

An enrolled Manager can create a project through **Manage projects → Add project**, then add enrolled Engineers and Supervisors through **Manage project team**. The app does not grant global roles.

The `tools/admin/provision.mjs` utility supports trusted bulk provisioning using the supplied example project and member JSON files.

## Google Maps

1. Enable Maps SDK for Android in the associated Google Cloud project.
2. Create an API key restricted to the package `com.shaheem.buildtrack` and its signing certificate.
3. Obtain the development certificate fingerprint with `.\gradlew.bat signingReport`.
4. Restrict the key to Maps SDK for Android and add it to `local.properties` as `MAPS_API_KEY`.
5. Add the release certificate when preparing a signed release.

Textual site details and manual coordinate entry remain available when map tiles are unavailable.

## Local emulator testing

Run the rules suite from the project root:

```powershell
.\run-security-tests.ps1
```

The runner installs missing test dependencies and uses the isolated `demo-buildtrack` project. Device workflow tests need additional emulator setup; see [testing](testing.md).
