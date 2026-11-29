# Firestore expression-limit fix

The defect update rule previously evaluated a long OR chain with repeated `request.resource.data`, `resource.data`, `diff().affectedKeys()` and role checks. Denied requests could traverse many branches. History validation repeatedly evaluated the same `get()`/`getAfter()` paths, statuses and authorization helpers. Although all 47 tests returned the expected permission decisions, some denials exhausted the 1,000-expression budget, so the wrapper correctly failed.

## Rules changed

- `historyWritten`: removed the redundant `existsAfter()` before `getAfter()` of the same history document. Missing history still fails closed; the matching actor/status/server-time checks remain.
- `/defects/{id}` creation: moved project membership ahead of full schema, image-path and atomic history validation. All creation restrictions remain, including PENDING status, creator binding, empty assignment/repair fields, project ACTIVE status and immutable atomic history.
- `/defects/{id}` update: introduced `defectUpdate(d, old)`, which binds the changed-key set once. Identity, server update time and fresh mutation checks run before workflow/document lookups. Owner PENDING edits have a separate dispatch path.
- `workflowUpdate`: selects assignment, same-status progress/deadline adjustment, rejection, inspection, submission or repair-start validation using conditional dispatch. It no longer walks every unrelated workflow branch on denial.
- `ownerEdit`, `assignment`, `inspection`, `submission`, `sameStatus`: retain branch-specific field allowlists, trusted role plus project-role authorization, future deadline/reason checks, assigned repairer restrictions, append-only repair paths, trusted submission times and independent inspection. Cheap claim/actor/field checks precede role/assignee document reads.
- `/defects/{id}/history/{event}` creation: `linkedHistory` binds the post-write defect once; `existingHistory` receives the old defect once. Event binding, old/new status, actor, server time, project membership and permitted same-status history restrictions remain. The prior separate `existsAfter()` read was removed; missing parents fail closed. History remains immutable.

Project creation, project/member/team rules, staff-directory trust, user-profile role restrictions and repair evidence rules were not changed. Storage rules and Android code were not changed. Ordinary users still cannot self-assign administrator privileges.

## Regression tests and verification

All 47 previous tests remain. Five new tests exercise:

1. Immutable defect identity and forbidden fields with otherwise valid atomic mutation metadata.
2. Valid-shaped outsider creation and assignment by an inactive manager.
3. Forged repair submitter/time and replacement of retained evidence paths.
4. Deadline-only changes while ASSIGNED and READY_FOR_INSPECTION, with manager success and engineer denial.
5. Forged history actor, previous/new status and standalone history.

The original `run-security-tests.ps1` is unchanged. Its full output and expression-limit check remain enabled. The first refactored run passed 47/47 and the gate. The expanded suite initially exposed a new test-helper fixture issue (undefined image passed to arrayUnion during a deadline-only test); that fixture was corrected to write actual deadline-only fields. Final runs 3 and 4 both passed **52/52**, with zero failures, zero skipped tests and a successful expression-limit gate. A separate scan found zero expression-limit matches in both final run logs, the captured security verification log and the Firestore emulator debug log.

Commands used (isolated demo Firebase project only):

```powershell
Set-Location D:\FixMyTown
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
$env:PATH="$env:JAVA_HOME\bin;$env:PATH"
$env:FIREBASE_EMULATORS_PATH='D:\FixMyTown\build\firebase-emulators'
pwsh -NoProfile -ExecutionPolicy Bypass -File .\run-security-tests.ps1
```

The process-scoped execution-policy flag allows the existing unsigned local script to run; it does not alter its tests, output, expression-limit gate or persistent Windows policy.

Evidence: `expression-fix-run-1.log` through `expression-fix-run-4.log`, `security-tests/security-verification.log`, and `security-tests/firestore-debug.log`. The runner captures all native diagnostic output through its existing Tee-Object pipeline. No Firebase logging was suppressed.

## Remaining diagnostics and deployment assessment

Expected adversarial requests still produce PERMISSION_DENIED and, for missing/invalid related documents or fields, evaluation-error diagnostics. These no longer report expression exhaustion. The Storage rules runtime under the installed JDK emits a `sun.misc.Unsafe::arrayBaseOffset` deprecation warning from its bundled protobuf library. The Firestore emulator's SIGINT shutdown notice is normal cleanup.

The rules are ready for deployment review based on the emulator results. These tests are not a production/device acceptance run or a complete formal security proof. No Android rebuild, schema migration, live rule deployment or live Firebase mutation was performed for this fix. Obtain the user's approval and verify the target project before deploying; the existing instructions in CREATE_PROJECT_PERMISSION_FIX.md still apply.
