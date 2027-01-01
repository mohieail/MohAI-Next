import { createServer } from "node:http";
import { createHash, randomBytes, timingSafeEqual } from "node:crypto";
import { Server } from "@modelcontextprotocol/sdk/server/index.js";
import { StreamableHTTPServerTransport } from "@modelcontextprotocol/sdk/server/streamableHttp.js";
import { CallToolRequestSchema, ListToolsRequestSchema } from "@modelcontextprotocol/sdk/types.js";
import { z } from "zod";
import { handleOpenAiRoute } from "./openai-gateway.mjs";

for (const key of ["MOHAI_BRIDGE_BEARER_TOKEN", "GITHUB_TOKEN"]) {
  if (!process.env[key]) throw new Error(`Missing required environment variable: ${key}`);
}
const secret = Buffer.from(process.env.MOHAI_BRIDGE_BEARER_TOKEN);
if (secret.length < 32) throw new Error("MOHAI_BRIDGE_BEARER_TOKEN must be at least 32 bytes");

const repo = process.env.GITHUB_REPOSITORY ?? "mohieail/MohAI-Next";
const workflow = process.env.GITHUB_WORKFLOW_ID ?? "android-ci.yml";
const branch = process.env.GITHUB_BRANCH ?? "feature/mohai-testing-bridge";
const port = Number(process.env.PORT ?? 8787);
let connected = process.env.MOHAI_BRIDGE_ENABLED === "true";

// Pairing codes and device tokens are deliberately memory-only. A restart revokes
// all sessions. Tokens are never logged or returned by status endpoints.
const pairingCodes = new Map();
const devices = new Map();
const PAIRING_TTL_MS = 5 * 60 * 1000;
const DEVICE_TTL_MS = 24 * 60 * 60 * 1000;
const hash = value => createHash("sha256").update(value).digest("hex");
function authorized(req) {
  const header = req.headers.authorization ?? "";
  const supplied = Buffer.from(header.startsWith("Bearer ") ? header.slice(7) : "");
  return supplied.length === secret.length && timingSafeEqual(supplied, secret);
}
function deviceFor(req) {
  const header = req.headers.authorization ?? "";
  const supplied = header.startsWith("Bearer ") ? header.slice(7) : "";
  if (!supplied) return null;
  const digest = hash(supplied);
  const now = Date.now();
  for (const [id, device] of devices) {
    if (device.expiresAt <= now || device.revoked) {
      devices.delete(id);
      continue;
    }
    const expected = Buffer.from(device.tokenHash, "hex");
    const actual = Buffer.from(digest, "hex");
    if (expected.length === actual.length && timingSafeEqual(expected, actual)) return { id, device };
  }
  return null;
}
async function github(path, options = {}) {
  const response = await fetch(`https://api.github.com/repos/${repo}${path}`, {
    ...options,
    headers: {
      Accept: "application/vnd.github+json",
      Authorization: `Bearer ${process.env.GITHUB_TOKEN}`,
      "X-GitHub-Api-Version": "2022-11-28",
      ...(options.headers ?? {})
    }
  });
  if (!response.ok) throw new Error(`GitHub API returned ${response.status}`);
  return response.status === 204 ? {} : response.json();
}
const result = data => ({ content: [{ type: "text", text: JSON.stringify(data, null, 2) }] });
const send = (res, status, data) => res.writeHead(status, {
  "Content-Type": "application/json", "Cache-Control": "no-store",
  "Pragma": "no-cache"
}).end(JSON.stringify(data));

function createMcpServer() {
  const server = new Server(
    { name: "mohai-testing-bridge", version: "0.2.0" },
    { capabilities: { tools: {} } }
  );
  server.setRequestHandler(ListToolsRequestSchema, async () => ({
    tools: [
      { name: "mohai_project_status", description: "Read the configured MohAI development branch head and latest CI run. Read-only.", inputSchema: { type: "object", properties: {}, additionalProperties: false } },
      { name: "mohai_recent_test_runs", description: "Read recent Android CI runs for the configured development branch. Read-only.", inputSchema: { type: "object", properties: { limit: { type: "integer", minimum: 1, maximum: 10 } }, additionalProperties: false } },
      { name: "mohai_request_ci_run", description: "Dispatch only the allowlisted Android CI workflow on the configured development branch. No source edits or merges.", inputSchema: { type: "object", properties: { confirm: { type: "boolean", const: true } }, required: ["confirm"], additionalProperties: false } },
      { name: "mohai_create_pairing_code", description: "Create a one-time five-minute pairing code for one user-approved MohAI Android device. The code is shown only in this response.", inputSchema: { type: "object", properties: { device_name: { type: "string", minLength: 1, maxLength: 48 } }, required: ["device_name"], additionalProperties: false } },
      { name: "mohai_device_status", description: "Read the paired Android agent's latest heartbeat and safe app state. Read-only; never exposes device credentials.", inputSchema: { type: "object", properties: {}, additionalProperties: false } },
      { name: "mohai_revoke_device", description: "Revoke the currently paired Android agent immediately.", inputSchema: { type: "object", properties: { confirm: { type: "boolean", const: true } }, required: ["confirm"], additionalProperties: false } }
    ]
  }));
  server.setRequestHandler(CallToolRequestSchema, async request => {
    const args = request.params.arguments ?? {};
    try {
      if (request.params.name === "mohai_project_status") {
        const [ref, runs] = await Promise.all([
          github(`/branches/${encodeURIComponent(branch)}`),
          github(`/actions/workflows/${encodeURIComponent(workflow)}/runs?branch=${encodeURIComponent(branch)}&per_page=1`)
        ]);
        return result({ repository: repo, branch, head_sha: ref.commit.sha, latest_ci: runs.workflow_runs?.[0] ?? null });
      }
      if (request.params.name === "mohai_recent_test_runs") {
        const { limit } = z.object({ limit: z.number().int().min(1).max(10).default(5) }).parse(args);
        const runs = await github(`/actions/workflows/${encodeURIComponent(workflow)}/runs?branch=${encodeURIComponent(branch)}&per_page=${limit}`);
        return result(runs.workflow_runs ?? []);
      }
      if (request.params.name === "mohai_request_ci_run") {
        z.object({ confirm: z.literal(true) }).parse(args);
        await github(`/actions/workflows/${encodeURIComponent(workflow)}/dispatches`, {
          method: "POST", headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ ref: branch })
        });
        return result({ accepted: true, branch, workflow, note: "Dispatch requested; inspect the completed run before reporting results." });
      }
      if (request.params.name === "mohai_create_pairing_code") {
        const { device_name } = z.object({ device_name: z.string().trim().min(1).max(48) }).parse(args);
        const code = randomBytes(4).toString("hex").toUpperCase();
        pairingCodes.set(hash(code), { deviceName: device_name, expiresAt: Date.now() + PAIRING_TTL_MS });
        return result({ pairing_code: code, expires_in_seconds: 300, device_name, instructions: "Enter this code in MohAI > Settings > Testing Agent. It is single-use and expires in five minutes." });
      }
      if (request.params.name === "mohai_device_status") {
        const active = [...devices.values()].find(device => !device.revoked && device.expiresAt > Date.now());
        return result(active ? {
          paired: true, device_name: active.deviceName, last_seen: active.lastSeen,
          app_state: active.appState, token_expires_at: new Date(active.expiresAt).toISOString()
        } : { paired: false });
      }
      if (request.params.name === "mohai_revoke_device") {
        z.object({ confirm: z.literal(true) }).parse(args);
        for (const device of devices.values()) device.revoked = true;
        devices.clear();
        pairingCodes.clear();
        return result({ paired: false, revoked: true });
      }
      throw new Error("Tool not found");
    } catch (error) {
      return { isError: true, content: [{ type: "text", text: error.message }] };
    }
  });
  return server;
}

const http = createServer(async (req, res) => {
  const pathname = new URL(req.url ?? "/", "http://localhost").pathname;
  if (req.method === "GET" && pathname === "/") {
    return send(res, 200, { service: "MohAI Testing Bridge", status: "live", health: "/health", mcp: "/mcp" });
  }
  if (req.method === "GET" && pathname === "/health") return send(res, 200, { status: "ok" });
  if (pathname === "/ai/status" || pathname === "/ai/openai/chat") {
    const handled = await handleOpenAiRoute(req, res, { deviceFor });
    if (handled) return;
  }

  // Android pairing endpoint: a one-time code is exchanged for a scoped,
  // expiring device token. No bearer/admin secret is embedded in the APK.
  if (pathname === "/device/pair" && req.method === "POST") {
    let body;
    try { body = await readJson(req); } catch { return send(res, 400, { error: "Invalid JSON" }); }
    const parsed = z.object({ code: z.string().regex(/^[A-F0-9]{8}$/) }).safeParse(body);
    if (!parsed.success) return send(res, 400, { error: "Invalid pairing code" });
    const key = hash(parsed.data.code);
    const pending = pairingCodes.get(key);
    if (!pending || pending.expiresAt <= Date.now()) {
      pairingCodes.delete(key);
      return send(res, 401, { error: "Pairing code is invalid or expired" });
    }
    pairingCodes.delete(key);
    const token = randomBytes(32).toString("base64url");
    const id = randomBytes(12).toString("hex");
    devices.set(id, {
      deviceName: pending.deviceName, tokenHash: hash(token),
      expiresAt: Date.now() + DEVICE_TTL_MS, lastSeen: null, appState: null, revoked: false
    });
    return send(res, 200, { device_id: id, device_token: token, expires_in_seconds: DEVICE_TTL_MS / 1000 });
  }
  if (pathname === "/device/heartbeat" && req.method === "POST") {
    const active = deviceFor(req);
    if (!active) return send(res, 401, { error: "Device session expired or revoked" });
    let body;
    try { body = await readJson(req); } catch { return send(res, 400, { error: "Invalid JSON" }); }
    const parsed = z.object({
      app_version: z.string().max(32), android_version: z.string().max(32),
      screen: z.enum(["home", "settings", "companion", "studio", "unknown"]),
      overlay_running: z.boolean()
    }).strict().safeParse(body);
    if (!parsed.success) return send(res, 400, { error: "Invalid app state" });
    active.device.lastSeen = new Date().toISOString();
    active.device.appState = parsed.data;
    return send(res, 200, { accepted: true, next_heartbeat_seconds: 60 });
  }
  if (pathname === "/device/status" && req.method === "GET") {
    const active = deviceFor(req);
    if (!active) return send(res, 401, { error: "Device session expired or revoked" });
    return send(res, 200, { paired: true, device_name: active.device.deviceName, expires_at: new Date(active.device.expiresAt).toISOString() });
  }
  if (pathname === "/device/revoke" && req.method === "POST") {
    const active = deviceFor(req);
    if (!active) return send(res, 401, { error: "Device session expired or revoked" });
    devices.delete(active.id);
    return send(res, 200, { paired: false, revoked: true });
  }

  if (!["/mcp", "/control/status", "/control/disconnect", "/control/connect"].includes(pathname)) return res.writeHead(404).end("Not found");
  if (!authorized(req)) return res.writeHead(401, { "WWW-Authenticate": "Bearer" }).end("Unauthorized");
  if (pathname === "/control/status" && req.method === "GET") return send(res, 200, { connected });
  if (pathname === "/control/disconnect" && req.method === "POST") {
    connected = false;
    devices.clear();
    pairingCodes.clear();
    return send(res, 200, { connected: false, paired: false, message: "Bridge disconnected; all device sessions revoked." });
  }
  if (pathname === "/control/connect" && req.method === "POST") {
    connected = true;
    return send(res, 200, { connected: true });
  }
  if (pathname !== "/mcp" || req.method !== "POST") return res.writeHead(405).end("Method not allowed");
  if (!connected) return send(res, 503, { error: "MohAI bridge is disconnected" });
  const server = createMcpServer();
  const transport = new StreamableHTTPServerTransport({ sessionIdGenerator: undefined });
  res.on("close", () => { void transport.close(); void server.close(); });
  try {
    await server.connect(transport);
    await transport.handleRequest(req, res);
  } catch {
    if (!res.headersSent) res.writeHead(500).end("MCP request failed");
  }
});
async function readJson(req) {
  let raw = "";
  for await (const chunk of req) {
    raw += chunk;
    if (raw.length > 4096) throw new Error("Request too large");
  }
  return JSON.parse(raw);
}
http.listen(port, "0.0.0.0", () => console.log(`MohAI Testing Bridge listening on :${port}/mcp`));
