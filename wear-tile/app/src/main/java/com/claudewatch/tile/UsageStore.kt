package com.claudewatch.tile

import android.content.Context

/** Tiny SharedPreferences cache so the tile can render instantly (no network in the render path). */
object UsageStore {
    private const val PREFS = "claudewatch"

    fun save(ctx: Context, u: Usage) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("has", true)
            .putInt("five", u.fiveHourPct)
            .putInt("seven", u.sevenDayPct)
            .putLong("fiveReset", u.fiveHourResetsAt ?: -1L)
            .putLong("updated", u.updatedAt)
            .apply()
    }

    fun load(ctx: Context): Usage? {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!p.getBoolean("has", false)) return null
        val fr = p.getLong("fiveReset", -1L)
        return Usage(
            fiveHourPct = p.getInt("five", 0),
            sevenDayPct = p.getInt("seven", 0),
            fiveHourResetsAt = if (fr < 0) null else fr,
            updatedAt = p.getLong("updated", 0L),
        )
    }
}
