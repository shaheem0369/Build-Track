// Local HTTP-boundary tests: real RSA JWT verification, mocked Firestore/PostgREST/Storage.
// These do not claim to exercise the deployed Firebase rules or Supabase Storage service.
import { exportJWK, generateKeyPair, SignJWT } from "npm:jose@6";
import handler, { requestBody } from "./index.ts";
const equal = (actual: unknown, expected: unknown) => {
  if (JSON.stringify(actual) !== JSON.stringify(expected)) throw new Error(`Expected ${JSON.stringify(expected)}, got ${JSON.stringify(actual)}`);
};
Deno.test("authenticated handler: bounded reservations, confirmation, retry and access checks", async () => {
  const realFetch = globalThis.fetch;
  const { privateKey, publicKey } = await generateKeyPair("RS256");
  const jwk = { ...await exportJWK(publicKey), kid: "buildtrack-test", alg: "RS256", use: "sig" };
  const now = Math.floor(Date.now() / 1000);
  const baseClaims = { sub: "repairer", iss: "https://securetoken.google.com/fixmytown-d6b91", aud: "fixmytown-d6b91",
    role: "SITE_ENGINEER", auth_time: now, iat: now, exp: now + 3600 };
  const sign = (claims: Record<string, unknown> = {}) => new SignJWT({ ...baseClaims, ...claims })
    .setProtectedHeader({ alg: "RS256", kid: jwk.kid }).sign(privateKey);
  const token = await sign();
  const envNames = ["SUPABASE_URL", "SUPABASE_SERVICE_ROLE_KEY", "SUPABASE_SECRET_KEYS"];
  const originalEnv = envNames.map(name => Deno.env.get(name));
  Deno.env.set("SUPABASE_URL", "https://buildtrack-test.supabase.co");
  Deno.env.set("SUPABASE_SERVICE_ROLE_KEY", "test-service-role-never-deployed");
  Deno.env.delete("SUPABASE_SECRET_KEYS");
  const operationId = "repair-1", defectId = "defect";
  const path = "projects/site/defects/defect/repairer/after_repair-1.jpg";
  const bytes = new Uint8Array([255,216,255,10,20,30]);
  const sha256 = [...new Uint8Array(await crypto.subtle.digest("SHA-256", bytes))].map(b => b.toString(16).padStart(2,"0")).join("");
  let defect: any = { projectId: "site", isDeleted: false, status: "IN_PROGRESS", assignedTo: "repairer", repairImagePath: "", repairSubmittedBy: "", repairEvidencePaths: [] };
  let evidence: any = null, row: any = null, stored: Uint8Array | null = null, signed = 0;
  let project: any = { memberUids: ["repairer"] }, member: any = { role: "SITE_ENGINEER", active: true };
  let storageStatus = 404, firestoreStatus = 200, reads = 0;
  const pack = (v: any): any => Array.isArray(v) ? { arrayValue: { values: v.map(pack) } } : typeof v === "boolean" ? { booleanValue: v } : { stringValue: v };
  const doc = (data: any) => data ? Response.json({ fields: Object.fromEntries(Object.entries(data).map(([k,v]) => [k,pack(v)])) }) : new Response(null, { status: 404 });
  globalThis.fetch = async (input: any, init?: RequestInit): Promise<Response> => {
    const request = new Request(input, init), url = new URL(request.url);
    if (url.hostname === "www.googleapis.com") return Response.json({ keys: [jwk] });
    if (url.hostname === "firestore.googleapis.com") {
      reads++;
      equal(request.headers.get("Authorization"), `Bearer ${token}`);
      if (firestoreStatus !== 200) return new Response(null, { status: firestoreStatus });
      if (url.pathname.endsWith("/projects/site")) return doc(project);
      if (url.pathname.endsWith("/members/repairer")) return doc(member);
      if (url.pathname.endsWith("/evidence/after_repair-1.jpg")) return doc(evidence);
      if (url.pathname.includes("/evidence/")) return doc(null);
      if (url.pathname.endsWith("/defects/defect")) return doc(defect);
      throw new Error("Unexpected Firestore path");
    }
    equal(url.hostname, "buildtrack-test.supabase.co");
    if (url.pathname.startsWith("/rest/v1/buildtrack_evidence_uploads")) {
      if (request.method === "POST") { row ??= await request.json(); return new Response(null, { status: 201 }); }
      if (request.method === "PATCH") { row = { ...row, ...await request.json() }; return new Response(null, { status: 204 }); }
      return Response.json(row ? [row] : []);
    }
    if (url.pathname.includes("/object/upload/sign/")) {
      signed++; equal(request.headers.get("x-upsert"), null);
      return Response.json({ url: `${url.pathname.replace('/storage/v1', '')}?token=test` });
    }
    if (url.pathname.includes("/object/sign/")) return Response.json({ signedURL: `/object/sign/defect-evidence/${path}?token=test` });
    if (url.pathname.includes("/object/defect-evidence/")) return stored ? new Response(new Uint8Array(stored).buffer, { headers: { "Content-Type": "image/jpeg" } })
      : Response.json({ statusCode: String(storageStatus), error: "fixture_error", message: "Storage fixture error" }, { status: storageStatus });
    throw new Error(`Unexpected storage path: ${url.pathname}`);
  };
  const manifest = { version: 2, defectId, operationId, kind: "after", size: bytes.length, sha256 };
  const call = (action: string, extra: object = {}, bearer: string | null = token) => handler.fetch(new Request("https://edge.test", {
    method: "POST", headers: { "Content-Type": "application/json", ...(bearer ? { Authorization: `Bearer ${bearer}` } : {}) },
    body: JSON.stringify({ ...manifest, action, ...extra }),
  }));
  try {
    equal((await call("prepare", {}, null)).status, 401);
    equal((await call("prepare", {}, "invalid")).status, 401);
    for (const changes of [{ iss: "https://securetoken.google.com/other" }, { aud: "other" }, { aud: [baseClaims.aud, "other"] }, { exp: now - 1 },
      { exp: undefined }, { iat: now + 60 }, { auth_time: now + 60 }, { auth_time: -1 }, { role: [] }]) {
      equal((await call("prepare", {}, await sign(changes))).status, 401);
    }
    const badKey = (await generateKeyPair("RS256")).privateKey;
    const forged = await new SignJWT(baseClaims).setProtectedHeader({ alg: "RS256", kid: jwk.kid }).sign(badKey);
    equal((await call("prepare", {}, forged)).status, 401);
    const wrongAlgorithm = await new SignJWT(baseClaims).setProtectedHeader({ alg: "HS256" }).sign(new Uint8Array(32));
    equal((await call("prepare", {}, wrongAlgorithm)).status, 401);
    equal(reads, 0);
    equal((await call("prepare", { operationId: [operationId] })).status, 400);
    equal(reads, 0);
    firestoreStatus = 403; equal((await call("prepare")).status, 403); firestoreStatus = 200;
    member.active = false; equal((await call("prepare")).status, 403); member.active = true;
    member.role = "HEAD_OFFICE_MANAGER"; equal((await call("prepare")).status, 403); member.role = "SITE_ENGINEER";
    project = { memberUids: "repairer" }; equal((await call("prepare")).status, 403); project = { memberUids: ["repairer"] };
    equal((await call("prepare")).status, 403); // Original vulnerability: arbitrary IN_PROGRESS slot.
    equal(signed, 0);
    defect = { ...defect, status: "READY_FOR_INSPECTION", repairSubmittedBy: "repairer", repairImagePath: path, repairEvidencePaths: [path] };
    evidence = { imagePath: path, uploaderUid: "repairer", operationId };
    for (const status of [403, 500, 503]) {
      storageStatus = status; equal((await call("prepare")).status, 502); equal(signed, 0);
    }
    storageStatus = 404;
    const prepared = await call("prepare"); equal(prepared.status, 200);
    equal((await prepared.json()).uploaded, false); equal(signed, 1);
    equal((await call("download", { path })).status, 404);
    equal((await call("prepare", { sha256: "b".repeat(64) })).status, 409);
    equal((await call("confirm")).status, 409);
    stored = new Uint8Array([255,216,255,11,21,31]);
    equal((await call("confirm")).status, 409); equal(row.confirmed_at, undefined);
    equal((await call("prepare")).status, 409); equal(signed, 1);
    stored = new Uint8Array([255,216,255]); // Right prefix, wrong actual size.
    equal((await call("confirm")).status, 409); equal(row.confirmed_at, undefined);
    stored = new Uint8Array([0,0,0,10,20,30]); // Correct size, not a JPEG.
    equal((await call("confirm")).status, 409); equal(row.confirmed_at, undefined);
    stored = bytes; // Simulate successful storage PUT and lost response before confirm.
    const retry = await call("prepare"); equal(retry.status, 200); equal((await retry.json()).uploaded, true);
    equal(signed, 1); // A successful lost-response retry does not mint another PUT.
    equal((await call("confirm")).status, 200);
    equal((await call("download", { path })).status, 200);
    equal((await call("download", { path: path.replace("repair-1", "arbitrary") })).status, 403);
    defect.assignedTo = "other"; equal((await call("prepare")).status, 403);
    defect.assignedTo = "repairer"; defect.isDeleted = true; equal((await call("download", { path })).status, 403);
    // Original uploads remain compatible with the exact imagePath saved by Android/Firestore.
    const originalPath = "projects/site/defects/defect/repairer/before_repair-1.jpg";
    row = null; stored = null;
    defect = { projectId: "site", isDeleted: false, ownerUserId: "repairer", imagePath: originalPath };
    const original = await call("prepare", { kind: "before" }); equal(original.status, 200);
    equal((await original.json()).path, originalPath);
    const signedBeforeDenial = signed;
    defect.ownerUserId = "another-user";
    equal((await call("prepare", { kind: "before" })).status, 403); equal(signed, signedBeforeDenial);
  } finally {
    globalThis.fetch = realFetch;
    envNames.forEach((name, i) => originalEnv[i] === undefined ? Deno.env.delete(name) : Deno.env.set(name, originalEnv[i]!));
  }
});

Deno.test("request byte limit cancels an oversized chunked body before buffering the rest", async () => {
  let cancelled = false;
  const stream = new ReadableStream<Uint8Array>({
    start(controller) { controller.enqueue(new Uint8Array(4097)); },
    cancel() { cancelled = true; },
  });
  let status = 0;
  try { await requestBody(new Request("https://edge.test", { method: "POST", body: stream })); }
  catch (error) { status = (error as { status: number }).status; }
  equal(status, 413); equal(cancelled, true);
});

Deno.test("request JSON validation counts UTF-8 bytes and rejects invalid encoding", async () => {
  for (const [body, expected] of [[JSON.stringify({ value: "é".repeat(2050) }), 413], ["{invalid", 400],
    [new Uint8Array([0xff]).buffer, 400]] as const) {
    let status = 0;
    try { await requestBody(new Request("https://edge.test", { method: "POST", body })); }
    catch (error) { status = (error as { status: number }).status; }
    equal(status, expected);
  }
});
