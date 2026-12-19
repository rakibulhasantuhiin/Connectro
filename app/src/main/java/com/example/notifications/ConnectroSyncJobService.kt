package com.example.notifications

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Silent, reboot-persistent background sync job powered by Android's JobScheduler.
 * Keeps Connectro's real-time listeners refreshed and delivers missed messages/calls
 * automatically after exiting the app or restarting the phone—without showing any
 * persistent foreground service notification.
 */
class ConnectroSyncJobService : JobService() {

    private val jobScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeWork: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val appCtx = applicationContext
        ConnectroNotificationManager.ensureChannels(appCtx)

        val uid = try {
            Firebase.auth.currentUser?.uid
        } catch (_: Exception) {
            null
        }
        if (uid.isNullOrBlank() || !ConnectroLiveSyncManager.isBackgroundSyncEnabled(appCtx)) {
            return false
        }

        ConnectroSyncService.start(appCtx, uid)

        activeWork?.cancel()
        activeWork = jobScope.launch {
            try {
                ConnectroLiveSyncManager.refreshOnce(appCtx, uid, maxWaitMs = 7_500L)
            } catch (_: Exception) {
            } finally {
                if (params != null) {
                    jobFinished(params, false)
                }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        activeWork?.cancel()
        activeWork = null
        return true
    }

    companion object {
        private const val JOB_ID_PERIODIC = 7101
        private const val JOB_ID_IMMEDIATE = 7102
        private const val PERIODIC_INTERVAL_MS = 15L * 60L * 1000L // OS minimum (15 min)

        fun scheduleAll(context: Context) {
            val appCtx = context.applicationContext
            val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            val component = ComponentName(appCtx, ConnectroSyncJobService::class.java)

            // Avoid resetting an already scheduled identical periodic job
            val existingPeriodic = scheduler.allPendingJobs.firstOrNull { it.id == JOB_ID_PERIODIC }
            if (existingPeriodic == null) {
                val periodicInfo = JobInfo.Builder(JOB_ID_PERIODIC, component)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .setPeriodic(PERIODIC_INTERVAL_MS)
                    .build()
                try {
                    scheduler.schedule(periodicInfo)
                } catch (_: Exception) {}
            }
        }

        fun scheduleImmediateCheck(context: Context, delayMs: Long = 3_000L) {
            val appCtx = context.applicationContext
            if (!ConnectroLiveSyncManager.isBackgroundSyncEnabled(appCtx)) return
            val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            val component = ComponentName(appCtx, ConnectroSyncJobService::class.java)

            val info = JobInfo.Builder(JOB_ID_IMMEDIATE, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setMinimumLatency(delayMs.coerceAtLeast(1_000L))
                .setOverrideDeadline(delayMs.coerceAtLeast(1_000L) + 20_000L)
                .setPersisted(true)
                .build()
            try {
                scheduler.schedule(info)
            } catch (_: Exception) {}
        }

        fun cancelAll(context: Context) {
            val appCtx = context.applicationContext
            val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            try {
                scheduler.cancel(JOB_ID_PERIODIC)
                scheduler.cancel(JOB_ID_IMMEDIATE)
            } catch (_: Exception) {}
        }
    }
}
