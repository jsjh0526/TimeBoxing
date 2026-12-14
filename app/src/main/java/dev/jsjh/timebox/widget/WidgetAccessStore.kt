package dev.jsjh.timebox.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import dev.jsjh.timebox.auth.ActiveUserStore
import dev.jsjh.timebox.billing.ProEntitlementStore
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

object WidgetAccessStore {
    private const val PREFS_PREFIX = "widget_access"
    private const val KEY_UNLOCKED_UNTIL = "unlocked_until"
    private const val EXPIRY_REFRESH_REQUEST_CODE = 7407
    private val REWARD_DURATION_MS = TimeUnit.DAYS.toMillis(7)
    private val MAX_EXTENSION_MS = TimeUnit.DAYS.toMillis(28)

    fun unlockedUntilMillis(context: Context): Long =
        prefs(context).getLong(KEY_UNLOCKED_UNTIL, 0L)

    fun remainingMillis(context: Context): Long =
        max(0L, unlockedUntilMillis(context) - System.currentTimeMillis())

    fun isUnlocked(context: Context): Boolean =
        ProEntitlementStore.isEffectivePro(context) || remainingMillis(context) > 0L

    fun canExtend(context: Context): Boolean =
        remainingMillis(context) <= MAX_EXTENSION_MS - REWARD_DURATION_MS

    @Synchronized
    fun extendByReward(context: Context, userId: String = ActiveUserStore.readUserId(context)): Long {
        val now = System.currentTimeMillis()
        val ownerPrefs = prefs(context, userId)
        val currentBase = max(now, ownerPrefs.getLong(KEY_UNLOCKED_UNTIL, 0L))
        val next = min(currentBase + REWARD_DURATION_MS, now + MAX_EXTENSION_MS)
        ownerPrefs.edit().putLong(KEY_UNLOCKED_UNTIL, next).apply()
        if (userId == ActiveUserStore.readUserId(context)) scheduleExpiryRefresh(context, next)
        return next
    }

    @Synchronized
    fun migrateGuestAccessTo(context: Context, newUserId: String) {
        if (newUserId.isBlank() || newUserId == "guest") return
        val guest = prefs(context, "guest")
        val guestUntil = guest.getLong(KEY_UNLOCKED_UNTIL, 0L)
        if (guestUntil <= System.currentTimeMillis()) return
        val user = prefs(context, newUserId)
        val next = max(guestUntil, user.getLong(KEY_UNLOCKED_UNTIL, 0L))
        user.edit().putLong(KEY_UNLOCKED_UNTIL, next).apply()
        guest.edit().remove(KEY_UNLOCKED_UNTIL).apply()
        scheduleExpiryRefresh(context, next)
        TodoWidgetUpdater.requestUpdate(context)
    }

    fun scheduleExpiryRefresh(context: Context, unlockedUntilMillis: Long = unlockedUntilMillis(context)) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = expiryPendingIntent(appContext)
        val now = System.currentTimeMillis()
        val cacheExpiry = ProEntitlementStore.subscriptionExpiryMillis(context).takeIf { ProEntitlementStore.isEffectivePro(context) } ?: 0L
        val nextExpiry = listOf(unlockedUntilMillis, cacheExpiry)
            .filter { it > now }.minOrNull()
        if (nextExpiry == null) {
            alarmManager.cancel(pendingIntent)
            return
        }

        runCatching {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        nextExpiry,
                        pendingIntent
                    )
                }
                else -> alarmManager.set(AlarmManager.RTC_WAKEUP, nextExpiry, pendingIntent)
            }
        }.onFailure {
            alarmManager.set(AlarmManager.RTC_WAKEUP, nextExpiry, pendingIntent)
        }
    }

    private fun prefs(context: Context, userId: String = ActiveUserStore.readUserId(context)): android.content.SharedPreferences {
        val appContext = context.applicationContext
        val key = userId
            .ifBlank { "unknown_user" }
            .replace(Regex("[^a-zA-Z0-9_]"), "_")
            .take(64)
        return appContext.getSharedPreferences("${PREFS_PREFIX}_$key", Context.MODE_PRIVATE)
    }

    private fun expiryPendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            EXPIRY_REFRESH_REQUEST_CODE,
            Intent(context, WidgetAccessExpiryReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}
