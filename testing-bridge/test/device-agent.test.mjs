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

test("device pairing rejects invalid codes and never accepts unauthenticated heartbeats", async t => {
  const port = await freePort();
  const token = "mohai-bridge-test-secret-with-at-least-32-bytes";
  const child = spawn(process.execPath, ["src/server.mjs"], {
    cwd: new URL("..", import.meta.url),
    env: { ...process.env, PORT: String(port), MOHAI_BRIDGE_BEARER_TOKEN: token,
      GITHUB_TOKEN: "test-token", MOHAI_BRIDGE_ENABLED: "false" },
    stdio: ["ignore", "pipe", "pipe"]
  });
  let logs = "";
  child.stdout.on("data", chunk => { logs += chunk.toString(); });
  child.stderr.on("data", chunk => { logs += chunk.toString(); });
  t.after(() => child.kill("SIGTERM"));

  const base = `http://127.0.0.1:${port}`;
  let ready = false;
  for (let i = 0; i < 60; i++) {
    if (child.exitCode !== null) assert.fail(`Bridge exited early: ${logs}`);
    try {
      const response = await fetch(`${base}/health`);
      if (response.ok) { ready = true; break; }
    } catch {}
    await new Promise(resolve => setTimeout(resolve, 100));
  }
  assert.equal(ready, true, `Bridge did not start: ${logs}`);

  const malformed = await fetch(`${base}/device/pair`, {
    method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ code: "bad" })
  });
  assert.equal(malformed.status, 400);

  const unknown = await fetch(`${base}/device/pair`, {
    method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ code: "A1B2C3D4" })
  });
  assert.equal(unknown.status, 401);

  const heartbeat = await fetch(`${base}/device/heartbeat`, {
    method: "POST", headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ app_version: "0.3.0", android_version: "17", screen: "home", overlay_running: false })
  });
  assert.equal(heartbeat.status, 401);

  const status = await fetch(`${base}/device/status`);
  assert.equal(status.status, 401);
});
