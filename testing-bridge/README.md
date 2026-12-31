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
