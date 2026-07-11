package com.claudewatch.tile

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Snapshot of usage as shown on the tile. */
data class Usage(
    val fiveHourPct: Int,
    val sevenDayPct: Int,
    val fiveHourResetsAt: Long?,   // unix seconds
    val updatedAt: Long,           // unix seconds — when the Mac/PC last pushed
) {
    /** Minutes since the number was last captured, for the "as of" label. */
    fun ageMinutes(nowSeconds: Long): Long = ((nowSeconds - updatedAt) / 60).coerceAtLeast(0)
}

object UsageRepository {

    /** Fetch /usage from the Worker. Returns null on any failure. */
    suspend fun fetch(): Usage? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(Config.WORKER_URL.trimEnd('/') + "/usage")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
            }
            if (conn.responseCode != 200) return@withContext null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val j = JSONObject(body)
            Usage(
                fiveHourPct = j.optInt("five_hour_pct", 0),
                sevenDayPct = j.optInt("seven_day_pct", 0),
                fiveHourResetsAt = j.optLongOrNull("five_hour_resets_at"),
                updatedAt = j.optLong("updated_at", 0L),
            )
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun JSONObject.optLongOrNull(key: String): Long? =
        if (isNull(key) || !has(key)) null else optLong(key)
}
