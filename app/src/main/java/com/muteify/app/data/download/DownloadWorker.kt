package com.muteify.app.data.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.muteify.app.MainActivity
import com.muteify.app.MuteifyApplication
import com.muteify.app.R
import com.muteify.app.core.common.AppNotifications
import com.muteify.app.core.common.runCatchingCancellable

/**
 * WorkManager's side of downloads: runs the [DownloadRunner] as a foreground job with a
 * progress notification, so it goes on with the app closed and stops by itself when the
 * network (or Wi-Fi, if so chosen) goes away, to be picked up again when it is back.
 */
class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as MuteifyApplication).container
        createChannel()
        try {
            setForeground(foregroundInfo(DownloadRunProgress(0, 0)))
        } catch (e: IllegalStateException) {
            // Android 12+ refuses a foreground start from the background; run without it.
            Log.w(TAG, "downloading without a foreground notification", e)
        }
        container.downloadRunner.run { progress ->
            runCatchingCancellable { setForeground(foregroundInfo(progress)) }
        }
        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        createChannel()
        return foregroundInfo(DownloadRunProgress(0, 0))
    }

    private fun foregroundInfo(progress: DownloadRunProgress): ForegroundInfo {
        val total = progress.finished + progress.remaining
        val context = applicationContext
        val notification = Notification.Builder(context, AppNotifications.DOWNLOADS_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_muteify)
            .setContentTitle(context.getString(R.string.download_notification_title))
            .setContentText(
                if (total == 0) null else context.getString(R.string.download_notification_progress, progress.finished, total),
            )
            .setProgress(total, progress.finished, total == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .addAction(
                Notification.Action.Builder(
                    null,
                    context.getString(R.string.download_notification_pause),
                    WorkManager.getInstance(context).createCancelPendingIntent(id),
                ).build(),
            )
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(AppNotifications.DOWNLOADS_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(AppNotifications.DOWNLOADS_ID, notification)
        }
    }

    private fun createChannel() {
        applicationContext.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                AppNotifications.DOWNLOADS_CHANNEL,
                applicationContext.getString(R.string.download_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { setShowBadge(false) },
        )
    }

    companion object {
        const val WORK_NAME = "downloads"
        private const val TAG = "MuteifyDownloads"
    }
}
