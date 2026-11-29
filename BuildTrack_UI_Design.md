# BuildTrack — UI/UX Design Specification

**Project:** BuildTrack – Construction Site Defect Reporting and Management System  
**Platform:** Android (Kotlin, Jetpack Compose, Material Design 3)  
**Audience:** Site Engineers, Head Office Managers, Site Supervisors  
**Tagline:** *Building Better Through Quality*  
**Reference:** The 13-screen BuildTrack UI mockup created in this conversation. This document describes its intended screens and extends it with the supervisor and workflow screens required for a working application.

---

## 1. Design Direction

Create a modern, simple, professional construction-quality app. Use clean white surfaces, teal primary controls, orange construction-themed branding, subtle shadows, rounded cards, readable labels, and meaningful status colors. Prioritize clarity and fast defect reporting on construction sites, including under bright outdoor lighting and when offline.

### Color palette

| Token | Hex | Intended use |
|---|---|---|
| Primary Teal | `#087F8C` | Main buttons, active navigation, primary actions |
| Dark Teal | `#075E68` | Darker brand emphasis |
| Construction Orange | `#F97316` | Logo accent, construction highlights |
| Secondary Green | `#2EAD85` | Success, verified/resolved |
| Warning Amber | `#FFB547` | Pending, medium priority |
| Danger Red | `#E5484D` | Critical severity, destructive actions |
| Background | `#F5F7FA` | App background |
| Surface | `#FFFFFF` | Cards and form surfaces |
| Dark Navy | `#172B4D` | Main text |
| Muted Text | `#667085` | Secondary captions |
| Border | `#E4E7EC` | Card/form dividers |

Use accessible contrast and avoid conveying state using color alone. Include dark-mode equivalents through Material 3 `colorScheme`; do not hardcode light colors inside every composable.

### Typography and components

- Font: system/Roboto or compatible Material 3 typography; large, bold page titles and readable body text.
- Cards: 12–16 dp corner radius, light elevation, 12–16 dp inner padding.
- Buttons: teal filled primary button, 48–52 dp minimum height; outlined secondary buttons.
- Inputs: outlined text fields with visible labels, helper and error messages.
- Layout: approximately 16 dp horizontal margins, 8/12/16/24 dp spacing scale.
- Touch targets: at least 48 × 48 dp where practical.
- Image previews: crop thoughtfully, preserve access to full evidence image.
- Status chips: label + icon + status color; never rely on color alone.
- Loading: progress indicators, disabled submit button while submitting.
- Error/empty/offline: distinct explanatory states and a meaningful retry action where applicable.
- Navigation: edge-to-edge safe areas, keyboard awareness, scrollable content, and adaptive layouts for small phones and tablets.

---

## 2. Navigation and Roles

**Site Engineer bottom bar:** Home · My Reports · **+ Report** · Site Map · Profile  
**Head Office bottom bar:** Dashboard · Reports · Projects · Map · Profile  
**Supervisor bottom bar:** Dashboard · Assigned · **+ Evidence** (only where permitted) · Map · Profile

Do not use bottom navigation on authentication, photo capture, QR scanner, and multi-step report-entry screens where a dedicated top app bar is clearer. Preserve state on tab changes and rotation.

### Role access

| Function | Site Engineer | Head Office Manager | Site Supervisor |
|---|---|---|---|
| Create new defect | Yes, in assigned projects | As authorized | As authorized |
| View reports | Own/authorized projects | Managed projects | Assigned sites |
| Set priority at creation | Yes | Yes | As authorized |
| Assign responsibility/deadline | No | Yes | No unless authorized |
| Upload repair evidence | When assigned/authorized | As authorized | Yes, for assigned site |
| Verify and close | No | As authorized | Yes, for assigned sites |
| Change privileged statuses | No | Authorized transitions only | Authorized transitions only |

**Security note:** Hiding controls is only a usability layer. Authorization must also be enforced by Firebase security rules and trusted role/project membership claims.

---

## 3. Screen-by-Screen UI

### Screen 01 — Splash

**Visual:** Full-screen pale construction-crane background, centered building-shaped orange/teal BuildTrack logo, app name, subtitle **Construction Defect Reporting System**, tagline **Building Better Through Quality**, subtle progress indicator toward bottom.

**Behavior:** Check existing authentication and direct the user to the appropriate dashboard or Login; no forced long splash delay.

### Screen 02 — Login

**Visual:** Construction-site photograph or graphic in upper section, logo centered, elevated white login panel.

**Elements:** Welcome Back heading, email field, password field with visibility icon, Forgot Password link, Login button, Register link. Optional Google sign-in only if actually configured.

**Behavior:** Validate, show loading/errors, authenticate with Firebase, navigate by verified role.

### Screen 03 — Create Account

**Visual:** White background, compact BuildTrack logo, clear Create Account heading.

**Fields:** Full Name, Email, Password, Confirm Password. Show Site Engineer as **default assigned role**, not a privileged role selector. Register button and Login link.

**Behavior:** Create Firebase account and user profile; block duplicate taps; show validation. Managers and supervisors are assigned through secure administration, never public self-registration.

### Screen 04 — Site Engineer Dashboard

**Top:** Avatar, **Hello, [Name]**, Site Engineer subtitle, notification indicator if implemented.  
**Project selector:** `Current Project: [Project Name]` dropdown restricted to authorized projects.  
**Metrics:** 2 × 2 rounded colored cards: Total Defects, Pending, In Progress, Resolved.  
**Recent Defects:** Image thumbnail, issue title, building/floor, timestamp, status chip, See All.  
**CTA:** Teal floating or prominently placed `+` Report Defect action.  
**Bottom bar:** Home, My Reports, +, Map, Profile.

**Behavior:** All counts and reports come from repository data. Show last sync state and offline badge when necessary.

### Screen 05 — Create Defect, Step 1: Details

**Top:** Back arrow, **Create Defect**, 3-step progress indicator (`1 Details → 2 Photos → 3 Location`).

**Fields:** Project selector, Defect Title, Description, Category dropdown, Priority segmented chips (Low, Medium, High, Critical). Optional responsible trade and observed date as appropriate.

**Actions:** Next; disabled with clear validation until required fields are valid. Keep entered values when navigating between steps.

**Categories:** Structural, Concrete Crack, Plumbing, Electrical, Painting, Plastering, Waterproofing, Flooring/Tiling, Doors/Windows, Safety Hazard, Incomplete Work, Other.

### Screen 06 — Create Defect, Step 2: Photos

**Top:** Step 2 selected in progress indicator.  
**Body:** Large first-image preview; Camera/Retake and Choose from Gallery buttons; small thumbnails with Add More and Remove options; descriptive label **Before Repair**.  
**Footer:** Back and Next controls.

**Behavior:** Real CameraX capture, gallery image selection, persist local URI/file safely, handle permission denial, cap uploads reasonably, prevent losing selected photos on rotation/restart. At least one evidence image required for initial report where mandated.

### Screen 07 — Create Defect, Step 3: Location

**Top:** Step 3 selected.  
**Fields:** Project, Building/Block, Floor, Room/Zone.  
**Map card:** Google Map with site pin and location selection; GPS button.  
**Coordinates:** Latitude and Longitude beneath the map.  
**Weather card:** Current temperature, humidity and weather condition using cached/live API data.  
**Footer:** `Submit Defect` full-width teal button.

**Behavior:** Building/floor/room are mandatory if applicable; GPS is site-level evidence and does **not** prove which floor/room has the defect. Save locally to Room first. Display `Saved locally · Waiting to sync` or `Synced` truthfully.

### Screen 08 — My Reports

**Top:** Title **My Reports**, search box, filter icon.  
**Filters:** All · Pending · Assigned · In Progress · Ready for Inspection · Resolved · Rejected; filter by project, category, priority and date.  
**List cards:** Photo thumbnail, title, building/floor, relative/absolute date, status chip, priority indicator, sync state.  
**Bottom bar:** Engineer tabs.

**Behavior:** Open details on tap; edit/delete only for eligible reports; show confirmations for deletion, pull-to-refresh and empty states.

### Screen 09 — Defect Details

**Top:** Back arrow, menu for permitted actions.  
**Hero:** Full-size evidence image/gallery.  
**Header:** Defect title, status chip, priority chip.  
**Information rows:** Defect ID, category, project, building/floor/zone, GPS, reporter, created date/time, assigned person, deadline, sync status.  
**Sections:** Description, Before Photos, After Photos, Status Timeline, Manager Notes, QR Code.  
**Actions:** Edit/Delete for authorized owner; Upload Repair Evidence or Request Inspection if role and state permit; Verify/Request Rework for supervisor; Assign/Manage for manager.

**Behavior:** Enforce state-based actions, permissions, confirmation dialogs, accessibility and full photo zoom.

### Screen 10 — Site Map

**Top:** **Site Map**, project dropdown, filter icon.  
**Map:** Site markers, meaningful defect coordinates, GPS center-location control, legend by status/priority.  
**Selection panel:** Photo, defect title, building/floor, date, Open Details action.  
**Bottom bar:** Role-specific tabs.

**Behavior:** Show authorization-scoped markers. When two issues share site coordinates, cluster or use a site list; do not invent unique exact indoor positions. Handle API-key/network/permission errors.

### Screen 11 — QR Code Scanner

**Visual:** Dark full-screen camera preview, white scan frame, title **Scan QR Code**, short helper **Scan a defect QR code to view details**, optional torch button, back arrow.

**Behavior:** Scan using ML Kit; validate the report identifier/link; check access; navigate to report details. Handle camera denial, invalid codes, deleted defects and duplicate repeated scan events.

### Screen 12 — Head Office Dashboard

**Top:** Admin avatar, **Head Office Dashboard**, project selector (`All Authorized Projects`).  
**Stats:** Total Defects, Pending, In Progress, Resolved; secondary Critical and Overdue indicators.  
**Sections:** Recent Defects with photo/title/site/priority, Assignment Queue, Approaching Deadlines, View All.  
**Bottom bar:** Dashboard, Reports, Projects, Map, Profile.

**Behavior:** Managers can filter, open defects, assign owners, set due dates and update only permitted statuses. Metrics are real Firestore/repository values, not placeholder counts.

### Screen 13 — Profile & Settings

**Top:** Profile avatar/card with name, email, role.  
**Rows:** Edit Profile, Change Password, App Theme (Light/Dark/System), Permissions, Help & Support, About BuildTrack. Show Assigned Projects and report summary when available.  
**Footer:** Red outlined Logout.

**Behavior:** Profile edits save to permitted backend fields; logout isolates cached user data and returns to Login.

---

## 4. Additional Screens Required for Real Construction Workflow

### Screen 14 — Project List / Project Details

Cards with project name, location, manager, overall defect counts and completion progress. Selecting a project opens summary, authorized members, site map and defects. Only managers can manage project details and membership through securely authorized backend actions.

### Screen 15 — Assign Defect (Manager)

Defect summary at top, `Assign To` dropdown of eligible project personnel, deadline picker, manager note, primary `Assign Defect` button. Show success only after confirmed backend update. Include reassignment history.

### Screen 16 — Supervisor Dashboard

Current site selector, Assigned / Ready for Inspection / Overdue counters, queue of actionable defects with images, priorities and deadlines. Distinguish repair completion from final verification.

### Screen 17 — Repair Evidence / Inspection Review

Before/After photo comparison, comments, repair completion notes, submission date and responsible person. Authorized supervisor actions: `Verify & Resolve` or `Request Rework` with required explanation. Record every transition in history.

### Screen 18 — Notifications / Activity (if implemented)

Time-ordered actionable updates: assignment, state change, deadline warning, verification/rework. Each row opens authorized defect details. If push notifications are not configured, provide only a clearly labeled in-app activity feed, not fake push alerts.

---

## 5. Consistent Status & Priority System

| Defect status | Chip style | Meaning |
|---|---|---|
| Pending | Amber | Submitted, awaiting review |
| Assigned | Teal | Responsibility assigned |
| In Progress | Blue | Repair underway |
| Ready for Inspection | Purple | Repair submitted for verification |
| Resolved | Green | Work verified/closed |
| Rejected | Red/Gray | Report rejected with reason |

| Priority | Display |
|---|---|
| Low | Green dot + Low |
| Medium | Amber dot + Medium |
| High | Orange/red dot + High |
| Critical | Red warning icon + Critical |

These are app-level presentation mappings; keep stored enums/constants consistent across Room, Firestore, filters and UI.

---

## 6. Shared Compose Components

Recommended reusable composables:

- `BuildTrackTopAppBar`
- `BuildTrackBottomNavigation`
- `ProjectSelector`
- `DashboardMetricCard`
- `DefectListCard`
- `DefectStatusChip`
- `PriorityChip`
- `DefectPhotoPicker`
- `DefectLocationPicker`
- `OfflineSyncIndicator`
- `WeatherInfoCard`
- `StepProgressIndicator`
- `LoadingContent`
- `EmptyState`
- `ErrorStateWithRetry`
- `ConfirmActionDialog`
- `DefectTimeline`
- `BeforeAfterPhotoGallery`

Use Compose navigation with typed/stable route arguments, ViewModels with StateFlow, lifecycle-aware state collection, saved state for forms, and Material 3 theming.

---

## 7. Responsive, Accessibility & Error Behavior

- Small phones: one-column, vertically scrollable screens; avoid cutting off buttons behind keyboard/bottom bar.
- Larger phones/tablets: wider metric grids, list/details two-pane layout where practical.
- Device rotation: retain draft form contents, captured photo references and chosen project.
- Low connectivity: persist draft and photo evidence, clearly show pending sync.
- Maps offline: show available textual site details and cached coordinates even when map tiles fail.
- Screen reader: content descriptions for icon buttons, status names read aloud, focus order appropriate.
- Forms: input labels, inline field errors, correct keyboard types and clear required-field indicators.
- Submit/delete: progress, deduplication, success only when local/remote action actually completes.

---

## 8. Core UI Acceptance Journeys

1. **Engineer creates a defect:** Login → Choose Project → Create Defect Step 1 → Camera Step 2 → Location Step 3 → Local Save → My Reports → Details.
2. **Offline reporting:** Login while connected once → Go offline → Capture and save defect → Pending Sync badge → Reconnect → Synced badge after Firebase confirmation.
3. **Manager assignment:** Manager Login → Dashboard → Pending Defect → Assign Person & Deadline → Assignment recorded in timeline.
4. **Supervisor verification:** Supervisor Login → Ready for Inspection → Compare before/after images → Verify or Request Rework → Updated timeline/status visible to permitted users.
5. **QR access:** Open defect details → Show QR → Another authorized session scans → Opens matching defect; unauthorized scans show access denied.
6. **CRUD demonstration:** Create, read, edit and delete allowed locally, with remote sync and status/permission protections.

---

## 9. Instructions for Codex / Antigravity

> Use this document as the BuildTrack UI contract. Inspect the **existing FixMyTown Kotlin project first**. Reuse working Jetpack Compose layouts, navigation, Room, Firebase, CameraX, GPS, Maps, Retrofit, WorkManager and QR code implementations. Change branding and domain language from community issues to construction defects. Build the screen-by-screen UI above, connect every interaction to actual repository/business logic, enforce roles on the backend, and keep offline reporting functional. Do not replace real data with mocks or leave inert controls. Match the supplied visual reference where compatible with accessibility and correct behavior. Run all available builds/tests and document any Firebase/API-key/device validation still required.

**Definition of done:** Screens look consistent, navigation works, report CRUD is real, photos and site/location details are retained, local offline save works, online sync updates truthfully, management assignment and supervisor verification honor secure permissions, and the app is demonstrable for the NIBM coursework.
