# BuildTrack presentation plan

Use approximately 12–15 minutes plus the live demonstration.

1. **Introduction:** BuildTrack, NIBM HND Software Engineering Mobile Application Development, Batch 26.1FT. State that it is an educational construction quality tool.
2. **Problem:** Defect photographs, repair responsibilities, deadlines and inspection decisions can become scattered across messages and paper.
3. **Solution:** A shared, authorized project record with durable field evidence and independent verification.
4. **Roles:** Manager provisions projects and tasks, Engineer reports/repairs, Supervisor independently inspects. Global role provisioning remains trusted administration.
5. **Architecture:** Compose → ViewModel → repositories → Room/Firebase. WorkManager synchronizes Room outbox entries. Explain each layer in one sentence.
6. **Technology:** Kotlin, Material 3, Navigation Compose, Room, Firebase Auth/Firestore/Storage, CameraX, Fused Location, Maps Compose, ML Kit/ZXing, Retrofit/OkHttp/Moshi and Coroutines/Flow.
7. **UI design:** Teal/orange construction branding, three-step report form, state/priority badges, offline banner, dark theme and date/time pickers.
8. **Project management:** Manager creates project atomically with initial manager membership and audit; staff lookup uses a protected directory of existing accounts.
9. **Room and migrations:** Show entities/DAOs and schema versions 1, 2 and 3. Explain why destructive migration would lose unsynced photographs and is not used.
10. **CRUD:** Create/read/edit/delete a separate Pending report. Show the database through Android Studio App Inspection if available.
11. **Hardware:** Real CameraX capture, GPS/manual location, QR. GPS cannot identify a specific floor; indoor fields are required.
12. **Assignment/deadlines:** Real project staff, future device-zone date/time, priority/instructions, immutable assignment/deadline history. Overdue is a calculated indicator, not automatic rejection.
13. **Repair/inspection:** Assignee starts work, submits after-photo and description; a different Supervisor resolves or requests rework. Earlier photographs remain traceable.
14. **Offline/synchronization:** Room commits first. Network-constrained WorkManager retries stable operation IDs. Only confirmed cloud commits become Synced/Ready for Inspection.
15. **API/JSON:** Show Retrofit endpoint and typed Moshi fields. Room caches weather with a timestamp; report entry continues on weather failure.
16. **Security:** Claims plus membership; immutable protected fields; Storage phase and membership checks; atomic history; no in-app role promotion. No production rules were deployed automatically.
17. **Testing:** Present the actual JVM/security/build/lint results from TESTING_REPORT.md. Separate compiled Android tests from executed device tests.
18. **Limitations and conclusion:** Explain required live setup, pending device checks, coursework-scale lists and backend retention limits. Do not promise a particular mark or claim production readiness.

Keep code examples short: show the Room DAO, local save transaction, synchronization acknowledgement, one workflow policy function and one Firestore authorization rule. Use DEMO_GUIDE.md for the click-by-click sequence.
