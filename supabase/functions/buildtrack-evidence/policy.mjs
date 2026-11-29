// Shared pure authorization policy, exercised by Node tests and the deployed handler.
export const MAX_EVIDENCE_BYTES = 5_000_000;
export class ApiError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}
export function demand(condition, status = 403, message = "Evidence access denied") {
  if (!condition) throw new ApiError(status, message);
}
const id = /^[A-Za-z0-9_-]{1,128}$/;
const textMatches = (value, expression) => typeof value === "string" && expression.test(value);
export function validateRequest(body) {
  demand(body && !Array.isArray(body) && typeof body === "object" && body.version === 2 &&
    ["prepare", "confirm", "download"].includes(body.action) && textMatches(body.defectId, id), 400, "Contract v2 required");
  if (body.action === "download") {
    demand(typeof body.path === "string" && body.path.length > 0 && body.path.length <= 500, 400, "Invalid evidence path");
  } else {
    demand(textMatches(body.operationId, /^[A-Za-z0-9_-]{1,120}$/) && ["before", "after"].includes(body.kind) &&
      Number.isSafeInteger(body.size) && body.size > 0 && body.size <= MAX_EVIDENCE_BYTES &&
      textMatches(body.sha256, /^[a-f0-9]{64}$/), 400, "Invalid upload manifest");
  }
}
export function validateTokenClaims(payload, now) {
  demand(textMatches(payload.sub, id) &&
    Number.isSafeInteger(payload.iat) && payload.iat >= 0 && payload.iat <= now &&
    Number.isSafeInteger(payload.auth_time) && payload.auth_time >= 0 && payload.auth_time <= payload.iat &&
    Number.isSafeInteger(payload.exp) && payload.exp > now && payload.exp > payload.iat &&
    (payload.role === undefined || typeof payload.role === "string"), 401, "Invalid Firebase ID token");
}
export function uploadPath(defect, uid, body) {
  demand(textMatches(body.defectId, id) && textMatches(body.operationId, /^[A-Za-z0-9_-]{1,120}$/) &&
    ["before", "after"].includes(body.kind) && textMatches(uid, id) &&
    textMatches(defect.projectId, /^[A-Za-z0-9_-]{1,100}$/), 400, "Invalid evidence identity");
  demand(Number.isSafeInteger(body.size) && body.size > 0 && body.size <= MAX_EVIDENCE_BYTES &&
    textMatches(body.sha256, /^[a-f0-9]{64}$/), 400, "Invalid evidence bytes");
  return `projects/${defect.projectId}/defects/${body.defectId}/${uid}/${body.kind}_${body.operationId}.jpg`;
}
export function authorizeMembership(project, membership, uid, role) {
  demand(Array.isArray(project?.memberUids) && project.memberUids.includes(uid) && membership?.active === true &&
    membership.role === role && ["HEAD_OFFICE_MANAGER", "SITE_ENGINEER", "SITE_SUPERVISOR"].includes(role));
}
export function authorizeUpload(defect, evidence, uid, role, body) {
  demand(defect && defect.isDeleted === false && ["SITE_ENGINEER", "SITE_SUPERVISOR"].includes(role));
  const path = uploadPath(defect, uid, body);
  if (body.kind === "before") {
    demand(defect.ownerUserId === uid && defect.imagePath === path);
  } else {
    // A Firestore transaction has already consumed the single IN_PROGRESS -> READY slot.
    // Retries may outlive inspection, but cannot create another slot or change its bytes.
    demand(defect.assignedTo === uid && defect.repairSubmittedBy === uid &&
      ["READY_FOR_INSPECTION", "RESOLVED", "IN_PROGRESS"].includes(defect.status) &&
      defect.repairImagePath === path && Array.isArray(defect.repairEvidencePaths) && defect.repairEvidencePaths.includes(path) &&
      evidence?.imagePath === path && evidence?.operationId === body.operationId && evidence?.uploaderUid === uid);
  }
  return path;
}
export function authorizeDownload(defect, evidence, path, defectId) {
  demand(defect && defect.isDeleted === false && typeof path === "string" && path.length <= 500 &&
    (path === defect.imagePath || path === defect.repairImagePath ||
      (Array.isArray(defect.repairEvidencePaths) && defect.repairEvidencePaths.includes(path) && evidence?.imagePath === path)));
  const match = /^projects\/([A-Za-z0-9_-]{1,100})\/defects\/([A-Za-z0-9_-]{1,128})\/([A-Za-z0-9_-]{1,128})\/(before|after)_([A-Za-z0-9_-]{1,120})\.jpg$/.exec(path);
  demand(match && match[1] === defect.projectId && match[2] === defectId, 403);
  if (match[4] === "before") demand(match[3] === defect.ownerUserId);
  else demand(evidence?.uploaderUid === match[3] && evidence?.operationId === match[5] && evidence?.imagePath === path);
}
export function sameReservation(row, expected) {
  return ["path", "uploader_uid", "project_id", "defect_id", "operation_id", "kind", "size", "sha256"]
    .every(key => row[key] === expected[key]);
}
