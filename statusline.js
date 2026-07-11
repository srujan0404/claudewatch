#!/usr/bin/env node
/*
 * claudewatch statusLine hook
 * ---------------------------
 * Claude Code pipes a JSON blob to this script's stdin on every status-line
 * tick. For Pro/Max subscribers that blob contains `rate_limits`, which is the
 * subscription-wide usage we want on the watch.
 *
 * This script does two things:
 *   1. Prints a status line to stdout (so your Claude Code status bar still works).
 *   2. Throttled: POSTs the latest usage percentages to your Cloudflare Worker,
 *      which the watch tile later reads.
 *
 * Wire it up in ~/.claude/settings.json:
 *   {
 *     "statusLine": {
 *       "type": "command",
 *       "command": "node /Users/srujan/Documents/personal/claudewatch/statusline.js"
 *     }
 *   }
 *
 * Config: create config.json next to this file (see config.example.json).
 */

const fs = require("fs");
const os = require("os");
const path = require("path");

const SCRIPT_DIR = __dirname;
const THROTTLE_MS = 20_000; // don't POST more than once per 20s
const POST_TIMEOUT_MS = 4000;

function readConfig() {
  // Env vars win; fall back to config.json next to the script.
  let cfg = {};
  try {
    cfg = JSON.parse(fs.readFileSync(path.join(SCRIPT_DIR, "config.json"), "utf8"));
  } catch {
    /* no config file — env vars may still be set */
  }
  return {
    url: process.env.CLAUDEWATCH_URL || cfg.url,
    token: process.env.CLAUDEWATCH_TOKEN || cfg.token,
  };
}

function readStdin() {
  try {
    return fs.readFileSync(0, "utf8"); // fd 0 = stdin
  } catch {
    return "";
  }
}

function pct(v) {
  return typeof v === "number" && isFinite(v) ? Math.round(v) : null;
}

// Format a Unix-epoch-seconds reset time as a short local clock, e.g. "3:40pm".
function shortTime(epochSeconds) {
  if (!epochSeconds) return "";
  const d = new Date(epochSeconds * 1000);
  let h = d.getHours();
  const m = d.getMinutes().toString().padStart(2, "0");
  const ampm = h >= 12 ? "pm" : "am";
  h = h % 12 || 12;
  return `${h}:${m}${ampm}`;
}

function shouldPost() {
  const stamp = path.join(os.tmpdir(), "claudewatch_last_post");
  try {
    const age = Date.now() - fs.statSync(stamp).mtimeMs;
    if (age < THROTTLE_MS) return false;
  } catch {
    /* no stamp yet — fine, we'll post */
  }
  try {
    fs.writeFileSync(stamp, String(Date.now()));
  } catch {
    /* ignore */
  }
  return true;
}

async function post(cfg, payload) {
  if (!cfg.url || !cfg.token) return;
  const ctrl = new AbortController();
  const t = setTimeout(() => ctrl.abort(), POST_TIMEOUT_MS);
  try {
    await fetch(cfg.url.replace(/\/$/, "") + "/update", {
      method: "POST",
      headers: {
        "content-type": "application/json",
        authorization: `Bearer ${cfg.token}`,
      },
      body: JSON.stringify(payload),
      signal: ctrl.signal,
    });
  } catch {
    /* network hiccup — silently ignore, we'll try again next tick */
  } finally {
    clearTimeout(t);
  }
}

async function main() {
  const cfg = readConfig();

  let data = {};
  try {
    data = JSON.parse(readStdin() || "{}");
  } catch {
    data = {};
  }

  const rl = data.rate_limits || {};
  const five = rl.five_hour || {};
  const seven = rl.seven_day || {};

  const fivePct = pct(five.used_percentage);
  const sevenPct = pct(seven.used_percentage);

  // 1) Status line for Claude Code itself (bonus: shows usage right in your bar).
  if (fivePct === null) {
    // rate_limits only appears after the first API response of a session.
    process.stdout.write("claudewatch · waiting for usage…");
  } else {
    process.stdout.write(
      `claude 5h ${fivePct}% · 7d ${sevenPct ?? "?"}% · resets ${shortTime(five.resets_at)}`
    );
  }

  // 2) Push to the Worker (throttled), only when we actually have numbers.
  if (fivePct !== null && shouldPost()) {
    await post(cfg, {
      five_hour_pct: fivePct,
      seven_day_pct: sevenPct,
      five_hour_resets_at: five.resets_at ?? null,
      seven_day_resets_at: seven.resets_at ?? null,
      updated_at: Math.floor(Date.now() / 1000),
    });
  }
}

main();
