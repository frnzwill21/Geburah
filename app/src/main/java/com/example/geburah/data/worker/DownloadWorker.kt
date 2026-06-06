package com.example.geburah.data.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.geburah.data.db.AppDatabase
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

class DownloadWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    private val db = AppDatabase.getDatabase(context)
    private val dao = db.downloadDao()
    private val okHttpClient = OkHttpClient()

    override suspend fun doWork(): Result {
        val downloadId = inputData.getInt(KEY_DOWNLOAD_ID, -1)
        val downloadUrl = inputData.getString(KEY_DOWNLOAD_URL) ?: return Result.failure()
        val fileName = inputData.getString(KEY_FILE_NAME) ?: "downloaded_file"

        if (downloadId == -1) return Result.failure()

        // Establish foreground notification immediately
        try {
            setForeground(createForegroundInfo(downloadId, fileName, 0))
        } catch (e: Exception) {
            e.printStackTrace()
        }

        try {
            dao.updateProgress(downloadId, 0, "DOWNLOADING")

            val request = Request.Builder().url(downloadUrl).build()
            val call = okHttpClient.newCall(request)
            val response = call.execute()

            if (!response.isSuccessful || response.body == null) {
                dao.updateProgress(downloadId, 0, "FAILED")
                return Result.failure()
            }

            val body = response.body!!
            val contentLength = body.contentLength()
            val inputStream: InputStream = body.byteStream()

            val downloadDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            if (downloadDir != null && !downloadDir.exists()) {
                downloadDir.mkdirs()
            }
            val destinationFile = File(downloadDir, fileName)
            val outputStream = FileOutputStream(destinationFile)

            val buffer = ByteArray(8192)
            var bytesRead: Int
            var bytesWritten: Long = 0
            var lastUpdateTimestamp = 0L

            inputStream.use { input ->
                outputStream.use { output ->
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        bytesWritten += bytesRead

                        if (contentLength > 0) {
                            val progress = ((bytesWritten * 100) / contentLength).toInt()
                            val now = System.currentTimeMillis()
                            if (now - lastUpdateTimestamp > 300 || progress == 100) {
                                dao.updateProgress(downloadId, progress, "DOWNLOADING")
                                setProgress(workDataOf(KEY_PROGRESS to progress))
                                try {
                                    setForeground(createForegroundInfo(downloadId, fileName, progress))
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }
                                lastUpdateTimestamp = now
                            }
                        }
                    }
                }
            }

            // Success!
            val fileSize = destinationFile.length()
            dao.completeDownload(downloadId, destinationFile.absolutePath, fileSize, "COMPLETED")
            showCompletionNotification(downloadId, fileName)
            return Result.success()

        } catch (e: Exception) {
            e.printStackTrace()
            dao.updateProgress(downloadId, 0, "FAILED")
            return Result.failure()
        }
    }

    private fun createForegroundInfo(id: Int, title: String, progress: Int): ForegroundInfo {
        val channelId = "geburah_download_channel"
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Downloads",
                NotificationManager.IMPORTANCE_LOW
            )
            notificationManager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setContentTitle("Downloading $title")
            .setContentText(if (progress > 0) "$progress%" else "Starting...")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setProgress(100, progress, progress == 0)
            .setOngoing(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, notification)
        }
    }

    private fun showCompletionNotification(id: Int, title: String) {
        val channelId = "geburah_download_channel"
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val notification = NotificationCompat.Builder(context, channelId)
            .setContentTitle("Download Complete")
            .setContentText(title)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(id + 1000, notification)
    }

    companion object {
        const val KEY_DOWNLOAD_ID = "DOWNLOAD_ID"
        const val KEY_DOWNLOAD_URL = "DOWNLOAD_URL"
        const val KEY_FILE_NAME = "FILE_NAME"
        const val KEY_MIME_TYPE = "MIME_TYPE"
        const val KEY_PROGRESS = "PROGRESS"
    }
}
