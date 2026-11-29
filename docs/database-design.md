# Data model and synchronization

BuildTrack stores working data in an account-specific Room database and synchronizes authorized records with Firestore. Photographs are stored in Supabase through the [evidence service](evidence-setup.md).

## Local database

`BuildTrackDatabase` uses schema version **4**. Each account has a private `buildtrack-<SHA-256 UID>.db` database. Exported schemas are retained in `app/schemas`.

| Table | Purpose |
| --- | --- |
| `defects` | Defect content, location, assignment, repair details, local photo paths, and durable synchronization state |
| `projects` | Cached project details, dates, status, and authorization |
| `project_members` | Cached staff names, roles, membership state, and assignment dates |
| `users` | Account profile cache |
| `defect_photos` | Supporting photograph metadata |
| `defect_history` | Cached workflow history |
| `weather` | Last successful weather sample for each location |

The defect outbox includes a stable local ID, revision, operation ID, pending action, and acting user. Overall synchronization, metadata synchronization, and evidence delivery are tracked separately.

Project-authorized queries control visible cached data. Pending operations remain available for recovery after an access change; cached records do not grant server privileges.

## Schema migrations

Explicit migrations preserve existing records:

- **1 → 2:** Add project authorization, membership, and outbox metadata; normalize legacy synchronization states.
- **2 → 3:** Add project dates, member assignment details, repair submission, and inspection metadata.
- **3 → 4:** Add separate metadata and evidence synchronization fields.

Migration tests load the exported historical schemas and validate upgrades to version 4. The database does not use destructive migration fallback.

## Firestore collections

| Path | Responsibility |
| --- | --- |
| `users/{uid}` | User-managed profile fields |
| `staffDirectory/{uid}` | Trusted staff enrollment and global role information |
| `projects/{projectId}` | Project details, dates, status, and member UID list |
| `projects/{projectId}/members/{uid}` | Active project membership and role |
| `projects/{projectId}/activity/{operationId}` | Immutable project administration activity |
| `defects/{defectId}` | Defect content, workflow state, assignment, and evidence references |
| `defects/{defectId}/history/{operationId}` | Immutable defect workflow history |
| `defects/{defectId}/evidence/{evidenceId}` | Immutable repair evidence identity and metadata |

Clients query projects by membership and defects by authorized project. Managers create projects and change project membership through validated atomic transactions. Global claims and directory enrollment remain trusted administration operations.

Workflow changes require matching history records. Project administration requires matching activity records. Repair submissions record their submitter so inspection rules can enforce an independent reviewer.

## Evidence reservations

Supabase stores upload reservations in `public.buildtrack_evidence_uploads`. Each reservation binds an object path to a project, defect, uploader, operation, evidence kind, byte size, and SHA-256 digest.

The path and identity fields are immutable. The server confirms a reservation only after checking the stored JPEG bytes, size, and hash. Direct client access to the reservation table is denied.

Evidence paths follow this structure:

```text
projects/{projectId}/defects/{defectId}/{uploaderUid}/{before|after}_{operationId}.jpg
```

Photographs are limited to 5,000,000 bytes. Access is checked through the evidence function, which reads Firestore using the caller's Firebase token.

## Synchronization sequence

1. Validate the cached project and input, then save the report, photo reference, revision, and pending action to Room.
2. Schedule account-tagged WorkManager work with a connected-network constraint and retry backoff.
3. Recheck the active session and project access.
4. Commit permitted Firestore metadata and history with the stable operation ID and deterministic evidence path.
5. Record metadata success separately from photograph delivery.
6. Prepare the evidence reservation, upload when needed, and confirm the stored bytes.
7. Acknowledge only the synchronized local revision and merge the confirmed server record.

Retries reuse the operation identity. If metadata committed before an upload failed, the report remains recoverable with a separate photo error. Local evidence is retained until delivery is confirmed.

## Conflicts and deletion

Server-controlled workflow and assignment fields remain authoritative. Conflicting local content is retained for explicit recovery through pending synchronization.

Deleting an owned Pending report creates a local tombstone and queues a permitted remote `isDeleted` update. Automatic image retention and garbage collection are not implemented.

Removing project access prevents subsequent server access and hides the project after the client refreshes membership. A device that remains offline cannot discover a new revocation until it reconnects.
