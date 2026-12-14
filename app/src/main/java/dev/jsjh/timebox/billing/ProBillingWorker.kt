package dev.jsjh.timebox.billing

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.jsjh.timebox.analytics.TimeBoxAnalytics
import dev.jsjh.timebox.auth.ActiveUserStore
import java.util.concurrent.TimeUnit

class ProBillingWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (ActiveUserStore.readUserId(applicationContext) == "guest") return Result.success()
        TimeBoxAnalytics.initialize(applicationContext)
        return if (ProBillingManager.get(applicationContext).refreshEntitlements(force = true)) Result.success() else Result.retry()
    }

    companion object {
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "refresh_pro_purchases",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ProBillingWorker>(1, TimeUnit.DAYS)
                    .setInitialDelay(1, TimeUnit.DAYS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
            )
        }
    }
}
