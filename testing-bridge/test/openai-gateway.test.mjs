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

test("OpenAI gateway reports disabled and rejects chat without making a paid request", async t => {
  const port = await freePort();
  const child = spawn(process.execPath, ["src/server.mjs"], {
    cwd: new URL("..", import.meta.url),
    env: {
      ...process.env,
      PORT: String(port),
      MOHAI_BRIDGE_BEARER_TOKEN: "mohai-bridge-test-secret-with-at-least-32-bytes",
      GITHUB_TOKEN: "test-token",
      MOHAI_BRIDGE_ENABLED: "false",
      MOHAI_OPENAI_API_ENABLED: "false",
      OPENAI_API_KEY: "",
      OPENAI_MODEL: ""
    },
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

  const status = await fetch(`${base}/ai/status`);
  assert.equal(status.status, 200);
  const statusBody = await status.json();
  assert.equal(statusBody.enabled, false);
  assert.equal(statusBody.paid_requests_enabled, false);

  const chat = await fetch(`${base}/ai/openai/chat`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      consent: true,
      messages: [{ role: "user", content: "Hello" }]
    })
  });
  assert.equal(chat.status, 503);
  assert.match((await chat.json()).error, /disabled/i);
});
