package com.claudewatch.tile

object Config {
    // Paste your deployed Cloudflare Worker URL here (no trailing slash).
    // e.g. "https://claudewatch.yourname.workers.dev"
    const val WORKER_URL = "https://claudewatch.dharmassr.workers.dev"

    // How often the system should refresh the tile. Tiles are throttled by the
    // OS; ~15 min is a sane floor. Usage only climbs while you're using Claude,
    // so this is plenty.
    const val FRESHNESS_MILLIS = 15L * 60L * 1000L
}
