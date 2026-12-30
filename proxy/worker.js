/**
 * QuickNote Gemini Task Extraction Proxy (Cloudflare Worker)
 *
 * Keeps GEMINI_API_KEY strictly server-side (never inside the Android APK).
 * Endpoint: POST /extract-tasks
 * Body:     { "text": "note text in any language" }
 * Response: { "tasks": [ { "text": "...", "due": "..." | null } ] }
 */

const MAX_TEXT_LENGTH = 10000;
const DEFAULT_MODEL = "gemini-3.5-flash-lite";

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "POST, OPTIONS, GET",
  "Access-Control-Allow-Headers": "Content-Type"
};

function jsonResponse(payload, status = 200) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      ...CORS_HEADERS
    }
  });
}

function buildPrompt(noteText) {
  return `You are a careful task extractor for a multilingual personal note app.
Extract only concrete, actionable to-do items from the note below.
Rules:
- Understand English, Hindi (Devanagari & Hinglish), Bengali/Bangla (script & Romanized), Odia, Tamil, Telugu, Marathi, and mixed-language notes.
- Keep each task's "text" in the SAME language/script as it appeared in the note.
- Clean up minor speech-to-text stutters, but do not translate or invent tasks.
- If a task mentions a date/time (like "tomorrow", "kal subah", "5pm", "Monday"), put it in "due"; otherwise set "due" to null.
- If there are NO actionable tasks in the note, return { "tasks": [] }.
- Respond with valid JSON ONLY matching: { "tasks": [ { "text": string, "due": string | null } ] }.

Note:
"""
${noteText}
"""`;
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    if (request.method === "GET" && (url.pathname === "/" || url.pathname === "/health")) {
      return jsonResponse({ ok: true, service: "quicknote-ai-proxy" });
    }

    if (request.method !== "POST" || url.pathname !== "/extract-tasks") {
      return jsonResponse({ error: "Not found. Use POST /extract-tasks." }, 404);
    }

    if (!env.GEMINI_API_KEY) {
      return jsonResponse({ error: "Server missing GEMINI_API_KEY secret." }, 500);
    }

    let body;
    try {
      body = await request.json();
    } catch {
      return jsonResponse({ error: "Invalid JSON body." }, 400);
    }

    const text = typeof body?.text === "string" ? body.text.trim() : "";
    if (!text) {
      return jsonResponse({ tasks: [] });
    }
    if (text.length > MAX_TEXT_LENGTH) {
      return jsonResponse({ error: `Note text too long (max ${MAX_TEXT_LENGTH} chars).` }, 413);
    }

    const model = env.GEMINI_MODEL || DEFAULT_MODEL;
    const geminiUrl =
      `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent` +
      `?key=${encodeURIComponent(env.GEMINI_API_KEY)}`;

    let geminiRes;
    try {
      geminiRes = await fetch(geminiUrl, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          contents: [{ parts: [{ text: buildPrompt(text) }] }],
          generationConfig: {
            temperature: 0.1,
            responseMimeType: "application/json"
          }
        })
      });
    } catch (err) {
      return jsonResponse({ error: "Failed to reach Gemini API." }, 502);
    }

    if (!geminiRes.ok) {
      const errText = await geminiRes.text();
      return jsonResponse(
        { error: "Gemini API error", status: geminiRes.status, detail: errText.slice(0, 300) },
        502
      );
    }

    const geminiJson = await geminiRes.json();
    const rawContent = geminiJson?.candidates?.[0]?.content?.parts?.[0]?.text || "{}";

    let parsed;
    try {
      parsed = JSON.parse(rawContent);
    } catch {
      return jsonResponse({ error: "AI returned unexpected format." }, 502);
    }

    const tasks = Array.isArray(parsed?.tasks)
      ? parsed.tasks
          .filter((item) => item && typeof item.text === "string" && item.text.trim().length > 0)
          .map((item) => ({
            text: item.text.trim().slice(0, 300),
            due: typeof item.due === "string" && item.due.trim().length > 0
              ? item.due.trim().slice(0, 80)
              : null
          }))
      : [];

    return jsonResponse({ tasks });
  }
};
