BuildTrack security review — 25 October 2026

CONTENTS
- firestore.rules: existing rules with explicit project/owner immutability checks early in update evaluation.
- storage.rules: the supervisor after-photo permission now requires both a custom claim AND an active matching project/member role.
- security-tests/rules.test.mjs: original suite plus a positive reassignment case, unauthorized reassignment, standalone forged history, and a custom-claim-only Storage abuse case.
- run-security-tests.ps1: runs the existing emulator suite on Windows and fails on the 1000-expression warning.
- firebase.json + security-tests/package.json: copied from the uploaded archive unchanged.

IMPORTANT
These files were reviewed statically. This environment could not install the npm test dependencies, so the modified test suite was NOT run here. It does not prove that 1000-expression warnings are eliminated. Do not deploy until the suite runs without unexpected evaluation failures on your computer.

From D:\FixMyTown:
1. Back up existing firestore.rules, storage.rules, security-tests\rules.test.mjs.
2. Copy replacement rules into D:\FixMyTown and test file into D:\FixMyTown\security-tests.
3. Run: powershell -ExecutionPolicy Bypass -File .\run-security-tests.ps1
4. If tests fail, preserve security-verification.log and ask for diagnosis; do NOT publish the rules.
5. When verified, deploy to only the intended Firebase project; use explicit project ID and include indexes from the existing repo.

EXISTING LIMITATIONS
- Any member can upload a before-image object for a not-yet-created defect UUID, consistent with offline/photo-before-document workflow. Orphan file abuse needs quotas/cleanup or a trusted upload token design for production.
- This test suite does not test the live Firebase project, Maps, real camera, or runtime Android behavior.
- Your project is still missing verified cloud project/member provisioning and production Storage integration.
