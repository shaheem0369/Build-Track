# Application workflow

## Prepare the project

Configure [Firebase and Maps](firebase-setup.md) and the [evidence service](evidence-setup.md). Enroll registered staff accounts through the trusted administration tools.

A Manager creates an active project and assigns enrolled Engineers and Supervisors through **Manage project team**. Use separate accounts for repair submission and independent inspection.

## Report a defect

1. Sign in as a project member and select the assigned project.
2. Open the defect reporting flow and enter a title, description, category, and priority.
3. Capture or select the before-repair photograph.
4. Record building, floor, room, and GPS or manually confirmed site coordinates.
5. Save the report. The local record and photograph persist before synchronization.
6. Check the synchronization indicators after connectivity is available.

The owner can edit or delete a Pending report. Reviewed defects follow the repair workflow.

## Assign and complete corrective work

1. A Manager opens the report and assigns an active Engineer or Supervisor.
2. Set a future repair deadline, priority, and instructions.
3. The assignee opens **Assigned tasks** and starts the repair.
4. Record progress notes as work proceeds.
5. Capture after-repair evidence, enter a repair description, and submit for inspection.
6. Wait for metadata synchronization and confirmed photo delivery.

Project dates and repair deadlines are separate. Overdue labels are calculated from the deadline without changing the stored defect status.

## Inspect the repair

An authorized Supervisor who did not submit the repair compares the before and after evidence, reviews the history, and records an inspection note.

- **Approve:** Resolve the defect.
- **Request rework:** Return the task to In Progress for another repair submission.

Earlier evidence and workflow history remain available for review. Managers can reassign work or adjust deadlines with a recorded reason.

## Work offline

Authenticate and cache the project while online. Reports and photographs can then be saved locally, including repair evidence for an authorized task. Closing and reopening the app preserves submitted local work.

When connectivity returns, WorkManager retries the pending operations. Metadata and photo delivery are displayed separately. Use **Profile → Pending synchronization** to inspect failures and recover conflicts. Retain app data until pending reports and evidence are synchronized.

Initial authentication, project administration, and inspection require an online connection. Access changes made elsewhere are discovered when the device reconnects.

## Site tools

- Open project maps to locate defects and select reports sharing site coordinates.
- Display or scan a defect QR code from an authorized session.
- Use manual location entry when GPS is unavailable.
- Refresh weather online or review the timestamp of cached weather.
- Select a light, dark, or system theme from the profile settings.

See [testing](testing.md) for acceptance checks and device-test requirements.
