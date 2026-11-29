# BuildTrack — demonstration guide

## Before the lecturer demonstration

Open the existing D:\FixMyTown project in Android Studio. Build with the wrapper. Configure your own Firebase development project, deploy reviewed rules/indexes only with your explicit approval, enable Auth/Firestore/Storage, and configure a restricted Maps key. See FIREBASE_SETUP.md. Keep production configuration and Admin SDK credentials out of the submission archive.

Prepare four registered accounts: one Head Office Manager, one Site Engineer, and two Site Supervisors. Use the trusted `enroll-staff.mjs` tool to set initial roles and create staff-directory entries. Two supervisors are useful when a supervisor performs a repair: the other must inspect it. Sign out/in after claim changes.

## Complete workflow

1. **Manager creates the project.** Sign in as Manager → Manage projects → Add project. Enter a real project name, description, address, blocks, start/completion dates, coordinates and Active status. Save online. Open the newly confirmed project.
2. **Manager assigns project staff.** Manage project team → enter the registered Engineer's email → Find registered engineer or supervisor. Enter an assignment reason and add them. Repeat for both supervisors. Confirm names/roles/assigned dates and Active status. No UID is invented and no Android screen grants global roles.
3. **Engineer reports a defect.** Sign in as the enrolled Engineer. Choose the new project. Report a defect through Details → Photos → Location. Enter building/floor/room, capture a real photograph, obtain GPS or enter confirmed coordinates, and save. Show the locally saved Pending defect. When connected, wait for Synced.
4. **Demonstrate Room CRUD separately.** Create a second Pending defect, open it, edit its description, reopen to show the change, then delete with confirmation. Explain the local tombstone and queued remote deletion. Do this before any manager reviews that second report.
5. **Manager assigns corrective work.** Open the first Pending defect. Assign Corrective Work → select the active Engineer or Supervisor → choose a future date AND time → set priority and repair instructions → Assign task. Wait for cloud success. Show Assigned status and the audit timeline.
6. **Assignee starts work.** Sign in as the assigned person → Assigned tasks → open task. Show assignment date, repair deadline, remaining time and manager instructions. Press Start repair; show In Progress.
7. **Record progress.** Enter a progress note and Record repair progress online. Show the timeline entry; the defect remains In Progress.
8. **Submit completed work.** Submit Completed Work → capture/preview a real after-repair photograph → enter a repair description → Submit for inspection. Local evidence is saved first. Ready for Inspection appears only after Storage and Firestore synchronization completes.
9. **Supervisor inspects.** Sign in as a DIFFERENT authorized Supervisor. Open the inspection queue. Compare before/after photos, repair description, submission actor/time and deadline. Enter an inspection note. Approve to resolve, or request rework to return to In Progress.
10. **Rework evidence history.** For a rework example, resubmit a fresh photograph as the assignee. Show the earlier repair image and history still available, then obtain independent approval.
11. **Manager monitors performance.** Show project/defect counts, pending assignment queue, overdue repairs, completed work awaiting inspection and resolved count. Filter by authorized project.
12. **Management changes.** Reassign another open task with a reason, or adjust its deadline using the date/time picker. Show immutable history. Edit the project, remove a member's project access, and archive a demonstration project with a reason. Archive preserves records and blocks new reports.

## Offline demonstration

Authenticate and cache the assigned project/task while online. Disable Wi-Fi and mobile data. Create a new defect with a photo: it must save to Room and display Pending Sync. Close and reopen the app; show the saved report. For an already In Progress assigned task, capture after-repair evidence and submit offline. The photograph, note and outbox operation remain locally stored; the server status is not falsely shown as Ready for Inspection.

Restore connectivity. WorkManager applies network constraints/backoff, uploads the file to its deterministic operation path and commits the permitted Firestore transaction. Wait for Synced/Ready for Inspection. A retry reuses the operation ID rather than creating duplicate defects/history. Use Profile → Pending synchronization for failed updates/deletions and conflict recovery. Never clear app storage during this demonstration.

## Hardware, QR and weather

- Camera: capture and retake a real photo. Separately deny permission and show the settings recovery action.
- GPS: request location on demand. Show approximate permission support, coordinates and manual fallback. GPS identifies the general construction site; building/floor/room identify the indoor defect.
- Maps: open authorized project/defect markers and the list for overlapping site coordinates. Missing keys should show a setup message, not block project or defect creation.
- QR: display the defect's QR and scan from another authorized session/device. Invalid codes and unauthorized/missing defects must show errors. A never-synced defect cannot be opened on another device.
- REST/JSON: refresh the Open-Meteo card online; show live values and timestamp. Disconnect and show cached weather. Weather failure must not block defect entry; weather is not a site safety approval.

## Negative checks worth showing

Engineer cannot create projects or assign staff. Unrelated managers cannot edit another project. A manager cannot grant global roles. A past task deadline is rejected. A supervisor cannot start another person's task or approve their own submitted repair. An engineer cannot change status to Resolved. A reviewed defect cannot be overwritten by an old pending owner edit.

Do not claim these manual checks passed until performed. Automated security results and device limitations are recorded in TESTING_REPORT.md.
