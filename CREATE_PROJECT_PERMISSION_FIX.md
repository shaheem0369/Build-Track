# Create Project permission fix

The Android Create Project flow writes directly to Firestore. A published `allow write: if false` on projects/members rejects that transaction. The local rules now validate the exact Android transaction, including its activity record. These files have not been deployed; the published rules still need an approved manual deployment. Live rules were not independently downloaded during this fix.

## Actual Android contract

`ProjectRepository.save` uses a Firestore transaction, not three independent saves. It generates lowercase UUID v4 project and mutation IDs, reads `projects/{projectId}` to ensure it does not exist, then writes all three documents atomically:

| Document | Exact fields on creation |
| --- | --- |
| `projects/{projectId}` | `projectName`, `projectDescription`, `siteAddress`, `buildings`, `latitude`, `longitude`, `startDate`, `expectedCompletionDate`, `status`, `updatedAt`, `lastMutation`, `membershipTarget`, `membershipAction`, `memberUids`, `createdBy`, `createdAt` |
| `projects/{projectId}/members/{authenticatedUid}` | `fullName`, `role`, `active`, `assignedAt`, `updatedAt` |
| `projects/{projectId}/activity/{lastMutation}` | `type`, `actorUid`, `subjectUid`, `note`, `updatedAt` |

Project name is 3–200 characters, description 10–2000, address 3–300 and buildings 1–300. Latitude is numeric in [-90,90], longitude in [-180,180]. Dates are integer epoch milliseconds: start > 0 and completion >= start. Status is ACTIVE, ON_HOLD, COMPLETED or ARCHIVED. Creation timestamps use server timestamps; unknown project/member fields are denied.

`createdBy` must equal the authenticated UID. The initial allowed membership list must be exactly `[authenticatedUid]`. Initial membership must be active with role HEAD_OFFICE_MANAGER, a name of at most 80 characters, and server assignment/update timestamps. `membershipTarget` is empty and `membershipAction` is NONE. The matching immutable activity has type CREATE, the same actor, an empty subject, a 5–1000 character note and server update time.

Rules use `getAfter()` to require the initial membership and matching activity in the same atomic commit. The member rule checks the new parent after the commit. An initial manager cannot create a different manager's membership, add extra initial members, create standalone manager membership, overwrite an existing creation record or grant privileged roles through profile fields. Existing Engineer/Supervisor team enrollment remains restricted to the trusted staff directory.

## Trusted authorization and diagnostics

The trusted Firebase ID-token custom claim is **`{"role":"HEAD_OFFICE_MANAGER"}`**. HEAD_OFFICE_MANAGER is the value of `role`, not a boolean claim key. `Workflow.role` and Firestore's `globalManager()` use this exact value. User profile/dashboard labels do not authorize creation. The repository now forces ID-token refresh before online administration. Claims must be assigned by an authorized Admin SDK operator; Android cannot assign them.

The Create Project action now identifies permission failures separately from connection failures. Logcat tag `BuildTrackFirebase` records only a fixed operation label and the actual Firestore enum code, for example `operation=project_create firestore_code=PERMISSION_DENIED`. It does not log tokens, credentials, document contents, account identifiers or exception messages.

## Modified implementation and tests

- `firestore.rules`: UUID/creation schema checks and reciprocal atomic initial-manager validation. Defect reporting, assignments, history, supervisor workflow and Storage rules were preserved.
- `app/src/main/java/com/shaheem/buildtrack/data/repository/ProjectRepository.kt`: fresh trusted claim and captured/validated manager display name.
- `app/src/main/java/com/shaheem/buildtrack/ui/AppViewModel.kt`: actual Firestore code logging and actionable error messages.
- `app/src/main/java/com/shaheem/buildtrack/ui/ProjectManagementScreens.kt`: explicit create/update operation labels.
- `app/src/test/java/com/shaheem/buildtrack/WorkflowTest.kt`: exact claim versus dashboard/boolean role checks.
- `security-tests/rules.test.mjs`: Android UUID fixtures, transaction parity test and adversarial creation cases.
- Documentation: this report, `FIREBASE_SETUP.md`, `TESTING_REPORT.md`.

## Verification

- Firestore + Storage emulators, isolated `demo-buildtrack`: **47 passed, 0 failed, 0 skipped**. All original 16 security tests remain; the previous suite of 37 plus 10 new regression tests passed. New cases cover successful transaction creation, Supervisor/anonymous/forged-claim denial, UUIDs, creator/member binding, initial role/timestamps, missing atomic records, standalone privilege attempts, schema/dates/coordinates and duplicate creation.
- JVM tests: **49 passed, 0 failures/errors**.
- Kotlin/Android compilation verification succeeded. Lint: **0 errors, 67 warnings**.
- Evidence: `create-project-security-tests.log`, `create-project-build.log`, `app/build/test-results/testDebugUnitTest/`, `app/build/reports/lint-results-debug.html`.
- Live Firebase and on-device Create Project were not exercised. No rules were deployed. No application architecture or database migration was introduced for this fix.

To repeat the security suite with the installed local CLI:

```powershell
Set-Location D:\FixMyTown\security-tests
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
$env:PATH="$env:JAVA_HOME\bin;$env:PATH"
$env:FIREBASE_EMULATORS_PATH='D:\FixMyTown\build\firebase-emulators'
.\node_modules\.bin\firebase.cmd emulators:exec --project demo-buildtrack --only firestore,storage "node --test rules.test.mjs"
```

## Manual deployment, only after approval

The local Android Firebase configuration identifies project **fixmytown-d6b91**. Verify that target against your Firebase Console before publishing. Save a copy of the currently published rules for rollback, particularly if other clients share the project. These commands publish only Firestore rules and have not been executed:

```powershell
Set-Location D:\FixMyTown
.\security-tests\node_modules\.bin\firebase.cmd login
.\security-tests\node_modules\.bin\firebase.cmd projects:list
.\security-tests\node_modules\.bin\firebase.cmd deploy --project fixmytown-d6b91 --only firestore:rules
```

`firebase.json` points to the root `firestore.rules`. The [Firebase CLI partial deployment documentation](https://firebase.google.com/docs/cli#partial_deploys) describes selective deployment. Alternatively, paste the entire local `firestore.rules` into Firestore Database → Rules in that verified project and click Publish after approval; replacing only the two deny-all lines is insufficient because the helper/activity rules are also required.

After publication, sign out/in with an account whose trusted role claim was assigned by your administrator. Create a valid project and verify all three documents above appear together, the creator sees it in their project list, and Engineer/Supervisor accounts cannot create projects. If Save fails, inspect the `BuildTrackFirebase` Logcat tag for the actual error code. Until publication, the old deny-all rules will continue rejecting creation.
