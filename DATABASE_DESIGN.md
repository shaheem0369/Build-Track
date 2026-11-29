# BuildTrack database design

## Room v3

The application creates `buildtrack-<SHA-256 UID>.db` for each account in Android private storage. Passwords and service-account credentials never enter Room. Observable screen data uses `defects JOIN projects WHERE authorized=1`; the outbox retains unsynced work even if access is later revoked.

| Table | Key and important fields | Purpose |
|---|---|---|
| defects | localId PK; remoteId unique; ownerUserId, projectId indexed; title, description, category, priority, building/floor/room, GPS; before/after local and remote paths; status, assignee, deadline, managerNote; timestamps; revision, syncStatus, isDeleted, pendingAction, actionUserId, actionNote, lastMutation, operationId | Durable defect and transactional outbox |
| projects | projectId PK; name, description, address, coordinates, buildings, projectStatus, authorized, timestamps | Cached authorized projects |
| project_members | composite PK projectId/userId; fullName, role | Staff selector cache; not a source of server privilege |
| users | userId PK; fullName, email, role, cachedAt | Profile cache; UI authorization comes from ID-token claims |
| defect_photos | photoId PK; defectLocalId indexed; localPath, remoteStoragePath, photoType, createdAt | Supporting primary photo metadata; current UI uses one before and one after path on defects |
| defect_history | historyId PK; defectId indexed; previousStatus, newStatus, actor ID/name, time, comment | Append-only cloud history cached for display |
| weather | locationKey PK; temperature, humidity, precipitation, weatherCode, fetchedAt | Last successful weather sample |

Relations are logical stable IDs. No destructive cascades remove pending evidence. Account databases intentionally retain history and tombstones rather than losing data during sync. The UI is restricted by the project join; raw DAO methods are internal, not authorization APIs. Room schema exports are included in `app/schemas`.

## Migration

`BuildTrackDatabase.MIGRATION_1_2` uses ALTER TABLE and CREATE TABLE to add authorization/outbox fields and the member table. It converts old PENDING/FAILED sync strings to PENDING_SYNC/SYNC_FAILED. Existing defects/photos/timestamps are retained. Old sample project rows remain but `authorized=0`, so they cannot be mistaken for server-granted access. There is no `fallbackToDestructiveMigration`.

A previous FixMyTown installation has a different package and sandbox. Android does not let BuildTrack directly read its private database. No automatic cross-package data migration is claimed; preserve that installation or implement an explicit user-controlled export/import before retiring it.

## Firestore

- `users/{uid}`: uid, fullName, email, basic profile role SITE_ENGINEER. Users can only write their own allowed fields. Profile role is not an authorization source.
- `projects/{id}`: projectName, projectDescription, siteAddress, latitude, longitude, buildings, status, memberUids. Trusted Admin SDK writes only. Clients query `memberUids array-contains uid`.
- `projects/{id}/members/{uid}`: fullName, role, active. Trusted Admin SDK writes only. Active members populate assignment dropdowns.
- `defects/{id}`: immutable owner/project IDs and creation timestamp, editable content/location/priority, imagePath/repairImagePath, server-controlled workflow/assignment/deadline/notes, isDeleted, updatedAt, lastMutation.
- `defects/{id}/history/{operationId}`: previousStatus, newStatus, updatedBy, updatedByName, updatedAt, comment. A workflow transaction must include a matching immutable history entry.

Defects are queried separately per authorized project with `projectId == ... AND isDeleted == false`. An unrestricted cross-project list is rejected. The provided composite index supports the scoped query. Deleted tombstones are readable only by their authorized owner for retry reconciliation; other project members cannot open them.

## Synchronization algorithm

1. Validate a cached authorized active project, input, and an account-private image. Save the entity and revision in a Room transaction. No remote call is needed to save.
2. Generate a stable UUID defect ID and a new UUID operation ID for each local change. Retries reuse that operation ID. Separate remoteId remains null until acknowledged.
3. WorkManager runs unique account-tagged work with a connected-network constraint and exponential backoff starting at 30 seconds. It checks the active Firebase UID before work.
4. The worker reads pending actions for the current account, including repair evidence created by an assignee who is not the defect owner. It marks that exact revision Syncing.
5. Upload the appropriate image to a deterministic operation path. Owner edits always upload their current image, so retakes cannot retain a stale remote photo.
6. Firestore transaction rechecks server ownership/status/membership rules. Owner updates touch content only; repair actions change repair path/status and add history atomically. Management actions use direct confirmed transactions, not optimistic local status changes.
7. If the server already records this operation ID, skip the duplicate write. This handles process death after a cloud commit but before Room acknowledgement.
8. Mark only the uploaded local revision Synced using a SQL compare-and-set. A newer edit remains pending. Refresh the confirmed server status. On failure keep local data and mark Sync Failed.

The worker has its own mutex, separate from local-save locking, so a network upload does not hold the local-save lock. Firestore transactions resolve races with manager actions; they cannot resurrect deleted records or overwrite protected state.

## Conflicts and deletion

Server status/assignment wins; unacknowledged local content remains for recovery. Profile shows every outbox operation, including hidden deletions. The user can retry or confirm replacement by the server version. Replacement checks the local revision before discarding to avoid losing an edit made while fetching.

Deletion is a tombstone, not immediate hard removal. It hides the defect locally and queues a remote isDeleted update, allowed only while Pending. Images are inaccessible to other users after the tombstone. Old image versions and tombstones are retained; automatic storage garbage collection is not implemented. A trusted retention job should remove only unreferenced objects after an agreed audit period.

## Access and security

Role comes from a trusted custom claim. Privileged transitions require both the matching claim and an active matching member record. Ordinary project members can read shared defects, but only owners edit Pending content. Only the assigned Engineer or Supervisor starts and submits repairs. Only an authorized Supervisor different from the recorded repair submitter can resolve or request rework. A manager assigns/rejects but cannot silently close work.

Storage paths include project, defect and uploader. Reads require membership and an exact current image reference. Writes require the authorized uploader and the correct workflow phase, JPEG MIME type, and size ≤15 MB. Storage does not perform malware or visual-content inspection; a production service should add upload inspection and retention policies as appropriate.

Client cache isolation does not revoke already cached information on a device that remains offline. Reconnection refreshes membership and hides revoked projects. Server reads/writes remain protected at all times.

## Version 3 project and repair extension

Migration 2→3 adds assignedAt, repairDescription, repairSubmittedAt, repairSubmittedBy, verifiedBy, verifiedAt and lastInspectionNote to defects. Projects gain startDate, expectedCompletionDate and createdBy. Cached project members gain assignedAt and active. All added columns have SQL defaults. Historical versions 1 and 2 remain exported and no destructive fallback is used.

Project dates and repair task deadlines are separate epoch-millisecond values. Assignment/submission/verification times come from server timestamps; legacy numeric zero is decoded safely. Date/time pickers convert local calendar values using the device timezone. Overdue is calculated for open tasks without changing stored lifecycle status.

Additional Firestore structures:

- staffDirectory/{uid}: protected real UID, fullName, email/emailKey, role and active. Admin SDK enrollment only; Manager queries are limited to ten results.
- projects/{id}/activity/{operation}: type, actorUid, subjectUid, required note and server timestamp. Project/member changes require matching atomic activity.
- projects/{id}/members/{uid}: role/name consistent with directory, active, assignedAt and updatedAt. Member-array and member-record updates must agree. Mobile clients cannot grant global roles or promote/add Managers.
- defects/{id}/evidence/{after_operation.jpg}: immutable uploaderUid, imagePath, description, createdAt and operationId, committed with the repair transition.
- defects.repairEvidencePaths: append-only confirmed repair paths. Storage authorizes earlier repair photos using the project and defect documents, staying within its two-Firestore-document access limit. Rework/reassignment never removes earlier evidence.

Initial project creation requires a trusted Manager claim, validated project, creator-only initial member list, active Manager member document and matching activity. Later administration requires existing project Manager membership. Team changes use trusted directory roles. Only assigned staff can repair; independent Supervisor identity is checked against repairSubmittedBy on the server. Progress, reassignment, deadline changes and inspections create immutable history. Local pending repair notes/photos remain durable until cloud confirmation.
