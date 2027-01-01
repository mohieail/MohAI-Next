import { z } from "zod";

const dailyRequests = new Map();
const MAX_REQUESTS_PER_DEVICE_PER_DAY = 10;
const MAX_MESSAGES = 24;
const MAX_TOTAL_CHARS = 12_000;
const MAX_MESSAGE_CHARS = 8_000;

const schema = z.object({
  consent: z.literal(true),
  messages: z.array(z.object({
    role: z.enum(["user", "assistant"]),
    content: z.string().min(1).max(MAX_MESSAGE_CHARS)
  }).strict()).min(1).max(MAX_MESSAGES)
}).strict();

function sendJson(res, status, body) {
  res.writeHead(status, {
    "Content-Type": "application/json",
    "Cache-Control": "no-store",
    "Pragma": "no-cache"
  }).end(JSON.stringify(body));
  return true;
}

async function readBody(req) {
  let raw = "";
  for await (const chunk of req) {
    raw += chunk;
    if (raw.length > 64_000) throw new Error("Request too large");
  }
  return JSON.parse(raw);
}

function extractOutputText(response) {
  if (typeof response.output_text === "string" && response.output_text.trim()) {
    return response.output_text.trim();
  }
  const chunks = [];
  for (const item of response.output ?? []) {
    if (item.type !== "message") continue;
    for (const part of item.content ?? []) {
      if (part.type === "output_text" && typeof part.text === "string") chunks.push(part.text);
    }
  }
  return chunks.join("\n").trim();
}

export async function handleOpenAiRoute(req, res, { deviceFor }) {
  const pathname = new URL(req.url ?? "/", "http://localhost").pathname;
  if (pathname === "/ai/status" && req.method === "GET") {
    return sendJson(res, 200, {
      provider: "openai",
      enabled: process.env.MOHAI_OPENAI_API_ENABLED === "true" && Boolean(process.env.OPENAI_API_KEY) && Boolean(process.env.OPENAI_MODEL),
      paid_requests_enabled: process.env.MOHAI_OPENAI_API_ENABLED === "true" && Boolean(process.env.OPENAI_API_KEY) && Boolean(process.env.OPENAI_MODEL),
      requires_device_pairing: true,
      requires_per_request_consent: true
    });
  }
  if (pathname !== "/ai/openai/chat") return false;
  if (req.method !== "POST") {
    sendJson(res, 405, { error: "Method not allowed" });
    return true;
  }

  // Two independent server-side switches are required. No API key or paid
  // request is used while disabled, regardless of client-supplied values.
  if (process.env.MOHAI_OPENAI_API_ENABLED !== "true" || !process.env.OPENAI_API_KEY || !process.env.OPENAI_MODEL) {
    sendJson(res, 503, { error: "OpenAI API is disabled. No paid request was made." });
    return true;
  }

  const active = deviceFor(req);
  if (!active) {
    sendJson(res, 401, { error: "A valid paired MohAI device session is required." });
    return true;
  }

  let parsed;
  try {
    parsed = schema.safeParse(await readBody(req));
  } catch {
    sendJson(res, 400, { error: "Invalid or oversized JSON request." });
    return true;
  }
  if (!parsed.success) {
    sendJson(res, 400, { error: "Invalid request. Explicit per-request consent is required." });
    return true;
  }
  const totalChars = parsed.data.messages.reduce((sum, message) => sum + message.content.length, 0);
  if (totalChars > MAX_TOTAL_CHARS) {
    sendJson(res, 413, { error: "Conversation context is too large." });
    return true;
  }

  const day = new Date().toISOString().slice(0, 10);
  const quotaKey = active.id + ":" + day;
  const used = dailyRequests.get(quotaKey) ?? 0;
  if (used >= MAX_REQUESTS_PER_DEVICE_PER_DAY) {
    sendJson(res, 429, { error: "Daily MohAI OpenAI request limit reached. No fallback provider will be used." });
    return true;
  }
  dailyRequests.set(quotaKey, used + 1);

  try {
    const upstream = await fetch("https://api.openai.com/v1/responses", {
      method: "POST",
      headers: {
        "Authorization": `Bearer ${process.env.OPENAI_API_KEY}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        model: process.env.OPENAI_MODEL,
        store: false,
        input: parsed.data.messages.map(message => ({
          role: message.role,
          content: [{ type: "input_text", text: message.content }]
        }))
      }),
      signal: AbortSignal.timeout(45_000)
    });
    const payload = await upstream.json().catch(() => ({}));
    if (!upstream.ok) {
      // Do not return provider internals or credentials to the app.
      sendJson(res, upstream.status === 429 ? 429 : 502, {
        error: upstream.status === 429
          ? "OpenAI quota or rate limit reached. No alternate or paid model will be selected."
          : "OpenAI request failed. No alternate provider will be selected."
      });
      return true;
    }
    const answer = extractOutputText(payload);
    if (!answer) {
      sendJson(res, 502, { error: "OpenAI returned no readable text." });
      return true;
    }
    sendJson(res, 200, { answer, provider: "openai", model: process.env.OPENAI_MODEL });
  } catch {
    sendJson(res, 502, { error: "OpenAI connection failed. No alternate provider will be selected." });
  }
  return true;
}
