package com.example.download.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.download.SmartDownloadManager
import com.hawas.study.rafid.data.RafidDatabase
import com.hawas.study.rafid.worker.DownloadQueueManager

class DownloadBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            enqueueResumeWork(context)
        }
    }

    companion object {
        private const val WORK_NAME = "smart_download_auto_resume"

        fun enqueueResumeWork(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val work = OneTimeWorkRequestBuilder<DownloadResumeWorker>()
                    .setConstraints(constraints)
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .build()
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, work)
            }
        }
    }
}

class DownloadResumeWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        runCatching {
            SmartDownloadManager.getInstance(ctx).resumeInterruptedOnStartup()
        }
        runCatching {
            val dao = RafidDatabase.getInstance(ctx).rafidDao()
            val actives = dao.getActiveDownloads()
            val queued = dao.getQueuedDownloads()
            if (actives.isNotEmpty() || queued.isNotEmpty()) {
                for (active in actives) {
                    if (!DownloadQueueManager.isCurrentlyExecuting(active.id)) {
                        dao.resetOrphanedActiveToQueued(active.id)
                    }
                }
                DownloadQueueManager.enqueueAndStart(ctx)
            }
        }
        return Result.success()
    }
}
