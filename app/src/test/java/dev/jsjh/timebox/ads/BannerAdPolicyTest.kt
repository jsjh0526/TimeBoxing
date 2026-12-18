package dev.jsjh.timebox.ads

import dev.jsjh.timebox.BuildConfig
import dev.jsjh.timebox.feature.root.AppTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class BannerAdPolicyTest {
    @Test
    fun mapsEachAdTabToItsOwnSlotAndPlacement() {
        assertNull(BannerAdSlot.from(AppTab.HOME))
        val expected = mapOf(
            AppTab.TODO to ("todo_banner" to BuildConfig.ADMOB_TODO_BANNER_AD_UNIT_ID),
            AppTab.TIMETABLE to ("timetable_banner" to BuildConfig.ADMOB_TIMETABLE_BANNER_AD_UNIT_ID),
            AppTab.STATS to ("stats_banner" to BuildConfig.ADMOB_STATS_BANNER_AD_UNIT_ID),
            AppTab.SETTINGS to ("settings_banner" to BuildConfig.ADMOB_SETTINGS_BANNER_AD_UNIT_ID)
        )
        assertEquals(BannerAdSlot.entries.size, expected.size)
        expected.forEach { (tab, mapping) ->
            val slot = checkNotNull(BannerAdSlot.from(tab))
            assertEquals(mapping, slot.placement to slot.adUnitId)
            assertEquals("ca-app-pub-3940256099942544/9214589741", slot.adUnitId)
            assertEquals(6, slot.bottomGapDp)
            assertEquals(if (tab == AppTab.TIMETABLE) 12 else 0, slot.topBufferDp)
        }
    }

    @Test
    fun onlyEligibleTabsReserveBannerSpace() {
        for (tab in AppTab.entries) {
            assertEquals(BannerAdSlot.from(tab), eligibleBannerSlot(tab, false, true, false))
            assertNull(eligibleBannerSlot(tab, true, true, false))
            assertNull(eligibleBannerSlot(tab, false, false, false))
            assertNull(eligibleBannerSlot(tab, false, true, true))
            assertNull(eligibleBannerSlot(tab, false, true, false) { " " })
        }
    }

    @Test
    fun createsAndLoadsOnlyVisitedSlotsWithoutReloadingOnReturn() = with(FakeHost()) {
        assertNull(show(AppTab.HOME))
        assertNull(show(AppTab.SETTINGS, foreground = false))
        assertNull(show(AppTab.TODO, tutorial = true))
        assertEquals(emptyList<String>(), events)

        val todo = checkNotNull(show(AppTab.TODO))
        load(todo)
        load(todo)
        val timetable = checkNotNull(show(AppTab.TIMETABLE))
        load(todo) // Stale view is not active.
        load(timetable)
        assertNull(show(AppTab.HOME))
        assertSame(todo, show(AppTab.TODO))
        load(todo)

        assertEquals(
            listOf("create:TODO", "load:TODO", "pause:TODO", "create:TIMETABLE", "load:TIMETABLE",
                "pause:TIMETABLE", "resume:TODO"),
            events
        )
    }

    @Test
    fun backgroundAndTutorialPauseOnlyTheActiveSlotAndResumeWithoutReload() = with(FakeHost()) {
        val todo = checkNotNull(show(AppTab.TODO))
        load(todo)
        val stats = checkNotNull(show(AppTab.STATS))
        load(stats)
        events.clear()

        pool.pauseActive() // Lifecycle callback pauses immediately.
        assertNull(show(AppTab.STATS, foreground = false))
        assertSame(stats, show(AppTab.STATS))
        load(stats)
        assertNull(show(AppTab.STATS, tutorial = true))
        assertSame(stats, show(AppTab.STATS))
        load(stats)

        assertEquals(listOf("pause:STATS", "resume:STATS", "pause:STATS", "resume:STATS"), events)
    }

    @Test
    fun viewAwaitingItsContainerCanLoadAfterAQuickPause() = with(FakeHost()) {
        val todo = checkNotNull(show(AppTab.TODO))
        pool.pauseActive()
        load(todo)
        assertSame(todo, show(AppTab.TODO))
        load(todo)
        assertEquals(listOf("create:TODO", "pause:TODO", "resume:TODO", "load:TODO"), events)
    }

    @Test
    fun proAndConsentLossDestroyEveryCachedSlotAndRestoreOnlyTheCurrentOne() = with(FakeHost()) {
        show(AppTab.TODO)
        show(AppTab.SETTINGS)
        events.clear()
        assertNull(show(AppTab.SETTINGS, blocked = true))
        assertNull(show(AppTab.SETTINGS, blocked = true))
        assertEquals(setOf("destroy:TODO", "destroy:SETTINGS"), events.toSet())
        assertEquals(2, events.size)

        events.clear()
        show(AppTab.TODO)
        assertNull(show(AppTab.TODO, consent = false))
        show(AppTab.SETTINGS)
        assertEquals(listOf("create:TODO", "destroy:TODO", "create:SETTINGS"), events)
    }

    @Test
    fun sizeChangesDestroyCachedViewsAndSkipPanesThatCannotFit() = with(FakeHost()) {
        show(AppTab.TODO)
        val oldStats = checkNotNull(show(AppTab.STATS))
        events.clear()
        val newStats = checkNotNull(show(AppTab.STATS, width = 640))
        load(oldStats)
        load(newStats)
        assertEquals(setOf("destroy:TODO", "destroy:STATS"), events.take(2).toSet())
        assertEquals(listOf("create:STATS", "load:STATS"), events.drop(2))

        events.clear()
        assertNull(show(AppTab.STATS, width = 319))
        show(AppTab.TIMETABLE, width = 320)
        pool.clear()
        pool.clear()
        assertEquals(listOf("destroy:STATS", "create:TIMETABLE", "destroy:TIMETABLE"), events)
    }

    private class FakeHost {
        class FakeView(val slot: BannerAdSlot)

        val events = mutableListOf<String>()
        val pool = BannerAdPool<FakeView>(
            pause = { events += "pause:${it.slot}" },
            resume = { events += "resume:${it.slot}" },
            destroy = { events += "destroy:${it.slot}" }
        )

        fun show(
            tab: AppTab, width: Int = 360, foreground: Boolean = true, tutorial: Boolean = false,
            blocked: Boolean = false, consent: Boolean = true
        ): FakeView? = pool.update(
            BannerViewport(width, orientation = 1, heightDp = 800, density = 2f),
            eligibleBannerSlot(tab, blocked, consent, tutorial),
            adsAllowed = !blocked && consent,
            foreground = foreground
        ) {
            events += "create:$it"
            FakeView(it)
        }

        fun load(view: FakeView) = pool.loadIfNeeded(view.slot, view) { events += "load:${it.slot}" }
    }
}
