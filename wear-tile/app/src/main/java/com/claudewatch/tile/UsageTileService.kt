package com.claudewatch.tile

import android.content.Context
import android.os.SystemClock
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders.Box
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.LayoutElementBuilders.Spacer
import androidx.wear.protolayout.ModifiersBuilders.Background
import androidx.wear.protolayout.ModifiersBuilders.Modifiers
import androidx.wear.protolayout.ResourceBuilders.Resources
import androidx.wear.protolayout.TimelineBuilders.Timeline
import androidx.wear.protolayout.material.CircularProgressIndicator
import androidx.wear.protolayout.material.ProgressIndicatorColors
import androidx.wear.protolayout.material.Text
import androidx.wear.protolayout.material.Typography
import androidx.wear.tiles.RequestBuilders.ResourcesRequest
import androidx.wear.tiles.RequestBuilders.TileRequest
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

private const val RESOURCES_VERSION = "1"
private const val REFRESH_THROTTLE_MS = 60_000L

// Pure-black Claude activity-ring palette
private val BG = 0xFF000000.toInt()        // pure black (best for OLED)
private val SESSION = 0xFFFF6A3D.toInt()   // outer ring — current 5h session (vivid orange)
private val WEEK = 0xFFFFB25A.toInt()      // inner ring — 7d weekly (light/amber orange)
private val TRACK = 0xFF241E19.toInt()     // faint unfilled track
private val MUTED = 0xFF8F887C.toInt()     // secondary text

private const val OUTER_FRAC = 0.96f
private const val INNER_FRAC = 0.68f
private const val STROKE_DP = 13f

class UsageTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val refreshing = AtomicBoolean(false)

    @Volatile
    private var lastFetchElapsed = 0L

    override fun onTileRequest(requestParams: TileRequest): ListenableFuture<Tile> {
        // Render INSTANTLY from cache — never block on network in a tile service.
        val device = requestParams.deviceConfiguration
        val cached = UsageStore.load(this)
        maybeRefresh()
        return CallbackToFutureAdapter.getFuture { completer ->
            completer.set(
                Tile.Builder()
                    .setResourcesVersion(RESOURCES_VERSION)
                    .setFreshnessIntervalMillis(Config.FRESHNESS_MILLIS)
                    .setTileTimeline(
                        Timeline.fromLayoutElement(layout(this, device, cached))
                    )
                    .build()
            )
            "tile"
        }
    }

    override fun onTileResourcesRequest(
        requestParams: ResourcesRequest
    ): ListenableFuture<Resources> =
        CallbackToFutureAdapter.getFuture { completer ->
            completer.set(Resources.Builder().setVersion(RESOURCES_VERSION).build())
            "resources"
        }

    private fun maybeRefresh() {
        val now = SystemClock.elapsedRealtime()
        if (lastFetchElapsed != 0L && now - lastFetchElapsed < REFRESH_THROTTLE_MS) return
        if (!refreshing.compareAndSet(false, true)) return
        lastFetchElapsed = now
        scope.launch {
            try {
                val u = UsageRepository.fetch()
                if (u != null) {
                    UsageStore.save(this@UsageTileService, u)
                    getUpdater(this@UsageTileService).requestUpdate(UsageTileService::class.java)
                }
            } catch (_: Throwable) {
            } finally {
                refreshing.set(false)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun ring(prog: Float, color: Int, sizeDp: Float): Box =
        Box.Builder()
            .setWidth(dp(sizeDp))
            .setHeight(dp(sizeDp))
            .addContent(
                CircularProgressIndicator.Builder()
                    .setProgress(prog.coerceIn(0f, 1f))
                    .setStrokeWidth(dp(STROKE_DP))
                    .setCircularProgressIndicatorColors(
                        ProgressIndicatorColors(argb(color), argb(TRACK))
                    )
                    .build()
            )
            .build()

    private fun layout(context: Context, device: DeviceParameters, usage: Usage?): LayoutElement {
        val w = device.screenWidthDp
        val five = usage?.fiveHourPct ?: 0
        val seven = usage?.sevenDayPct ?: 0

        val heroText = if (usage != null) "$five%" else "—"
        val weekText = if (usage != null) "$seven% week" else "loading…"
        val ageText = usage?.let { ageLabel(it.ageMinutes(System.currentTimeMillis() / 1000)) } ?: ""

        val centerBuilder = Column.Builder()
            .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)
            .addContent(
                Text.Builder(context, heroText)                 // big session number
                    .setTypography(Typography.TYPOGRAPHY_DISPLAY2)
                    .setColor(argb(SESSION))
                    .build()
            )
            .addContent(
                Text.Builder(context, "5h session")             // label for the hero
                    .setTypography(Typography.TYPOGRAPHY_CAPTION2)
                    .setColor(argb(MUTED))
                    .build()
            )
            .addContent(Spacer.Builder().setHeight(dp(6f)).build())
            .addContent(
                Text.Builder(context, weekText)                 // weekly, in the inner-ring color
                    .setTypography(Typography.TYPOGRAPHY_TITLE3)
                    .setColor(argb(WEEK))
                    .build()
            )

        if (ageText.isNotEmpty()) {
            centerBuilder.addContent(
                Text.Builder(context, ageText)
                    .setTypography(Typography.TYPOGRAPHY_CAPTION2)
                    .setColor(argb(MUTED))
                    .build()
            )
        }

        return Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(
                Modifiers.Builder()
                    .setBackground(Background.Builder().setColor(argb(BG)).build())
                    .build()
            )
            .addContent(ring(five / 100f, SESSION, w * OUTER_FRAC))  // outer = current session (5h)
            .addContent(ring(seven / 100f, WEEK, w * INNER_FRAC))    // inner = weekly (7d)
            .addContent(centerBuilder.build())
            .build()
    }

    private fun ageLabel(minutes: Long): String = when {
        minutes < 1 -> "now"
        minutes < 60 -> "${minutes}m ago"
        else -> "${minutes / 60}h ago"
    }
}
