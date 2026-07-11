# claudewatch

See your Claude (Pro/Max) usage on a Galaxy Watch 6 Classic tile.

## How it works

Claude Code pipes rate-limit data into its `statusLine` hook on every tick
(Pro/Max only). We capture that, relay it through a tiny Cloudflare Worker, and
render it on a Wear OS tile.

```
Claude Code (Mac) ──statusLine hook──▶ Cloudflare Worker (KV) ──GET──▶ Wear OS tile
```

**Data source caveat:** the percentage only refreshes while Claude Code is
actively running. Between sessions the watch shows the last-known value. Pure
web-chat usage is reflected only the next time Claude Code makes a call (the
5-hour / 7-day windows are subscription-wide and shared, but they're *reported*
to us only via Claude Code ticks).

---

## Setup

### 1. Deploy the Worker (the relay)

```bash
cd worker
npm install -g wrangler        # if you don't have it
wrangler login

# create the KV store, then paste the printed id into wrangler.toml
wrangler kv namespace create USAGE

# set the shared secret (any long random string; reuse it in config.json)
wrangler secret put SHARED_TOKEN

wrangler deploy
```

Note the deployed URL, e.g. `https://claudewatch.<subdomain>.workers.dev`.

Quick check:
```bash
curl https://claudewatch.<subdomain>.workers.dev/        # {"ok":true,...}
```

### 2. Wire up the statusLine hook (the capture)

Copy `config.example.json` to `config.json` and fill in your Worker URL + the
same token you set as `SHARED_TOKEN`.

Then add to `~/.claude/settings.json`:

```json
{
  "statusLine": {
    "type": "command",
    "command": "node /Users/srujan/Documents/personal/claudewatch/statusline.js"
  }
}
```

> **Windows (office laptop):** same script, different paths. Settings live at
> `C:\Users\<you>\.claude\settings.json`, and backslashes must be escaped:
> ```json
> { "statusLine": { "type": "command",
>     "command": "node C:\\Users\\<you>\\claudewatch\\statusline.js" } }
> ```
> Copy `statusline.js` + a `config.json` (same Worker URL + token) to the machine.
>
> **Multiple Claude accounts:** each account has its own separate limits. Install
> the hook on **only one machine** (the one you monitor) so the Worker holds a
> single account's numbers and the tile never flip-flops. Multi-account support
> (per-account keys, both shown on the tile) is a later extension.

Start a Claude Code session and send one message. After the first response your
status bar should read something like:

```
claude 5h 12% · 7d 4% · resets 3:40pm
```

…and the Worker now has data:
```bash
curl https://claudewatch.<subdomain>.workers.dev/usage
# {"five_hour_pct":12,"seven_day_pct":4,"five_hour_resets_at":...,"updated_at":...}
```

**If you see that JSON, the whole data pipeline works** — the watch app is then
just a UI on top of this `/usage` endpoint.

### 3. The Wear OS tile (`wear-tile/`)

A Kotlin / Jetpack Tiles project that fetches `/usage` and draws a ring with the
5-hour %, the 7-day %, and an honest "as of Xm ago" label.

1. Open the `wear-tile/` folder in **Android Studio** and let Gradle sync.
2. Set your Worker URL in `app/.../Config.kt` (`WORKER_URL`).
3. Pair/connect your Galaxy Watch 6 (Developer options → ADB/Wi-Fi debugging) or
   spin up a Wear OS emulator.
4. Run the app once to install it (the launcher screen just confirms the fetch
   works), then on the watch: long-press the watch face → **Tiles / Edit** →
   add **Claude Usage**.

Freshness: the OS refreshes the tile roughly every 15 min (see `Config.kt`).
Usage only climbs while you're using Claude, so a value captured during your last
session is still accurate while you're away — the "as of" label keeps it honest.

> **Build note:** the ProtoLayout/Tiles APIs shift slightly between library
> versions. If Gradle sync flags a signature (e.g. `deviceConfiguration` vs
> `deviceParameters`, or a `Text.Builder` overload), it's a one-line fix — the
> pinned versions in `app/build.gradle.kts` are a known-good starting point.

**Blind spot (by design, no-risk tradeoff):** claude.ai / phone-app usage while
the monitored laptop is off isn't reflected until your next Claude Code session.
Eliminating that would require the OAuth route, which risks your subscription.

## Files

- `statusline.js` — Claude Code statusLine hook; prints usage + pushes to Worker.
- `config.example.json` — copy to `config.json` (gitignored) with your URL/token.
- `worker/` — the Cloudflare Worker relay (`/update`, `/usage`).
- `wear-tile/` — Android Studio project for the Galaxy Watch 6 tile.
