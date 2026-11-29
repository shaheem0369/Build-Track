// Runs no authenticated operation unless all fixture inputs are supplied.
// Tokens are read from the process environment and never printed or persisted.
import assert from 'node:assert/strict';
import { MAX_EVIDENCE_BYTES } from '../supabase/functions/buildtrack-evidence/policy.mjs';
import { readFile } from 'node:fs/promises';
import { createHash, randomUUID } from 'node:crypto';

const endpoint = 'https://bddwlcznllmcskisgjrz.supabase.co/functions/v1/buildtrack-evidence';
const root = 'https://firestore.googleapis.com/v1/projects/fixmytown-d6b91/databases/(default)/documents';
const token = process.env.BUILDTRACK_FIREBASE_ID_TOKEN;
async function call(body, bearer = token) {
  return fetch(endpoint, { method: 'POST', redirect: 'error', headers: {
    'Content-Type': 'application/json', ...(bearer ? { Authorization: `Bearer ${bearer}` } : {}),
  }, body: JSON.stringify({ version: 2, ...body }) });
}
for (const [name, bearer] of [['missing', null], ['invalid', 'not-a-firebase-token']]) {
  assert.equal((await call({ action: 'prepare' }, bearer)).status, 401);
  console.log(`PASS live ${name} Firebase token -> 401`);
}
if (!token || !process.env.BUILDTRACK_TEST_PROJECT || !process.env.BUILDTRACK_TEST_JPEG) {
  console.log('NOT RUN: authenticated upload/download/retry. Requires BUILDTRACK_FIREBASE_ID_TOKEN, BUILDTRACK_TEST_PROJECT, BUILDTRACK_TEST_JPEG and approved v2 backend deployment.');
  process.exit(0);
}
const bytes = await readFile(process.env.BUILDTRACK_TEST_JPEG);
assert(bytes.length > 0 && bytes.length <= MAX_EVIDENCE_BYTES && bytes[0] === 255 && bytes[1] === 216);
const uid = JSON.parse(Buffer.from(token.split('.')[1], 'base64url')).sub;
assert.match(uid, /^[A-Za-z0-9_-]{1,128}$/); // Identity is ultimately verified by Firebase/Edge, not by this decode.
const projectId = process.env.BUILDTRACK_TEST_PROJECT;
assert.match(projectId, /^[A-Za-z0-9_-]{1,100}$/);
const projectResponse = await fetch(`${root}/projects/${projectId}`, { headers: { Authorization: `Bearer ${token}` } });
assert.equal(projectResponse.status, 200, 'Firebase project read must be authorized');
const project = (await projectResponse.json()).fields;
const defectId = randomUUID(), operationId = randomUUID();
const path = `projects/${projectId}/defects/${defectId}/${uid}/before_${operationId}.jpg`;
const field = v => typeof v === 'boolean' ? { booleanValue: v } : typeof v === 'number'
  ? (Number.isInteger(v) ? { integerValue: String(v) } : { doubleValue: v }) : { stringValue: v };
const fields = values => Object.fromEntries(Object.entries(values).map(([k,v]) => [k, field(v)]));
const name = `projects/fixmytown-d6b91/databases/(default)/documents/defects/${defectId}`;
const report = { defectId, ownerUserId: uid, ownerName: '', projectId, projectName: project.projectName.stringValue,
  title: '[Evidence test] Supabase integration', description: 'Dedicated evidence integration test fixture; retain for audit.',
  category: 'OTHER', priority: 'LOW', building: 'Test', floor: 'Test', room: 'Test',
  latitude: Number(project.latitude.doubleValue ?? project.latitude.integerValue),
  longitude: Number(project.longitude.doubleValue ?? project.longitude.integerValue),
  imagePath: path, repairImagePath: '', status: 'PENDING', assignedTo: '', assignedToName: '', deadline: 0,
  managerNote: '', isDeleted: false, lastMutation: operationId };
const committed = await fetch(`${root}:commit`, { method: 'POST', headers: {
  Authorization: `Bearer ${token}`, 'Content-Type': 'application/json',
}, body: JSON.stringify({ writes: [
  { update: { name, fields: fields(report) }, currentDocument: { exists: false }, updateTransforms:
    ['createdAt','updatedAt'].map(fieldPath => ({ fieldPath, setToServerValue: 'REQUEST_TIME' })) },
  { update: { name: `${name}/history/${operationId}`, fields: fields({ previousStatus: '', newStatus: 'PENDING',
    updatedBy: uid, updatedByName: '', comment: 'Evidence integration test fixture.' }) },
    currentDocument: { exists: false }, updateTransforms: [{ fieldPath: 'updatedAt', setToServerValue: 'REQUEST_TIME' }] },
] }) });
assert.equal(committed.status, 200, 'Metadata must commit under current Firestore rules before upload');
console.log(`PASS metadata-first fixture ${defectId} (retained for audit)`);
const manifest = { defectId, operationId, kind: 'before', size: bytes.length, sha256: createHash('sha256').update(bytes).digest('hex') };
async function success(body) {
  const response = await call(body); assert.equal(response.status, 200);
  const data = await response.json(); assert.equal(data.version, 2); assert.equal(data.path, path); return data;
}
const prepared = await success({ action: 'prepare', ...manifest });
assert.equal(prepared.uploaded, false);
const signed = new URL(prepared.signedUploadUrl);
assert.equal(signed.origin, new URL(endpoint).origin);
assert(signed.pathname.startsWith('/storage/v1/object/upload/sign/defect-evidence/'));
const put = () => fetch(signed, { method: 'PUT', redirect: 'error', headers: { 'Content-Type': 'image/jpeg', 'x-upsert': 'false' }, body: bytes });
assert((await put()).ok, 'Signed immutable upload must succeed');
// Deliberately omit confirm: simulate process death/lost PUT response, then retry prepare.
assert.equal((await success({ action: 'prepare', ...manifest })).uploaded, true);
assert.equal((await success({ action: 'confirm', ...manifest })).uploaded, true);
assert(!(await put()).ok, 'Replayed upload URL must not overwrite an existing object');
assert.equal((await call({ action: 'prepare', ...manifest, sha256: '0'.repeat(64) })).status, 409);
assert.equal((await call({ action: 'prepare', ...manifest, operationId: randomUUID() })).status, 403);
assert.equal((await call({ action: 'download', defectId, path: path.replace('before_', 'after_') })).status, 403);
const download = await success({ action: 'download', defectId, path });
const downloadUrl = new URL(download.signedDownloadUrl);
assert.equal(downloadUrl.origin, new URL(endpoint).origin);
const downloaded = await fetch(downloadUrl, { redirect: 'error' }); assert(downloaded.ok);
assert.equal(createHash('sha256').update(Buffer.from(await downloaded.arrayBuffer())).digest('hex'), manifest.sha256);
console.log('PASS live Firebase-authenticated original upload, signed download, unauthorized path rejection, immutable overwrite rejection, and lost-response retry');
console.log('Still requires Android device verification: offline WorkManager retry and after-repair submission with separate staff accounts.');
