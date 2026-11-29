# Photo evidence service

BuildTrack stores defect photographs in a private Supabase bucket. A Supabase Edge Function authenticates Firebase ID tokens, checks project access through Firestore, and issues temporary upload or download URLs.

The Android client uses evidence API version 2. Firebase project data and photo delivery have separate synchronization states.

## Components

| Component | Repository path |
| --- | --- |
| Edge Function | `supabase/functions/buildtrack-evidence/index.ts` |
| Authorization policy | `supabase/functions/buildtrack-evidence/policy.mjs` |
| Handler tests | `supabase/functions/buildtrack-evidence/handler_test.ts` |
| Reservation migration | `supabase/migrations/202610250001_evidence_reservations.sql` |
| Function configuration | `supabase/config.toml` |
| Android client | `app/src/main/java/com/shaheem/buildtrack/data/remote/EvidenceClient.kt` |

All source paths and commands are relative to the repository root.

## Configure Supabase

1. Select the Supabase project for this installation.
2. Review the reservation migration and apply it through the project's migration workflow. Check migration history first: the SQL creates a table, function, and trigger and is not intended to be reapplied.
3. Create or configure the private `defect-evidence` bucket with a maximum object size of **5,000,000 bytes** and allowed MIME type `image/jpeg`.
4. Review Storage policies so direct client access cannot bypass the evidence function.
5. Make `SUPABASE_URL` and a server-side service credential available to the function. The handler accepts `SUPABASE_SERVICE_ROLE_KEY` or the `default` entry in `SUPABASE_SECRET_KEYS`.

The reservation table uses row-level security and denies direct access to anonymous and authenticated client roles. Server credentials belong only in the backend environment.

## Configure Firebase verification

The `projectId` constant in the Edge Function must identify the Firebase project used by the Android application. The handler verifies Firebase signatures, issuer, audience, token expiry, and required claims.

Supabase JWT verification is disabled for this function in `supabase/config.toml` because callers supply Firebase tokens. The function performs authentication itself, then reads Firestore with the caller's token so published Firestore rules continue to apply.

## Deploy the function

After reviewing the target project and running the [backend checks](testing.md#evidence-service-tests), deploy with an authenticated Supabase CLI:

```powershell
supabase functions deploy buildtrack-evidence --project-ref YOUR_PROJECT_REF --no-verify-jwt
```

Deployment and database migration are separate operations. Confirm both are configured before enabling uploads for an installation.

## Configure Android

Set the deployed endpoint in the repository root's `local.properties`:

```properties
EVIDENCE_FUNCTION_URL=https://your-project-ref.supabase.co/functions/v1/buildtrack-evidence
```

Replace `your-project-ref` with the actual Supabase project reference. The client requires an HTTPS Supabase function endpoint. Rebuild the app after changing the URL.

## Upload and download contract

- Upload authorization binds each photograph to its project, defect, uploader, operation, SHA-256 digest, and byte size.
- Original photographs require the authorized owner and committed defect path. Repair photographs require the current assignee and matching repair evidence record.
- Uploaded bytes are checked for size, hash, and JPEG format before confirmation.
- Retries reuse the reserved operation. A lost response can be recovered by confirming an existing matching object.
- Downloads require active project access and an authorized evidence reference.
- Inspection requires confirmed repair evidence; a metadata commit alone does not establish photo delivery.

Existing oversized or failed local photographs are retained for recovery. Object retention and orphan cleanup require a separate reviewed maintenance process.

## Validation

Use the [testing guide](testing.md) for policy and handler tests. Validate the deployed database, bucket policies, authenticated upload/download, retries, and denied access separately before distributing a configured build. See [troubleshooting](troubleshooting.md#metadata-synchronized-photograph-pending) for photo delivery failures.
