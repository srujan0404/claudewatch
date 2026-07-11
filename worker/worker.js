/*
 * claudewatch Cloudflare Worker
 * -----------------------------
 * A tiny relay between your Mac (which pushes usage) and your watch (which reads it).
 *
 *   POST /update   -> store latest usage. Requires: Authorization: Bearer <SHARED_TOKEN>
 *   GET  /usage    -> return latest usage as JSON (public; only percentages + reset times)
 *   GET  /         -> health check
 *
 * State is kept in a KV namespace bound as `USAGE` (single key: "latest").
 * The shared token is a secret bound as `SHARED_TOKEN`.
 *
 * Deploy: see ../README.md
 */

const KEY = "latest";

const CORS = {
  "access-control-allow-origin": "*",
  "access-control-allow-methods": "GET, POST, OPTIONS",
  "access-control-allow-headers": "authorization, content-type",
};

function json(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json", ...CORS },
  });
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS });
    }

    // Health check
    if (request.method === "GET" && url.pathname === "/") {
      return json({ ok: true, service: "claudewatch" });
    }

    // Watch reads this
    if (request.method === "GET" && url.pathname === "/usage") {
      const stored = await env.USAGE.get(KEY);
      if (!stored) return json({ error: "no data yet" }, 404);
      return new Response(stored, {
        headers: { "content-type": "application/json", ...CORS },
      });
    }

    // Mac pushes this
    if (request.method === "POST" && url.pathname === "/update") {
      const auth = request.headers.get("authorization") || "";
      const token = auth.replace(/^Bearer\s+/i, "");
      if (!env.SHARED_TOKEN || token !== env.SHARED_TOKEN) {
        return json({ error: "unauthorized" }, 401);
      }

      let body;
      try {
        body = await request.json();
      } catch {
        return json({ error: "bad json" }, 400);
      }

      // Whitelist + coerce so we never store junk.
      const clamp = (v) =>
        typeof v === "number" && isFinite(v) ? Math.max(0, Math.min(100, Math.round(v))) : null;
      const epoch = (v) => (typeof v === "number" && isFinite(v) ? Math.round(v) : null);

      const record = {
        five_hour_pct: clamp(body.five_hour_pct),
        seven_day_pct: clamp(body.seven_day_pct),
        five_hour_resets_at: epoch(body.five_hour_resets_at),
        seven_day_resets_at: epoch(body.seven_day_resets_at),
        updated_at: epoch(body.updated_at) ?? Math.floor(Date.now() / 1000),
      };

      await env.USAGE.put(KEY, JSON.stringify(record));
      return json({ ok: true, stored: record });
    }

    return json({ error: "not found" }, 404);
  },
};
