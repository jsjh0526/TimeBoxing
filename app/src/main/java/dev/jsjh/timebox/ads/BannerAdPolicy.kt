package dev.jsjh.timebox.ads

import dev.jsjh.timebox.BuildConfig
import dev.jsjh.timebox.analytics.TimeBoxAnalytics
import dev.jsjh.timebox.feature.root.AppTab

internal enum class BannerAdSlot(
    val adUnitId: String,
    val placement: String,
    val topBufferDp: Int = 0
) {
    TODO(BuildConfig.ADMOB_TODO_BANNER_AD_UNIT_ID, TimeBoxAnalytics.PLACEMENT_TODO_BANNER),
    TIMETABLE(BuildConfig.ADMOB_TIMETABLE_BANNER_AD_UNIT_ID, TimeBoxAnalytics.PLACEMENT_TIMETABLE_BANNER, topBufferDp = 12),
    STATS(BuildConfig.ADMOB_STATS_BANNER_AD_UNIT_ID, TimeBoxAnalytics.PLACEMENT_STATS_BANNER),
    SETTINGS(BuildConfig.ADMOB_SETTINGS_BANNER_AD_UNIT_ID, TimeBoxAnalytics.PLACEMENT_SETTINGS_BANNER);

    val bottomGapDp: Int get() = 6

    companion object {
        fun from(tab: AppTab): BannerAdSlot? = when (tab) {
            AppTab.HOME -> null
            AppTab.TODO -> TODO
            AppTab.TIMETABLE -> TIMETABLE
            AppTab.STATS -> STATS
            AppTab.SETTINGS -> SETTINGS
        }
    }
}

internal fun eligibleBannerSlot(
    tab: AppTab,
    adsBlocked: Boolean,
    canRequestAds: Boolean,
    tutorialActive: Boolean,
    unitId: (BannerAdSlot) -> String = BannerAdSlot::adUnitId
): BannerAdSlot? = BannerAdSlot.from(tab)?.takeIf {
    !adsBlocked && canRequestAds && !tutorialActive && unitId(it).isNotBlank()
}

internal data class BannerViewport(val widthDp: Int, val orientation: Int, val heightDp: Int, val density: Float) {
    // Do not request a 320 dp creative in a split-screen pane too narrow to fit it.
    val fitsBanner: Boolean get() = widthDp >= 320
}

internal class BannerAdPool<T : Any>(
    private val pause: (T) -> Unit,
    private val resume: (T) -> Unit,
    private val destroy: (T) -> Unit
) {
    private class Entry<T>(val view: T, var requested: Boolean = false)

    private val entries = mutableMapOf<BannerAdSlot, Entry<T>>()
    private var viewport: BannerViewport? = null
    private var active: BannerAdSlot? = null

    fun update(
        size: BannerViewport,
        slot: BannerAdSlot?,
        adsAllowed: Boolean,
        foreground: Boolean,
        create: (BannerAdSlot) -> T
    ): T? {
        if (!adsAllowed || viewport != size) clear()
        if (!adsAllowed) return null
        viewport = size
        val target = slot.takeIf { foreground && size.fitsBanner }
        if (active != target) {
            pauseActive()
            if (target != null) {
                val cached = entries[target]
                if (cached != null) resume(cached.view)
                else entries[target] = Entry(create(target))
                active = target
            }
        }
        return active?.let { entries.getValue(it).view }
    }

    fun loadIfNeeded(slot: BannerAdSlot, view: T, load: (T) -> Unit) {
        val entry = entries[slot] ?: return
        if (active == slot && entry.view === view && !entry.requested) {
            entry.requested = true
            load(view)
        }
    }

    fun pauseActive() {
        // All other cached slots are already paused.
        active?.let { pause(entries.getValue(it).view) }
        active = null
    }

    fun clear() {
        entries.values.forEach { destroy(it.view) }
        entries.clear()
        active = null
        viewport = null
    }
}
