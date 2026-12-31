import { createServer } from "node:http";
import { randomUUID, timingSafeEqual } from "node:crypto";
import { Server } from "@modelcontextprotocol/sdk/server/index.js";
import { StreamableHTTPServerTransport } from "@modelcontextprotocol/sdk/server/streamableHttp.js";
import { CallToolRequestSchema, ListToolsRequestSchema } from "@modelcontextprotocol/sdk/types.js";
import { z } from "zod";

const required = ["MOHAI_BRIDGE_BEARER_TOKEN", "GITHUB_TOKEN"];
for (const key of required) {
  if (!process.env[key]) throw new Error(`Missing required environment variable: ${key}`);
}
const secret = Buffer.from(process.env.MOHAI_BRIDGE_BEARER_TOKEN);
if (secret.length < 32) throw new Error("MOHAI_BRIDGE_BEARER_TOKEN must be at least 32 bytes");

const repo = process.env.GITHUB_REPOSITORY ?? "mohieail/MohAI-Next";
const workflow = process.env.GITHUB_WORKFLOW_ID ?? "android-ci.yml";
const branch = process.env.GITHUB_BRANCH ?? "feature/mohai-testing-bridge";
const port = Number(process.env.PORT ?? 8787);
const api = `https://api.github.com/repos/${repo}`;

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
function toolResult(data) {
  return { content: [{ type: "text", text: JSON.stringify(data, null, 2) }] };
}

const server = new Server(
  { name: "mohai-testing-bridge", version: "0.1.0" },
  { capabilities: { tools: {} } }
);
server.setRequestHandler(ListToolsRequestSchema, async () => ({
  tools: [
    {
      name: "mohai_project_status",
      description: "Read the latest commit and CI status for the configured MohAI development branch. Read-only.",
      inputSchema: { type: "object", properties: {}, additionalProperties: false }
    },
    {
      name: "mohai_recent_test_runs",
      description: "Read recent Android CI runs and their status for the configured development branch. Read-only.",
      inputSchema: { type: "object", properties: { limit: { type: "integer", minimum: 1, maximum: 10 } }, additionalProperties: false }
    },
    {
      name: "mohai_request_ci_run",
      description: "Request the repository's allowlisted Android CI workflow on the configured development branch. This does not edit source files or merge pull requests.",
      inputSchema: { type: "object", properties: { confirm: { type: "boolean", const: true } }, required: ["confirm"], additionalProperties: false }
    }
  ]
}));
server.setRequestHandler(CallToolRequestSchema, async request => {
  const name = request.params.name;
  const args = request.params.arguments ?? {};
  try {
    if (name === "mohai_project_status") {
      const [ref, runs] = await Promise.all([
        github(`/branches/${encodeURIComponent(branch)}`),
        github(`/actions/workflows/${encodeURIComponent(workflow)}/runs?branch=${encodeURIComponent(branch)}&per_page=1`)
      ]);
      return toolResult({
        repository: repo, branch, head_sha: ref.commit.sha,
        latest_ci: runs.workflow_runs?.[0] ?? null
      });
    }
    if (name === "mohai_recent_test_runs") {
      const parsed = z.object({ limit: z.number().int().min(1).max(10).default(5) }).parse(args);
      const runs = await github(`/actions/workflows/${encodeURIComponent(workflow)}/runs?branch=${encodeURIComponent(branch)}&per_page=${parsed.limit}`);
      return toolResult(runs.workflow_runs ?? []);
    }
    if (name === "mohai_request_ci_run") {
      const parsed = z.object({ confirm: z.literal(true) }).parse(args);
      await github(`/actions/workflows/${encodeURIComponent(workflow)}/dispatches`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ ref: branch })
      });
      return toolResult({ accepted: true, branch, workflow, note: "CI dispatch requested; query recent runs to verify its result." });
    }
    throw new Error("Tool not found");
  } catch (error) {
    return { isError: true, content: [{ type: "text", text: error.message }] };
  }
});

const http = createServer(async (req, res) => {
  if (req.url !== "/mcp" || req.method !== "POST") {
    res.writeHead(404).end("Not found"); return;
  }
  if (!authorized(req)) {
    res.writeHead(401, { "WWW-Authenticate": "Bearer" }).end("Unauthorized"); return;
  }
  const transport = new StreamableHTTPServerTransport({ sessionIdGenerator: undefined });
  res.on("close", () => { void transport.close(); void server.close(); });
  try {
    await server.connect(transport);
    await transport.handleRequest(req, res);
  } catch {
    if (!res.headersSent) res.writeHead(500).end("MCP request failed");
  }
});
http.listen(port, "0.0.0.0", () => {
  console.log(`MohAI Testing Bridge listening on :${port}/mcp`);
});
