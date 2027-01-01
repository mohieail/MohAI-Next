# MohAI Testing Bridge (initial secure scaffold)

This service is an MCP server intended to let an authorized ChatGPT connection inspect MohAI CI and request a narrowly scoped Android CI run.

## Current implemented tools
- `mohai_project_status`: read the configured development branch head and latest workflow run.
- `mohai_recent_test_runs`: read recent workflow runs.
- `mohai_request_ci_run`: dispatch only the configured Android CI workflow on the configured development branch. The caller must explicitly pass `confirm: true`.

This first milestone does **not** provide arbitrary shell access, ADB access, camera/microphone access, file mutation, pull-request merge, or access to `main`.

## Security
- Deploy only behind HTTPS.
- Set a unique bearer secret of at least 32 bytes.
- Use a fine-grained GitHub token scoped only to this repository. Grant Actions read/write, Contents read, and Metadata read only.
- Do not put secrets in the Android app, source control, logs, or screenshots.
- Keep the configured branch fixed to `feature/mohai-testing-bridge`.
- Never grant workflow, administration, signing-secret, or organization permissions.
- Rotate the bearer secret and GitHub token if exposed.

## Local run
1. Copy `.env.example` to `.env` and set secrets in the process environment (do not commit `.env`).
2. Run `npm install`, then `npm run check`, then `npm start`.
3. Expose `/mcp` only over HTTPS through a trusted host/reverse proxy.
4. Connect the deployed MCP endpoint in a ChatGPT environment that supports custom MCP connectors.

## Next milestones
1. Add read-only artifact inventory and safe report summaries.
2. Add an opt-in Android device agent with outbound authenticated connection, explicit on-device consent, and screenshot redaction.
3. Add patch proposal/review workflow. Source changes must be presented as a diff and require an explicit approval before a separate branch commit.
4. Add narrowly allowlisted test actions; never expose arbitrary command execution.
5. Add end-to-end tests for auth, branch pinning, workflow dispatch, and denial paths.

A successful CI dispatch is not a successful test. Always inspect the completed run and its artifacts before reporting pass/fail.

## Connection control

The bridge exposes authenticated controls so an authorized owner can pause access at any time:

- `GET /control/status` returns whether the bridge is connected.
- `POST /control/disconnect` immediately blocks new MCP requests with HTTP 503.
- `POST /control/connect` re-enables MCP requests after the owner chooses to reconnect.

All three endpoints require the same HTTPS Bearer token as `/mcp`. Never embed this server token in a publicly distributed Android APK or web client. The current control is runtime in-memory state: a service restart returns to the value of `MOHAI_BRIDGE_ENABLED` (default disabled; set it to `true` only when explicitly enabling the connection). For a durable emergency revocation, disable the deployment or rotate `MOHAI_BRIDGE_BEARER_TOKEN`. The Android settings UI and a secure user-facing pairing/revocation flow are not yet integrated; these endpoints are the server-side foundation, not proof of an in-app toggle.


## Free Render deployment

The repository includes a Render Blueprint at the repository root. To deploy without choosing a paid plan:

1. Sign in to Render and choose **New → Blueprint**.
2. Select the public `mohieail/MohAI-Next` repository and the `feature/mohai-testing-bridge` branch.
3. Review the service and keep the instance plan set to **Free**. Do not upgrade it.
4. In the service environment settings, add `GITHUB_TOKEN` as a secret environment variable. Use a fine-grained token limited to this repository with Actions read/write, Contents read, and Metadata read only.
5. Keep `MOHAI_BRIDGE_ENABLED=false` initially. Render generates the bearer secret automatically from the Blueprint; copy it only into a secure password manager and never into chat, source control, or the Android app.
6. Deploy and verify the public `/health` endpoint returns `{"status":"ok"}`. The MCP endpoint is `https://YOUR-SERVICE.onrender.com/mcp`.

Render's free web service may sleep after inactivity and take time to wake. Free-tier availability and limits are controlled by Render and can change. Do not select a paid instance or add paid services. The service remains disconnected until the owner explicitly enables it through the authenticated control endpoint. Deployment alone does not connect ChatGPT; a supported custom MCP connector must still be configured.


## OpenAI API gateway (disabled by default)

The bridge now includes a server-side OpenAI Responses API route for a future MohAI chat integration:

- `GET /ai/status` reports safe configuration state without exposing secrets.
- `POST /ai/openai/chat` requires a valid paired-device token, an explicit per-request `consent: true`, and a short text-only conversation.
- The route is hard-disabled unless `MOHAI_OPENAI_API_ENABLED=true`, `OPENAI_API_KEY`, and `OPENAI_MODEL` are all configured on Render.
- The default is disabled. No OpenAI API key has been added to Render, and no paid API request can be made in the current configuration.
- The route uses the Responses API with `store: false`, limits requests to 10 per paired device per UTC day in process memory (the counter resets if the service restarts), limits the message count and total input size, and never silently falls back to another provider. This is a preliminary abuse guard, not a durable billing cap.
- This is a backend milestone only. The Android chat UI is not yet wired to this endpoint. Pairing and an authenticated user-facing chat integration must be verified before enabling it.

Do not set `MOHAI_OPENAI_API_ENABLED=true` or add an OpenAI key until the owner explicitly approves paid API use and reviews the intended model and usage limits. API billing is separate from a ChatGPT subscription.
