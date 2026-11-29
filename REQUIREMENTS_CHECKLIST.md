# BuildTrack requirements comparison

Implementation is distinct from execution evidence. See TESTING_REPORT.md for the final tested outcomes. This mapping uses the supplied coursework categories; their weights are not assumed to represent the entire course assessment.

| Requirement | Implemented behavior / files | Remaining verification or limitation |
|---|---|---|
| Front end and UI/UX (15%) | Material 3 themes, three-step form, dashboard/list/details, responsive scrolling and FlowRow filters; ui/BuildTrackAppUi.kt, DefectScreens.kt, ProjectScreens.kt, theme/Theme.kt | Full tablet/accessibility survey remains manual; one before/after photo rather than multi-photo gallery |
| Local database (10%) | Seven Room tables, DAO Flow, real CRUD, account isolation and v1→v2→v3 migrations; data/local/Database.kt | Cross-package FixMyTown data import is not automatic |
| Remote database/API (10%) | Auth, scoped Firestore listeners, authenticated Storage, Retrofit Open-Meteo/Moshi/Room cache; DefectRepository.kt, WeatherApi.kt | Production console/rules/membership verification required |
| Hardware (10%) | CameraX, photo picker, Fused Location, Maps Compose, ML Kit QR and ZXing generation; Hardware.kt, EvidenceFiles.kt | GPS/QR optical scanning/Maps need manual device checks unless recorded as executed |
| Completeness (5%) | Engineer, manager and supervisor workflows, offline outbox, input/error handling | Mobile Manager project/team administration is implemented; initial roles/directory enrollment remain trusted CLI; no push or backend retention job |
| Presentation/viva (10%) | Demo, presentation, database and 30+ viva answers | Rehearse with configured project accounts |

| Requested feature | Implementation |
|---|---|
| Splash, login, registration, password reset | MainActivity, splash theme, AuthScreen, AppViewModel |
| Role-specific dashboards | Claim-derived role selects SiteEngineerDashboard, HeadOfficeDashboard or SupervisorDashboard |
| Authorized project selection/list/details | ProjectsScreen, AuthorizedProjectSelector, project/member Room cache, Firestore membership query |
| Create and edit defect | Three steps; 12 categories, four priorities, required indoor location, camera/gallery evidence, GPS/manual pin |
| Search/filter/sort | MyDefectsScreen; category, priority, status, project and date sort; engineer ownership/assignment scope |
| Details | Before/after photos, zoom, status, priority, location/map, assignment/deadline, weather, history and QR |
| Assignment/review | Member dropdown, deadline picker, mandatory instructions; Firestore transaction + history |
| Supervisor verification | Before/after comparison; start repair, evidence queue, inspection notes, resolve/rework rules |
| CRUD | Room insert/query/update/tombstone; pending ownership constraints checked locally and on server |
| Offline | Room source of truth, private image storage, persisted session and cached authorized projects |
| Sync | PENDING_SYNC/SYNCING/SYNCED/SYNC_FAILED, connected constraint, exponential retry, operation UUID, revision CAS |
| Image security | Storage project membership, phase, uploader, MIME and size checks; no public download URL |
| API and JSON | Open-Meteo current weather with typed Moshi parsing, timeout, HTTP failure and cache fallback |
| Camera permissions | Runtime prompt, denial/settings recovery, lifecycle binding and capture failure messages |
| Location permissions | Precise/approximate, timeout, denied/GPS-disabled feedback, manual coordinates; no background tracking |
| Map | Authorized sites and defects, priority legend, current location, overlapping-position list, key/offline errors |
| QR | Non-sensitive UUID reference, strict validation and permitted defect lookup; repeat-scan control |
| Profile/settings/logout | Name update, reset email, role display, project list, permissions, theme, outbox recovery and logout isolation |
| Server authorization | firestore.rules/storage.rules; no role chooser, no client project-member writes |
| Meaningful tests | Existing tests retained; workflow, rules, migration, actual Room and emulator repository tests added |
| Documentation | README, completion audit, this checklist, database design, testing, Firebase setup, presentation, demo and viva |

## Submission readiness gate

- [ ] Final build/test results reviewed in TESTING_REPORT.md.
- [ ] Live Firebase Email/Password, Firestore and Storage enabled.
- [ ] BuildTrack security rules and index deployed to the intended project.
- [ ] Real engineer/manager/supervisor claims and project memberships provisioned.
- [ ] Restricted Maps key configured and tiles verified.
- [ ] Full offline/reconnect workflow demonstrated on a real device.
- [ ] Camera permission denial, GPS denial/timeout and optical QR scanning checked.
- [ ] Screen rotation, small screen, tablet and dark theme reviewed.
- [ ] Source archive excludes google-services.json, local.properties, service-account files and caches.
- [ ] No claim of production readiness or unexecuted test success is made.

## Project-management extension

| Capability | Implementation |
|---|---|
| Secure Manager project create/edit/archive | ProjectRepository; ManageProjectsScreen/ProjectFormScreen; atomic initial membership and activity |
| Registered staff lookup and project team | ProjectTeamScreen; protected bounded directory; trusted enroll-staff tool; no Android claim grants |
| Project details/counts/search/status filter | ProjectManagementScreens and real Room project/member/defect Flow |
| Repair assignment/priority/future date and time | AssignDefectDialog, DateTimeField and assignDefect transaction |
| Reassignment/deadline reason and history | assignDefect, adjustDeadline, DeadlineAdjustmentDialog and server history checks |
| My Assigned Tasks | AssignedTasksScreen with assignee/project scope, lifecycle and overdue filters |
| Start and progress notes | startRepair/updateRepairProgress with assignee authorization |
| Offline repair evidence | Persisted REPAIR outbox, private file, operation ID and note; confirmed sync only |
| Independent inspection | Workflow.canInspect, repository and rule submitter-UID checks |
| Earlier after-photos retained | Immutable evidence docs and append-only authorized paths |
| Project/task deadline distinction | ProjectInput, DateTimeField, Deadlines and periodic current-time state |
| Safe persistence | Exported v1/v2/v3 schemas; additive migrations; compiled persistence/migration tests |
| Production controls | Local rule changes only; no automatic live deployment or billing activation |

See TESTING_REPORT.md for executed checks. Android test compilation is not a claim of completed device verification.
