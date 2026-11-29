# Troubleshooting

## Project missing from the app

Confirm that the signed-in user is an active member of the project and is included in the project's member UID list. A registered account or staff-directory entry alone does not grant project access.

Use an enrolled Manager account to assign members through **Manage project team**.

## Project creation denied

Check the user's `HEAD_OFFICE_MANAGER` claim and refresh the session after enrollment. A profile label or a boolean admin flag does not grant the Manager role.

The creation transaction must atomically create the project, its initial active Manager membership, and matching activity. Confirm that the deployed rules match the current repository and review the target Firebase project.

See [Firebase setup](firebase-setup.md).

## Metadata synchronized, photograph pending

Review the photo error separately from the metadata status. Check:

- The configured evidence endpoint and protocol version.
- The function's Firebase project ID.
- Active project membership and the required uploader or assignee role.
- The committed evidence path and repair evidence record.
- The local JPEG's availability and size, up to 5,000,000 bytes.
- Supabase bucket configuration, reservation migration, and function credentials.

Retain the local report and photograph while recovering the upload. See [evidence setup](evidence-setup.md).

## Map unavailable

Confirm that Maps SDK for Android is enabled, the key is restricted to the correct package and signing certificate, and the device has connectivity. Rebuild after changing `MAPS_API_KEY`.

Manual coordinates and textual site details remain available.

## Rules test fails

Run the rules suite against `demo-buildtrack` using the root test runner. Expected denial cases may print `PERMISSION_DENIED`; use the test summary and exit status to determine the result.

The runner also treats Firestore's 1,000-expression warning as a failure. Keep project and workflow authorization checks intact when investigating an evaluation limit.

See [testing](testing.md) for commands and emulator ports.

## Changed role not reflected

Sign out and back in to refresh the Firebase ID token. Confirm both the trusted global role claim and the active project membership role. The Android app does not grant global roles.
