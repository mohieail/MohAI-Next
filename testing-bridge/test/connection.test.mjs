import { spawn } from "node:child_process";
import { once } from "node:events";
import { createServer } from "node:net";
import test from "node:test";
import assert from "node:assert/strict";

async function freePort() {
  const server = createServer();
  server.listen(0, "127.0.0.1");
  await once(server, "listening");
  const { port } = server.address();
  await new Promise(resolve => server.close(resolve));
  return port;
}

test("bridge requires authorization and supports immediate disconnect/reconnect", async t => {
  const port = await freePort();
  const token = "mohai-bridge-test-secret-with-at-least-32-bytes";
  const child = spawn(process.execPath, ["src/server.mjs"], {
    cwd: new URL("..", import.meta.url),
    env: {
      ...process.env,
      PORT: String(port),
      MOHAI_BRIDGE_BEARER_TOKEN: token,
      GITHUB_TOKEN: "test-token",
      MOHAI_BRIDGE_ENABLED: "false"
    },
    stdio: ["ignore", "pipe", "pipe"]
  });
  let logs = "";
  child.stdout.on("data", chunk => { logs += chunk.toString(); });
  child.stderr.on("data", chunk => { logs += chunk.toString(); });
  t.after(() => { child.kill("SIGTERM"); });

  const base = `http://127.0.0.1:${port}`;
  const headers = { Authorization: `Bearer ${token}` };
  let ready = false;
  for (let i = 0; i < 60; i++) {
    if (child.exitCode !== null) assert.fail(`Bridge exited early: ${logs}`);
    try {
      const response = await fetch(`${base}/control/status`, { headers });
      if (response.ok) { ready = true; break; }
    } catch {}
    await new Promise(resolve => setTimeout(resolve, 100));
  }
  assert.equal(ready, true, `Bridge did not start: ${logs}`);

  const health = await fetch(`${base}/health`);
  assert.equal(health.status, 200);
  assert.deepEqual(await health.json(), { status: "ok" });

  const unauthorized = await fetch(`${base}/control/status`);
  assert.equal(unauthorized.status, 401);

  const status = async () => (await (await fetch(`${base}/control/status`, { headers })).json()).connected;
  assert.equal(await status(), false);

  const blocked = await fetch(`${base}/mcp`, { method: "POST", headers: { ...headers, "Content-Type": "application/json" }, body: "{}" });
  assert.equal(blocked.status, 503);

  const connected = await fetch(`${base}/control/connect`, { method: "POST", headers });
  assert.equal(connected.status, 200);
  assert.equal(await status(), true);

  const disconnected = await fetch(`${base}/control/disconnect`, { method: "POST", headers });
  assert.equal(disconnected.status, 200);
  assert.equal(await status(), false);

  const blockedAgain = await fetch(`${base}/mcp`, { method: "POST", headers: { ...headers, "Content-Type": "application/json" }, body: "{}" });
  assert.equal(blockedAgain.status, 503);
});
