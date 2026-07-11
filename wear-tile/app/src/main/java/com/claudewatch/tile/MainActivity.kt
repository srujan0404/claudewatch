package com.claudewatch.tile

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Minimal launcher. Not the product — the tile is. This just gives Android
 * Studio something to run and lets you confirm the /usage fetch works before
 * fiddling with the tile carousel.
 */
class MainActivity : Activity() {

    private val scope = CoroutineScope(Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tv = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 14f
            setPadding(24, 24, 24, 24)
            text = "Checking usage…"
        }
        setContentView(tv)

        scope.launch {
            val u = UsageRepository.fetch()
            if (u != null) UsageStore.save(this@MainActivity, u)  // warm the tile cache
            tv.text = if (u == null) {
                "No data yet.\nDeploy the Worker + run the\nstatusLine hook once.\n\nThen add the tile from your\nwatch tile carousel."
            } else {
                "5h: ${u.fiveHourPct}%   7d: ${u.sevenDayPct}%\n\nAdd the tile from your\nwatch tile carousel."
            }
        }
    }
}
