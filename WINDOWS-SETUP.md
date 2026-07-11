# claudewatch — Windows office-laptop setup

This makes your **office Windows laptop's** Claude account feed the watch tile.
The backend (Cloudflare Worker) is already deployed and shared; you only set up
the capture hook here.

> **Pick ONE machine.** Each Claude account has its own separate limits. Run this
> hook on the laptop you want the watch to reflect — running it on two machines
> makes the tile flip-flop between accounts. If this Windows laptop is your
> monitor, **turn the hook off on the Mac** (delete the `statusLine` block from
> `~/.claude/settings.json` there).

---

## Prerequisites
- Claude Code installed and logged in with a **Pro or Max** account
  (the usage numbers only exist for subscription accounts).
- **Node.js** — check in a terminal: `node -v`. Claude Code needs it, so it's
  almost certainly already there.

---

## Steps

### 1. Copy the script
Create a folder, e.g. `C:\Users\<you>\claudewatch\`, and copy **`statusline.js`**
into it. (Grab it from this repo / from the Mac.)

### 2. Create `config.json`
In that same folder, create a file named **`config.json`**:

```json
{
  "url": "https://claudewatch.dharmassr.workers.dev",
  "token": "<PASTE THE SHARED TOKEN>"
}
```

Use the same shared token that was set on the Worker (the long hex string).

### 3. Wire it into Claude Code
Open **`C:\Users\<you>\.claude\settings.json`** in a text editor and add a
`statusLine` block. **Backslashes must be doubled** in JSON. Merge it with
whatever is already there — for example:

```json
{
  "theme": "dark",
  "statusLine": {
    "type": "command",
    "command": "node C:\\Users\\<you>\\claudewatch\\statusline.js"
  }
}
```

If `settings.json` doesn't exist yet, create it with just the object above.

### 4. Activate
Start a **new** Claude Code session (or restart it) and **send one message**.
After the first response the status bar should read something like:

```
claude 5h 12% · 7d 4% · resets 3:40pm
```

### 5. Verify the push
From any terminal (Windows `curl` works, or the Mac):

```
curl https://claudewatch.dharmassr.workers.dev/usage
```

You should get JSON with your **real** percentages and a fresh `updated_at`.
The watch tile will pick it up on its next refresh (or open the app to force it).

---

## Troubleshooting

| Symptom | Fix |
|---|---|
| Status bar shows `waiting for usage…` | Send a message — `rate_limits` only appears after the first API response. Requires a Pro/Max account. |
| `curl /usage` shows old data | Confirm `config.json` has the right URL + token; confirm the `node ...statusline.js` path in `settings.json` is correct (doubled backslashes). |
| Nothing happens | Run the script by hand to see errors:  `echo {"rate_limits":{"five_hour":{"used_percentage":5}}} | node C:\Users\<you>\claudewatch\statusline.js` |
| `node` not found | Ensure Node is on PATH, or use the full path to `node.exe` in the command. |

---

## What the watch shows
- **Outer orange ring** = current **5-hour session** limit
- **Inner amber ring** = **7-day weekly** limit
- Center: big session `%`, weekly `%`, and an "as of" time.

> Note: Claude only exposes the **session** and **weekly** windows to external
> tools. The per-model "Current week (Fable)" bar you see inside Claude Code is
> **not** available to any third-party app, so the tile shows two rings, not three.
