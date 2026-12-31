import { createServer } from "node:http";
import { timingSafeEqual } from "node:crypto";
import { Server } from "@modelcontextprotocol/sdk/server/index.js";
import { StreamableHTTPServerTransport } from "@modelcontextprotocol/sdk/server/streamableHttp.js";
import { CallToolRequestSchema, ListToolsRequestSchema } from "@modelcontextprotocol/sdk/types.js";
import { z } from "zod";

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

function authorized(req) {
  const header = req.headers.authorization ?? "";
  const supplied = Buffer.from(header.startsWith("Bearer ") ? header.slice(7) : "");
  return supplied.length === secret.length && timingSafeEqual(supplied, secret);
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

function createMcpServer() {
  const server = new Server(
    { name: "mohai-testing-bridge", version: "0.1.0" },
    { capabilities: { tools: {} } }
  );
  server.setRequestHandler(ListToolsRequestSchema, async () => ({
    tools: [
      { name: "mohai_project_status", description: "Read the configured MohAI development branch head and latest CI run. Read-only.", inputSchema: { type: "object", properties: {}, additionalProperties: false } },
      { name: "mohai_recent_test_runs", description: "Read recent Android CI runs for the configured development branch. Read-only.", inputSchema: { type: "object", properties: { limit: { type: "integer", minimum: 1, maximum: 10 } }, additionalProperties: false } },
      { name: "mohai_request_ci_run", description: "Dispatch only the allowlisted Android CI workflow on the configured development branch. No source edits or merges.", inputSchema: { type: "object", properties: { confirm: { type: "boolean", const: true } }, required: ["confirm"], additionalProperties: false } }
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
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ ref: branch })
        });
        return result({ accepted: true, branch, workflow, note: "Dispatch requested; inspect the completed run before reporting results." });
      }
      throw new Error("Tool not found");
    } catch (error) {
      return { isError: true, content: [{ type: "text", text: error.message }] };
    }
  });
  return server;
}

const http = createServer(async (req, res) => {
  const pathname = new URL(req.url ?? "/", "http://localhost").pathname.replace(/\\/$/, "") || "/";
  if (req.method === "GET" && pathname === "/") {
    return res.writeHead(200, { "Content-Type": "application/json", "Cache-Control": "no-store" })
      .end(JSON.stringify({ service: "MohAI Testing Bridge", status: "live", health: "/health", mcp: "/mcp" }));
  }
  if (req.method === "GET" && pathname === "/health") {
    return res.writeHead(200, { "Content-Type": "application/json", "Cache-Control": "no-store" })
      .end(JSON.stringify({ status: "ok" }));
  }
  if (!["/mcp", "/control/status", "/control/disconnect", "/control/connect"].includes(pathname)) return res.writeHead(404).end("Not found");
  if (!authorized(req)) return res.writeHead(401, { "WWW-Authenticate": "Bearer" }).end("Unauthorized");
  if (pathname === "/control/status" && req.method === "GET") {
    res.writeHead(200, { "Content-Type": "application/json", "Cache-Control": "no-store" }).end(JSON.stringify({ connected }));
    return;
  }
  if (pathname === "/control/disconnect" && req.method === "POST") {
    connected = false;
    res.writeHead(200, { "Content-Type": "application/json", "Cache-Control": "no-store" }).end(JSON.stringify({ connected: false, message: "MohAI bridge disconnected; MCP requests are blocked." }));
    return;
  }
  if (pathname === "/control/connect" && req.method === "POST") {
    connected = true;
    res.writeHead(200, { "Content-Type": "application/json", "Cache-Control": "no-store" }).end(JSON.stringify({ connected: true }));
    return;
  }
  if (pathname !== "/mcp" || req.method !== "POST") return res.writeHead(405).end("Method not allowed");
  if (!connected) return res.writeHead(503, { "Content-Type": "application/json", "Cache-Control": "no-store" }).end(JSON.stringify({ error: "MohAI bridge is disconnected" }));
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
http.listen(port, "0.0.0.0", () => console.log(`MohAI Testing Bridge listening on :${port}/mcp`));
