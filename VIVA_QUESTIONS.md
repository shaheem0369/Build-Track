# BuildTrack viva questions and simple answers

1. **What problem does BuildTrack solve?** It keeps construction defects, photographs, repair assignments, deadlines and inspection decisions in an authorized project record.
2. **Why Kotlin?** It supports concise typed Android code, null safety and Coroutines.
3. **What is Jetpack Compose?** Android's declarative UI toolkit: Composables describe the screen for the current state.
4. **What is recomposition?** Compose updates affected UI when observed state changes.
5. **Why Material 3?** It provides consistent accessible controls, colors, typography and themes.
6. **What is MVVM?** Views render state, ViewModels coordinate screen behavior, and repositories manage data.
7. **Why use a repository?** It keeps persistence, networking and business rules out of screen layout code.
8. **What is Room?** A typed persistence layer over SQLite with checked SQL queries.
9. **What is an Entity?** A Kotlin model that describes a Room table.
10. **What is a DAO?** An interface containing database queries and writes.
11. **What is CRUD?** Create, Read, Update and Delete. BuildTrack performs real Room operations.
12. **Why use Flow?** It emits new database results when saved data changes, allowing the screen to update.
13. **What is a Coroutine?** A way to write asynchronous operations without blocking the UI thread.
14. **What is a suspend function?** A function that can suspend while waiting for work such as network or database IO.
15. **What is Dispatchers.IO?** A coroutine dispatcher intended for blocking IO such as reading or writing image files.
16. **Why not store passwords in Room?** Firebase Authentication handles credentials; local copies of plaintext passwords create unnecessary risk.
17. **What does Firebase Authentication do?** It authenticates the account and issues signed identity tokens.
18. **What are custom claims?** Trusted server-set token attributes, used here for the global role.
19. **Can the Android app list all Firebase Auth users?** No. BuildTrack uses a protected staff directory populated by a trusted Admin SDK tool.
20. **Can a manager grant a global Supervisor role in the app?** No. A manager can add already enrolled staff to a managed project; trusted administration sets global roles.
21. **How is a project created securely?** One authorized transaction creates the project, its initial manager membership and an audit entry, all checked by Firestore rules.
22. **Why are UI role checks insufficient?** A modified client could bypass them. Firestore and Storage rules must independently authorize writes and reads.
23. **What is a Firestore transaction?** A group of reads/writes that retries on conflicts and commits atomically.
24. **Why store status history in the same transaction?** A state change cannot succeed while its audit entry fails.
25. **How are staff selected?** A manager looks up a registered email in the trusted directory, then assigns an active eligible project member.
26. **What is the defect lifecycle?** Pending → Assigned → In Progress → Ready for Inspection → Resolved, with rejection and rework where permitted.
27. **Why can't repairers approve their own work?** Independent verification is required; rules compare the Supervisor UID with the recorded repair submitter UID.
28. **How is a deadline stored?** As an epoch-millisecond instant. The UI displays it in the device timezone.
29. **How is overdue calculated?** An open assigned task is overdue when the current time passes its stored deadline. It is not automatically rejected.
30. **Why separate project dates and task deadlines?** The overall project completion date and an individual corrective-work deadline describe different responsibilities.
31. **What does offline-first mean?** A submitted defect is saved to Room before the app attempts cloud upload.
32. **What can work offline?** Previously authenticated accounts can read cached authorized projects/tasks, report defects and queue repair photographs.
33. **What requires internet?** First authentication, project/team administration, assignment, supervisor approval and fresh cloud/map/weather data.
34. **Why WorkManager?** It persists scheduled background work, supports network constraints and retries after interruptions.
35. **Why exponential backoff?** Repeated failures wait progressively longer instead of continuously retrying a failing service.
36. **How are duplicates prevented?** A stable defect ID identifies the record; a stable operation ID identifies each queued change and its image/history writes.
37. **What is revision compare-and-set?** An upload acknowledges only the revision it uploaded, so a newer local edit is not accidentally marked Synced.
38. **What happens after a process dies following a cloud commit?** A retry detects the recorded operation ID and reconciles the local acknowledgement without repeating the transition.
39. **Why tombstone deletion?** A durable deletion flag can be synchronized later and prevents accidental resurrection; unreferenced images need a separate reviewed retention process.
40. **What is a Room migration?** SQL that changes the schema while preserving existing user records. BuildTrack keeps explicit 1→2 and 2→3 migrations.
41. **How is user data isolated?** Each Firebase UID maps to a separate private Room database and account-specific private image paths.
42. **How does CameraX fit the lifecycle?** Its use cases bind to the screen lifecycle and unbind when that camera screen is disposed.
43. **Why runtime permissions?** Android requires explicit user consent for camera and location access at the point of use.
44. **What happens if GPS fails?** The app shows a useful error and allows manual coordinates and location confirmation.
45. **Can GPS prove a defect's floor?** No. GPS is general site evidence; building, floor and room fields describe the indoor location.
46. **What does a QR contain?** Only a validated non-sensitive defect reference. The account still needs project access.
47. **What is a REST API?** An HTTP interface to a remote service. BuildTrack retrieves Open-Meteo weather through Retrofit.
48. **What is JSON?** A structured text data format; Moshi maps the weather JSON into typed Kotlin classes.
49. **Why cache weather?** The most recent successful sample can still be shown offline with its timestamp.
50. **What if weather fails?** Reporting continues. Weather is contextual information, not permission to work or a safety assessment.
51. **Where are photos stored?** Privately on the device first, then in project-scoped Firebase Storage paths after authorization.
52. **How are earlier repair photos preserved?** Each submission has its own operation path and immutable evidence/history record; later rework does not overwrite earlier submissions.
53. **What kinds of tests exist?** JVM validation/policy/API tests, Firebase Emulator authorization tests, and compiled Android Room/migration/UI/camera/emulator-workflow tests.
54. **Does compiling a device test mean it passed?** No. TESTING_REPORT.md distinguishes compilation from execution and records pending device checks.
55. **What remains before a live demonstration?** Configure the intended Firebase development project and Maps key, review/deploy rules with approval, enroll real staff, and execute the manual device checklist.
