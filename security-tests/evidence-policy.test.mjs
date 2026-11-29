import { test } from 'node:test';
import assert from 'node:assert/strict';
import { authorizeUpload, authorizeDownload, authorizeMembership, sameReservation, validateRequest, validateTokenClaims, MAX_EVIDENCE_BYTES } from '../supabase/functions/buildtrack-evidence/policy.mjs';
import { readFileSync } from 'node:fs';

const body = { defectId: 'defect', operationId: 'repair-1', kind: 'after', size: 1234, sha256: 'a'.repeat(64) };
const path = 'projects/site/defects/defect/repairer/after_repair-1.jpg';
const defect = { projectId: 'site', isDeleted: false, assignedTo: 'repairer', repairSubmittedBy: 'repairer', status: 'READY_FOR_INSPECTION', repairImagePath: path, repairEvidencePaths: [path], ownerUserId: 'owner', imagePath: 'projects/site/defects/defect/owner/before_original.jpg' };
const evidence = { uploaderUid: 'repairer', operationId: 'repair-1', imagePath: path };
const upload = (d = defect, e = evidence, b = body, uid = 'repairer', role = 'SITE_ENGINEER') => authorizeUpload(d, e, uid, role, b);
test('committed repair slot permits an authorized upload and identical retries', () => {
  assert.equal(upload(), path); assert.equal(upload(), path);
});
test('regression: assigned IN_PROGRESS repairer cannot mint arbitrary after paths', () => {
  assert.throws(() => upload({ ...defect, status: 'IN_PROGRESS', repairImagePath: '', repairEvidencePaths: [], repairSubmittedBy: '' }, null));
  assert.throws(() => upload(defect, evidence, { ...body, operationId: 'unbounded-next-photo' }));
});
test('repair requires exact immutable evidence record, uploader, and operation', () => {
  for (const e of [null, { ...evidence, uploaderUid: 'other' }, { ...evidence, operationId: 'other' }, { ...evidence, imagePath: path + '.jpg' }])
    assert.throws(() => upload(defect, e));
});
test('reassignment, deletion, incorrect role and account fail closed', () => {
  assert.throws(() => upload({ ...defect, assignedTo: 'another' }));
  assert.throws(() => upload({ ...defect, isDeleted: true }));
  assert.throws(() => upload(defect, evidence, body, 'other'));
  assert.throws(() => upload(defect, evidence, body, 'repairer', 'HEAD_OFFICE_MANAGER'));
});
test('inspection and rework allow bounded retry of previously committed bytes', () => {
  for (const status of ['READY_FOR_INSPECTION', 'RESOLVED', 'IN_PROGRESS']) assert.equal(upload({ ...defect, status }), path);
});
test('original upload must match owner and committed metadata exactly', () => {
  const b = { ...body, kind: 'before', operationId: 'original' };
  const d = { ...defect, ownerUserId: 'owner' };
  assert.equal(upload(d, null, b, 'owner'), d.imagePath);
  assert.throws(() => upload(d, null, { ...b, operationId: 'invented' }, 'owner'));
});
test('membership needs matching Firebase role, project roster and active membership', () => {
  const project = { memberUids: ['repairer'] }, member = { role: 'SITE_ENGINEER', active: true };
  authorizeMembership(project, member, 'repairer', 'SITE_ENGINEER');
  assert.throws(() => authorizeMembership(project, { ...member, active: false }, 'repairer', 'SITE_ENGINEER'));
  assert.throws(() => authorizeMembership(project, member, 'repairer', 'HEAD_OFFICE_MANAGER'));
  assert.throws(() => authorizeMembership({ memberUids: [] }, member, 'repairer', 'SITE_ENGINEER'));
});
test('download can only read linked current or audited historical evidence', () => {
  authorizeDownload(defect, evidence, path, 'defect');
  assert.throws(() => authorizeDownload(defect, null, path.replace('repair-1', 'invented'), 'defect'));
  const old = { ...defect, repairImagePath: '', repairEvidencePaths: [path] };
  authorizeDownload(old, evidence, path, 'defect');
  assert.throws(() => authorizeDownload(old, null, path, 'defect'));
});
test('byte bounds and operation traversal rejected', () => {
  for (const change of [{ size: 0 }, { size: 5000001 }, { size: 1.5 }, { sha256: 'bad' }, { operationId: '../escape' }])
    assert.throws(() => upload(defect, evidence, { ...body, ...change }));
});
test('reservation replay cannot change hash, size, identity or path', () => {
  const row = { path, uploader_uid: 'repairer', project_id: 'site', defect_id: 'defect', operation_id: 'repair-1', kind: 'after', size: 1234, sha256: body.sha256 };
  assert.equal(sameReservation(row, { ...row }), true);
  for (const [key, value] of Object.entries(row)) assert.equal(sameReservation(row, { ...row, [key]: typeof value === 'number' ? value + 1 : value + 'x' }), false);
});
test('malformed identifiers and hash arrays cannot pass via string coercion', () => {
  const valid = { version: 2, action: 'prepare', ...body };
  validateRequest(valid);
  for (const change of [{ defectId: ['defect'] }, { operationId: ['repair-1'] }, { sha256: [body.sha256] }, { size: '1234' }, { kind: ['after'] }]) {
    assert.throws(() => validateRequest({ ...valid, ...change }));
    assert.throws(() => upload(defect, evidence, { ...body, ...change }));
  }
  for (const input of [null, [], {}, { ...valid, version: '2' }, { ...valid, action: 'upload' }]) assert.throws(() => validateRequest(input));
});
test('malformed Firestore roster or evidence list cannot act as substring membership', () => {
  assert.throws(() => authorizeMembership({ memberUids: 'prefix-repairer-suffix' }, { active: true, role: 'SITE_ENGINEER' }, 'repairer', 'SITE_ENGINEER'));
  assert.throws(() => upload({ ...defect, repairEvidencePaths: path }));
  for (const isDeleted of [undefined, null, 0, 'false']) assert.throws(() => upload({ ...defect, isDeleted }));
});
test('download binds project, defect, uploader and operation to the audited record', () => {
  assert.throws(() => authorizeDownload(defect, evidence, path, 'another-defect'));
  assert.throws(() => authorizeDownload({ ...defect, projectId: 'other-project' }, evidence, path, 'defect'));
  for (const e of [null, { ...evidence, uploaderUid: 'other' }, { ...evidence, operationId: 'other' }])
    assert.throws(() => authorizeDownload(defect, e, path, 'defect'));
  assert.throws(() => authorizeDownload({ ...defect, ownerUserId: 'intruder' }, null, defect.imagePath, 'defect'));
});
test('Firebase timestamp claims must have valid chronological and numeric types', () => {
  const valid = { sub: 'repairer', iat: 100, auth_time: 90, exp: 200 };
  validateTokenClaims(valid, 150);
  for (const change of [{ iat: -1 }, { iat: 151 }, { auth_time: -1 }, { auth_time: 101 }, { exp: 150 }, { exp: 99 },
    { iat: '100' }, { exp: 200.5 }, { auth_time: null }, { sub: ['repairer'] }, { role: [] }])
    assert.throws(() => validateTokenClaims({ ...valid, ...change }, 150));
});
test('exactly 5 MB is authorized; one byte over is rejected before reservation', () => {
  assert.equal(MAX_EVIDENCE_BYTES, 5000000);
  validateRequest({ version: 2, action: 'prepare', ...body, size: MAX_EVIDENCE_BYTES });
  assert.equal(upload(defect, evidence, { ...body, size: MAX_EVIDENCE_BYTES }), path);
  assert.throws(() => validateRequest({ version: 2, action: 'prepare', ...body, size: MAX_EVIDENCE_BYTES + 1 }));
  assert.throws(() => upload(defect, evidence, { ...body, size: MAX_EVIDENCE_BYTES + 1 }));
});
test('SQL and Android limits match the handler; migration is atomic and does not configure Storage', () => {
  const sql = readFileSync(new URL('../supabase/migrations/202610250001_evidence_reservations.sql', import.meta.url), 'utf8');
  const executable = sql.replace(/--[^\n]*/g, '').trim();
  assert.match(executable, /^begin;/i); assert.match(executable, /commit;$/i);
  assert.match(sql, /size between 1 and 5000000/);
  assert.doesNotMatch(executable, /storage\.buckets/i);
  assert.match(sql, /revoke all on function public\.buildtrack_keep_evidence_identity\(\) from public, anon, authenticated;/i);
  const kotlin = readFileSync(new URL('../app/src/main/java/com/shaheem/buildtrack/domain/EvidenceLimits.kt', import.meta.url), 'utf8');
  assert.match(kotlin, /MAX_BYTES = 5_000_000L/);
});
