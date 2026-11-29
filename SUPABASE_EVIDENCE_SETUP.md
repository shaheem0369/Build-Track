# BuildTrack evidence integration — deployment approval pending

**Current update (26 October 2026):** The user has applied the migration and deployed protocol v2. Read-only dashboard checks and real Android upload/download/authorization tests now passed. Do not reapply or redeploy the historical instructions below automatically. See `ANDROID_SUPABASE_VERIFICATION.md` for current results, remaining checks and installation steps. Wall Crack was already deleted before the update; the user requested that it remain deleted and approved a separate live fixture instead.

Android package: `com.shaheem.buildtrack`  
Firebase project: `fixmytown-d6b91`  
Supabase function: `https://bddwlcznllmcskisgjrz.supabase.co/functions/v1/buildtrack-evidence`  
Private bucket: `defect-evidence`

## Current state

The Android implementation and corrected backend source are local. Nothing has been deployed, installed on a device, deleted from a device, or changed in Firebase billing. Firebase Authentication, Firestore data structures, published rules, roles, package ID and signing configuration are unchanged.

The APK requires evidence API version 2. The currently deployed version 1 function cannot serve this APK's evidence requests. Local reports/photos remain queued until the backend upgrade is approved and deployed. Do not distribute this APK as a completed production integration before that upgrade and live testing.

## Confirmed defect in the supplied deployed source

The old `action === "upload"` / after-photo branch checks only `assignedTo === uid` and `status === "IN_PROGRESS"`. Its path regular expression permits any `after_<suffix>.jpg` for that user and defect. It never binds a repair upload to a particular committed evidence record. Consequently an assigned repairer can mint upload URLs for arbitrarily many object names during one repair.

The old `upsert: false` setting already prevents ordinary overwrite; the missing control is authorization of each evidence slot. Merely checking a prefix or using a client-generated UUID would not fix it.

## Local backend correction to approve

1. Apply `supabase/migrations/202610250001_evidence_reservations.sql` to this Supabase project. It creates a server-only reservation registry with RLS enabled and no client policies, immutable identity/hash/size fields, and created/confirmed timestamps. It does not modify Storage-managed tables. Configure the existing private bucket separately in Supabase Storage settings with a maximum of 5,000,000 bytes and allowed MIME type image/jpeg. This SQL has not been applied or tested against a live PostgreSQL database.
2. Replace `buildtrack-evidence` with `supabase/functions/buildtrack-evidence/index.ts` and its imported `policy.mjs`. Keep function-level Supabase JWT verification disabled as specified in `supabase/config.toml`; the function itself verifies Firebase RS256 signatures, issuer, audience, expiry and required token claims. This matches the Firebase-token authentication model of the supplied function.
3. Retain the server-side `SUPABASE_URL` and either `SUPABASE_SECRET_KEYS.default` or `SUPABASE_SERVICE_ROLE_KEY`. No Firebase admin credential is needed: Firestore REST reads use the caller's actual Firebase ID token and existing published rules. Never place Supabase server secrets in Android or `local.properties`.
4. Inspect existing Storage policies before rollout: clients must not have another route to INSERT, UPDATE or DELETE this bucket's objects. Bucket privacy alone does not establish those write restrictions. The supplied source does not expose the project's current Storage policies, so they could not be audited here.

No Firebase rule deployment is required. The candidate reads existing projects, active memberships, defects and evidence records and writes audit reservations only to Supabase.

## Subsequent security review

The local handler additionally enforces a single Firebase audience string, safe integer/chronological token timestamps, typed upload manifests and typed Firestore membership/evidence arrays. Request bodies are limited to 4096 UTF-8 bytes while streaming, including chunked bodies. Firestore reads use the caller's token, reject redirects and have a 10-second timeout. The function does not use Firebase admin credentials or bypass published Firestore rules.

Original uploads remain restricted to the owner and exact committed path. Repair uploads remain restricted to the current assigned submitter and matching immutable evidence record. Current and historical repair downloads now both require that record's uploader and operation to match the object path; object paths must also match the requested defect and stored project.

A new signed upload is issued only when Storage explicitly reports a missing object. Access failures and outages return an error without signing. Wrong-size, non-JPEG or wrong-hash objects are never confirmed or overwritten. The SQL trigger also prevents clearing or changing a previously recorded confirmation timestamp. Apply the reviewed SQL before deploying the function; its reservation table is required.

## Deployment instructions — for later manual execution

These commands are instructions only; none were executed during this review.

1. In Supabase project `bddwlcznllmcskisgjrz`, run the reviewed migration `supabase/migrations/202610250001_evidence_reservations.sql` in SQL Editor before deploying the function. Confirm the bucket remains private, has the intended 5 MB/JPEG limits, and that no other Storage policies grant client writes to it. If you already applied an earlier copy of this migration, do not rerun its CREATE statements: use a forward migration to apply the updated grants and replace the trigger function and its EXECUTE grants, and update the size constraint through a reviewed forward migration. Do not delete existing reservations or files exceeding the new limit.
2. Keep `SUPABASE_URL` and the existing server secret configured in Edge Function secrets. No new client secret is needed. The registry table is server-only; keep its RLS enabled and do not add anon/authenticated policies.
3. From `D:\FixMyTown`, with Supabase CLI installed, authenticate and deploy only this function:

   ```powershell
   supabase login
   supabase functions deploy buildtrack-evidence --project-ref bddwlcznllmcskisgjrz --no-verify-jwt
   ```

   Deploy the complete local function directory so the `policy.mjs` import is bundled. Supabase Edge Functions supports the `export default { fetch: handle }` format used here. Disabling the Supabase gateway JWT check is necessary for this Firebase-token handler: it does not disable the function's Firebase signature verification. Do not disable the in-function checks.
4. Verify missing, invalid, expired and wrong-project tokens return 401. Verify unrelated/inactive users and arbitrary original/repair paths are denied. Then use dedicated staff accounts and a new fixture for authenticated original upload, repair submission, signed download, overwrite rejection and interrupted-upload recovery. Do not use Wall Crack as a fixture. `node tools/evidence-smoke.mjs` supports the original-photo live checks described below.
5. Keep the Android contract at version 2. Use the same package, signing identity and existing Room data when updating a device. No Firebase deployment is needed. Existing issued upload URLs can remain usable for up to two hours, so review the old URL window/orphans separately without automatic deletion.

Local checks can be repeated with:

```powershell
node --test security-tests/evidence-policy.test.mjs
deno test --allow-env supabase/functions/buildtrack-evidence/handler_test.ts
deno check supabase/functions/buildtrack-evidence/index.ts
```

Official references: [deploying an Edge Function](https://supabase.com/docs/guides/functions/deploy), [supported fetch-handler format](https://supabase.com/docs/reference/server/usage-examples), [Firebase ID token verification](https://firebase.google.com/docs/auth/admin/verify-id-tokens).

## Authorization and retry contract

All function requests include `version: 2` and `Authorization: Bearer <current Firebase ID token>`. Android refreshes that token once on HTTP 401. The function derives project and uploader from Firestore and verified identity, rather than accepting them from the upload request.

- `prepare`: accepts `defectId`, `operationId`, `kind` (`before`/`after`), byte `size`, and lowercase `sha256`. It derives the canonical path compatible with existing Firestore rules. It returns `path` and either `uploaded: true` or `uploaded: false` with `signedUploadUrl`.
- `confirm`: accepts the same immutable manifest. It verifies stored byte length, JPEG header and SHA-256 before returning `uploaded: true`. It never repairs a conflict by overwriting or deleting an object.
- `download`: accepts `defectId` and `path`. It verifies active project membership and an exact current or historical Firestore evidence link, plus a confirmed reservation, then returns `signedDownloadUrl` valid for 60 seconds.

Original uploads require the owner and exact committed `imagePath`. Repair uploads require the exact committed `repairImagePath`, matching `repairSubmittedBy`, current assignee, and an immutable `defects/{id}/evidence/after_{operationId}.jpg` record with matching uploader, path and operation. The path must also occur in `repairEvidencePaths`. The Firestore transaction consumes the existing IN_PROGRESS → READY_FOR_INSPECTION transition before signing is possible. Rework needs the existing authorized supervisor transition before another repair submission can be committed.

Repair metadata therefore reaches READY_FOR_INSPECTION before its photo bytes necessarily arrive. Android keeps photo status separate, retains the local repair outbox, and requires a confirmed cloud photograph before inspection. Existing Firestore rules still independently control status transitions; they do not verify Supabase bytes. Other clients must respect the same evidence gate.

Reservations bind a path to one uploader, defect, operation, hash and size. Duplicate `prepare` calls cannot alter that identity. A lost upload response is recovered by verifying the existing object on the next `prepare`, without uploading another object. Unconfirmed object conflicts require exact byte verification, otherwise they remain errors. Object deletion/replacement is never an automatic retry action. Corrupt or unexpected bytes in an immutable slot require an explicit reviewed recovery procedure and a new authorized operation.

Supabase signed upload URLs remain valid for the platform's two-hour window; download URLs expire in 60 seconds. Previously issued version 1 upload URLs may remain usable until they expire after rollout. Review orphan objects created under the old authorization logic separately; no cleanup or deletion is included. Membership is rechecked on every function request, but an already issued signed URL remains a bearer capability until expiry.

## Android and existing data

The Firebase Storage SDK and upload/download calls have been removed. `EvidenceClient` obtains temporary URLs from the function and transfers bytes directly to Supabase. It sends Firebase tokens only to the function, checks the returned HTTPS Storage host/path, disables redirects, and does not persist signed URLs. The public endpoint can be overridden with `EVIDENCE_FUNCTION_URL` in `local.properties` or the build environment; it requires no Supabase key.

Room version 4 adds only `metadataSyncStatus` and `evidenceStatus` using an additive migration. Database names, per-account isolation and old paths remain unchanged. Already synced rows are marked as previous-storage evidence rather than falsely claimed as uploaded to Supabase. Unsynced rows and their original paths are retained.

The outbox commits defect metadata and its canonical intended path to Firestore first, under existing validation rules. Only then does it upload the original/repair photo. The aggregate outbox remains pending until evidence is confirmed. WorkManager retains CONNECTED constraints and exponential backoff. Repeated attempts reuse the same operation and object path. Failed metadata/evidence have separate visible states. Pending records cannot be discarded, replaced or deleted through the application until synchronization succeeds. Cancellation does not acknowledge an unfinished operation.

Imported/camera files stay in private Android storage. New repair outbox photos also get local photo records. Firestore evidence refresh preserves their local paths. Downloads are bounded to 5,000,000 bytes and atomically saved through unique temporary files. The code does not clear storage or use destructive Room migrations.

The existing Wall Crack report and photo have not been accessed or modified on a device. There was no connected device available to verify them directly. Updating must use the existing signing identity and an in-place app update; do not uninstall, clear app data or delete databases/photos.

Already synchronized Firebase Storage objects are not automatically copied into Supabase. Local copies remain viewable. A remote-only legacy image requires a separately reviewed migration preserving its existing object path and creating a verified reservation, or an explicit reattachment workflow. This integration does not falsely mark those files as migrated.

Firebase emulator mode is prevented from sending emulator JWTs to production Supabase. The old `EmulatorWorkflowTest`, which assumes Firebase Storage upload success, now requires a dedicated local evidence service adaptation; it is not evidence of end-to-end Supabase coverage.

## Validation and remaining live checks

See `SUPABASE_EVIDENCE_TEST_RESULTS.md` for executed results and limitations. After backend approval/deployment:

1. Connect a device with the existing app/data and sign in normally. Verify Wall Crack and its local photograph before and after an in-place update.
2. Create a separate test report offline with a new photo. Reconnect and verify metadata synchronization precedes upload and both statuses finish successfully.
3. Have an authorized manager assign a separate fixture, the assignee start and submit repair evidence, and another supervisor inspect it after the photograph is available. Confirm unrelated and inactive staff cannot sign uploads or downloads, and uncommitted after paths are denied.
4. Interrupt connectivity after a PUT, then restore it. Verify the same object path/hash is confirmed, one evidence/history operation exists, and WorkManager eventually completes. No existing Wall Crack record is used as a test fixture.
5. Optionally run `node tools/evidence-smoke.mjs`. Without fixture environment variables it performs only missing/invalid-token 401 checks. With `BUILDTRACK_FIREBASE_ID_TOKEN`, `BUILDTRACK_TEST_PROJECT` and `BUILDTRACK_TEST_JPEG`, it creates a new `[Evidence test]` defect using the existing Firestore rules, tests original upload/download, denied arbitrary paths, changed-hash rejection, duplicate PUT rejection and lost-response retry, and retains the fixture for audit. Set the token privately in the process environment; do not paste it into chat or commit it. This script does not replace device/repair-role testing.

Only after these checks should this become a production release.

References: [Supabase signed upload URL semantics](https://supabase.com/docs/reference/javascript/file-buckets-createsigneduploadurl), [uploading through a signed URL](https://supabase.com/docs/reference/javascript/storage-from-uploadtosignedurl), [Edge Function authentication](https://supabase.com/docs/guides/functions/auth).

## 5 MB limit and migration correction

The effective limit is decimal **5 MB = 5,000,000 bytes**, consistently used by the SQL reservation check, the exported Edge Function constant, Android upload/download validation, JPEG output validation and the optional live smoke script. No implementation requirement needs the former 15 MB allowance. Configure the existing bucket as private with the matching limit and JPEG MIME restriction through Supabase Storage settings; the SQL no longer updates `storage.buckets`.

The migration now has explicit BEGIN/COMMIT and revokes all PUBLIC, anon and authenticated privileges on the trigger function as well as its table. Trigger execution remains attached to the table; Android does not invoke that function directly. Identity, uniqueness, lowercase SHA-256, RLS and immutable confirmation protections remain intact.

Gallery imports are bounded to 5 MB and encoded to bounded JPEGs. New camera sources are sampled to at most 2048 pixels per dimension, have EXIF orientation applied, and are recompressed at decreasing quality until their actual JPEG file fits the limit. Only a newly captured, unattached source is removed after a successful normalized copy. Existing saved or queued photographs are never recompressed or overwritten automatically. Existing files larger than 5 MB remain on the device and will require a reviewed copy/reattachment recovery before upload; do not discard their pending report to resolve that error.

Before setting `confirmed_at`, the Edge Function compares downloaded Storage bytes against the immutable reservation's size, enforces the 5 MB cap and JPEG prefix, and compares the SHA-256 digest. Wrong-size, wrong-hash and non-JPEG fixtures leave confirmation unset in local tests. Confirmed retries reuse the prior verified reservation without creating new objects.

This migration has not been executed, even locally. SQL assertions are static checks, not PostgreSQL execution. No bucket setting, production row, object or deployed function was changed.
