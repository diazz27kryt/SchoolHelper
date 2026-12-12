package app.netwidget

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class SyncWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {

    override fun doWork(): Result {
        Syncer.sync(applicationContext)
        NetSchoolWidget.refreshAll(applicationContext)
        return Result.success()
    }

    companion object {
        private const val PERIODIC = "ns_periodic"
        private const val ONCE = "ns_once"

        private fun network() = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        fun schedulePeriodic(ctx: Context) {
            val req = PeriodicWorkRequest.Builder(SyncWorker::class.java, 30, TimeUnit.MINUTES)
                .setConstraints(network())
                .build()
            WorkManager.getInstance(ctx.applicationContext)
                .enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, req)
        }

        fun cancelPeriodic(ctx: Context) {
            WorkManager.getInstance(ctx.applicationContext).cancelUniqueWork(PERIODIC)
        }

        fun enqueueNow(ctx: Context) {
            val req = OneTimeWorkRequest.Builder(SyncWorker::class.java)
                .setConstraints(network())
                .build()
            WorkManager.getInstance(ctx.applicationContext)
                .enqueueUniqueWork(ONCE, ExistingWorkPolicy.KEEP, req)
        }
    }
}
