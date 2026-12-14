package com.mounthua.ttsreader.auth

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.mounthua.ttsreader.MainActivity

/** Keep the loopback listener runnable while the browser owns the screen. */
class LoginService : Service() {
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val channel = "chatgpt_login"
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channel, "ChatGPT 로그인", NotificationManager.IMPORTANCE_LOW)
        )
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            ), PendingIntent.FLAG_IMMUTABLE
        )
        startForeground(2041, Notification.Builder(this, channel)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("화산낭독 · ChatGPT 로그인 중")
            .setContentText("승인 화면이 멈추면 눌러서 연결 상태를 확인하세요.")
            .setContentIntent(openApp)
            .setOngoing(true)
            .build())
        // Independent backstop below Android's shortService limit.
        handler.postDelayed({ stopSelf(startId) }, 165_000)
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int) = stopSelf(startId)

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
