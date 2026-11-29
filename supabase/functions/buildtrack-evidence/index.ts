import { createClient } from "npm:@supabase/supabase-js@2";
import { createRemoteJWKSet, jwtVerify } from "npm:jose@6";
import { ApiError, demand, authorizeMembership, authorizeUpload, authorizeDownload, sameReservation, validateRequest, validateTokenClaims, MAX_EVIDENCE_BYTES } from "./policy.mjs";

const projectId = "fixmytown-d6b91";
const keys = createRemoteJWKSet(new URL("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com"));
const headers = { "Cache-Control": "no-store" };
const json = (value: object, status = 200) => Response.json({ version: 2, ...value }, { status, headers });
function unpack(value: any): any {
  if (value.stringValue !== undefined) return value.stringValue;
  if (value.booleanValue !== undefined) return value.booleanValue;
  if (value.arrayValue) return (value.arrayValue.values ?? []).map(unpack);
  return value.timestampValue ?? value.integerValue ?? null;
}
async function document(path: string, token: string) {
  const url = `https://firestore.googleapis.com/v1/projects/${projectId}/databases/(default)/documents/${path}`;
  const response = await fetch(url, { headers: { Authorization: `Bearer ${token}` }, redirect: "error", signal: AbortSignal.timeout(10000) });
  if (response.status === 404) return null;
  demand(response.ok, [401, 403].includes(response.status) ? 403 : 502, "Firestore authorization unavailable");
  return Object.fromEntries(Object.entries((await response.json()).fields ?? {}).map(([k, v]) => [k, unpack(v)]));
}
export async function requestBody(req: Request): Promise<unknown> {
  // Enforce bytes while reading, including chunked requests and multibyte UTF-8.
  const reader = req.body?.getReader();
  demand(reader, 400, "JSON body required");
  const chunks: Uint8Array[] = [];
  let length = 0;
  try {
    while (true) {
      const { done, value } = await reader!.read();
      if (done) break;
      length += value.byteLength;
      if (length > 4096) {
        await reader!.cancel();
        throw new ApiError(413, "Request too large");
      }
      chunks.push(value);
    }
  } finally { reader!.releaseLock(); }
  const bytes = new Uint8Array(length);
  let offset = 0;
  for (const chunk of chunks) { bytes.set(chunk, offset); offset += chunk.length; }
  try { return JSON.parse(new TextDecoder("utf-8", { fatal: true }).decode(bytes)); }
  catch { throw new ApiError(400, "Invalid JSON"); }
}
function storageAdmin() {
  const named = Deno.env.get("SUPABASE_SECRET_KEYS");
  const secret = named ? JSON.parse(named).default : Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const url = Deno.env.get("SUPABASE_URL");
  demand(url && secret, 503, "Storage server unavailable");
  return createClient(url!, secret!, { auth: { persistSession: false, autoRefreshToken: false } });
}
async function handle(req: Request): Promise<Response> {
  if (req.method !== "POST") return json({ error: "Method not allowed" }, 405);
  const token = /^Bearer\s+([^\s]+)$/i.exec(req.headers.get("Authorization") ?? "")?.[1];
  if (!token || token.length > 8192) return json({ error: "Firebase sign-in required" }, 401);
  let uid: string, role: string;
  try {
    const { payload } = await jwtVerify(token, keys, {
      issuer: `https://securetoken.google.com/${projectId}`, audience: projectId, algorithms: ["RS256"],
      requiredClaims: ["sub", "exp", "iat", "auth_time"],
    });
    // Firebase ID tokens have one string audience; jose also supports multi-audience JWTs.
    demand(payload.aud === projectId, 401, "Invalid Firebase audience");
    validateTokenClaims(payload, Math.floor(Date.now() / 1000));
    uid = payload.sub!;
    role = typeof payload.role === "string" ? payload.role : "SITE_ENGINEER";
  } catch { return json({ error: "Invalid or expired Firebase ID token" }, 401); }
  try {
    const body: any = await requestBody(req);
    validateRequest(body);
    // Never trust caller-supplied projectId, uploader or object path for uploads.
    const defect = await document(`defects/${body.defectId}`, token);
    demand(defect && defect.isDeleted === false && typeof defect.projectId === "string" && /^[A-Za-z0-9_-]{1,100}$/.test(defect.projectId));
    const pid = defect!.projectId as string;
    const project = await document(`projects/${pid}`, token);
    const member = await document(`projects/${pid}/members/${uid}`, token);
    authorizeMembership(project, member, uid, role);
    const admin = storageAdmin();
    const bucket = admin.storage.from("defect-evidence");
    const reservations = admin.from("buildtrack_evidence_uploads");
    if (body.action === "download") {
      const filename = typeof body.path === "string" ? body.path.split("/").at(-1) : "";
      const evidence = filename && /^after_[A-Za-z0-9_-]+\.jpg$/.test(filename)
        ? await document(`defects/${body.defectId}/evidence/${filename}`, token) : null;
      authorizeDownload(defect, evidence, body.path, body.defectId);
      const { data: row, error: lookupError } = await reservations.select("confirmed_at").eq("path", body.path).maybeSingle();
      demand(!lookupError, 503, "Evidence registry unavailable");
      demand(row?.confirmed_at, 404, "Photograph upload is pending or requires legacy migration");
      const { data, error } = await bucket.createSignedUrl(body.path, 60);
      demand(data && !error, 404, "Photograph unavailable");
      return json({ path: body.path, signedDownloadUrl: data!.signedUrl, expiresInSeconds: 60 });
    }
    const evidence = body.kind === "after" && /^[A-Za-z0-9_-]{1,120}$/.test(body.operationId ?? "")
      ? await document(`defects/${body.defectId}/evidence/after_${body.operationId}.jpg`, token) : null;
    const path = authorizeUpload(defect, evidence, uid, role, body);
    const identity = { path, uploader_uid: uid, project_id: pid, defect_id: body.defectId,
      operation_id: body.operationId, kind: body.kind, size: body.size, sha256: body.sha256 };
    // INSERT ... ON CONFLICT DO NOTHING: repeated requests cannot change a reservation.
    if (body.action === "prepare") {
      const { error } = await reservations.upsert(identity, { onConflict: "path", ignoreDuplicates: true });
      demand(!error, 503, "Unable to reserve evidence");
    }
    const { data: row, error } = await reservations.select("*").eq("path", path).maybeSingle();
    demand(!error && row, 409, "Evidence reservation required");
    demand(sameReservation(row, identity), 409, "Evidence operation cannot change its bytes");
    // A conflict or lost PUT response is successful only if stored bytes match this reservation.
    if (!row!.confirmed_at) {
      const stored = await bucket.download(path);
      const storageError = stored.error as { status?: number; statusCode?: string; code?: string } | null;
      const missingObject = storageError?.code === "NoSuchKey" || storageError?.statusCode === "404" || storageError?.status === 404;
      if (!stored.data && missingObject && body.action === "prepare") {
        // An object may already exist after a lost response. Check it before issuing another PUT.
        // Signing remains immutable; storage errors never authorize an overwrite.
        const signed = await bucket.createSignedUploadUrl(path, { upsert: false });
        demand(signed.data && !signed.error, 502, "Unable to sign evidence upload");
        return json({ path, uploaded: false, signedUploadUrl: signed.data!.signedUrl, expiresInSeconds: 7200 });
      }
      demand(stored.data && !stored.error, missingObject ? 409 : 502,
        missingObject ? "Photograph upload is pending" : "Unable to inspect stored photograph");
      demand(stored.data!.size === body.size && stored.data!.size <= MAX_EVIDENCE_BYTES, 409, "Photograph size mismatch");
      const bytes = new Uint8Array(await stored.data!.arrayBuffer());
      demand(bytes[0] === 255 && bytes[1] === 216 && bytes[2] === 255, 409, "JPEG photograph required");
      const hash = [...new Uint8Array(await crypto.subtle.digest("SHA-256", bytes))].map(b => b.toString(16).padStart(2, "0")).join("");
      demand(hash === body.sha256, 409, "Photograph hash mismatch");
      const updated = await reservations.update({ confirmed_at: new Date().toISOString() }).eq("path", path).is("confirmed_at", null);
      demand(!updated.error, 503, "Unable to confirm evidence");
    }
    return json({ path, uploaded: true });
  } catch (error) {
    if (error instanceof ApiError) return json({ error: error.message }, error.status);
    console.error("BuildTrack evidence request failed"); // Never log bearer tokens or signed URLs.
    return json({ error: "Evidence service unavailable" }, 503);
  }
}
export default { fetch: handle };
