package com.mounthua.ttsreader.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import com.mounthua.ttsreader.MainActivity
import com.mounthua.ttsreader.MountHuaApp

/**
 * Foreground service that keeps background chapter audio generation running reliably
 * even when the user pauses playback, leaves the app, or turns off the screen on Galaxy S23 Ultra.
 * Only stops when generation finishes 100% or the user explicitly presses "생성 중지".
 */
class AudioGenerationService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_GENERATION) {
            (application as? MountHuaApp)?.playbackManager?.stopChapterAudioGeneration()
            stopSelf()
            return START_NOT_STICKY
        }

        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "현재 화"
        val done = intent?.getIntExtra(EXTRA_DONE, 0) ?: 0
        val total = intent?.getIntExtra(EXTRA_TOTAL, 0) ?: 0

        isRunning = true
        ensureWakeLock()
        ensureChannel(this)
        startForeground(NOTIFICATION_ID, buildNotification(this, title, done, total))
        return START_NOT_STICKY
    }

    private fun ensureWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MountHua::AudioGeneration").apply {
            setReferenceCounted(false)
            acquire(30L * 60L * 1000L) // 30-minute safety cap
        }
    }

    override fun onDestroy() {
        isRunning = false
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var isRunning: Boolean = false

        private const val CHANNEL_ID = "audio_generation"
        private const val NOTIFICATION_ID = 2042
        private const val ACTION_STOP_GENERATION = "com.mounthua.ttsreader.STOP_AUDIO_GEN"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_DONE = "done"
        private const val EXTRA_TOTAL = "total"

        private fun ensureChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "음성 일괄 생성",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "백그라운드에서 화 전체 음성을 생성하는 동안 표시됩니다."
                }
            )
        }

        private fun buildNotification(context: Context, chapterTitle: String, done: Int, total: Int): Notification {
            val openAppIntent = PendingIntent.getActivity(
                context,
                10,
                Intent(context, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val stopIntent = PendingIntent.getService(
                context,
                11,
                Intent(context, AudioGenerationService::class.java).apply {
                    action = ACTION_STOP_GENERATION
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val progressText = if (total > 0) "$done / $total 문장 생성 완료" else "음성 생성 준비 중..."

            return Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("화산낭독 · $chapterTitle 음성 생성 중")
                .setContentText(progressText)
                .setProgress(total.coerceAtLeast(1), done.coerceIn(0, total.coerceAtLeast(1)), total <= 0)
                .setContentIntent(openAppIntent)
                .addAction(
                    Notification.Action.Builder(
                        null,
                        "생성 중지",
                        stopIntent
                    ).build()
                )
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build()
        }

        fun updateProgress(context: Context, chapterTitle: String, done: Int, total: Int) {
            if (isRunning) {
                runCatching {
                    ensureChannel(context)
                    val nm = context.getSystemService(NotificationManager::class.java)
                    nm.notify(NOTIFICATION_ID, buildNotification(context, chapterTitle, done, total))
                }
                return
            }
            val intent = Intent(context, AudioGenerationService::class.java).apply {
                putExtra(EXTRA_TITLE, chapterTitle)
                putExtra(EXTRA_DONE, done)
                putExtra(EXTRA_TOTAL, total)
            }
            runCatching {
                context.startForegroundService(intent)
            }
        }

        fun stop(context: Context) {
            isRunning = false
            runCatching {
                context.stopService(Intent(context, AudioGenerationService::class.java))
            }
        }
    }
}
