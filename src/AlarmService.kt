package com.mango.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper

/**
 * 알람 알림 만들기 + 알림 ID 규칙을 한 곳에 모아 둔 도우미.
 */
object AlarmNotify {
    const val CHANNEL = "mango_alarm_ring_v2"
    const val ACTION_START = "com.mango.alarm.RING_START"
    const val ACTION_STOP = "com.mango.alarm.RING_STOP"
    const val ACTION_SNOOZE = "com.mango.alarm.RING_SNOOZE"

    fun notiId(alarmId: String): Int = if (alarmId.isEmpty()) 1099 else alarmId.hashCode()

    fun flags(): Int =
        if (Build.VERSION.SDK_INT >= 23) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

    fun channel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(CHANNEL, "망고짱 알람 울림", NotificationManager.IMPORTANCE_HIGH)
            ch.setSound(null, null)
            ch.enableVibration(true)
            ch.setShowBadge(true)
            ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            nm.createNotificationChannel(ch)
        } catch (e: Exception) {
        }
    }

    fun build(context: Context, alarmId: String, label: String, alarm: MangoAlarm?, origMs: Long = 0L): Notification {
        channel(context)

        val ring = Intent(context, AlarmRingActivity::class.java)
        ring.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        ring.putExtra("alarm_id", alarmId)
        ring.putExtra("alarm_label", label)
        ring.putExtra("orig_ms", origMs)
        val ringPi = PendingIntent.getActivity(context, notiId(alarmId), ring, flags())

        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(context, CHANNEL)
        } else {
            Notification.Builder(context)
        }
        builder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
        builder.setContentTitle("망고짱 알람")
        builder.setContentText(if (label.isEmpty()) "알람" else label)
        builder.setCategory(Notification.CATEGORY_ALARM)
        builder.setVisibility(Notification.VISIBILITY_PUBLIC)
        builder.setAutoCancel(false)
        builder.setOngoing(true)
        builder.setContentIntent(ringPi)
        builder.setFullScreenIntent(ringPi, true)
        builder.setWhen(System.currentTimeMillis())
        builder.setShowWhen(true)
        if (Build.VERSION.SDK_INT < 26) builder.setPriority(Notification.PRIORITY_MAX)
        return builder.build()
    }
}

/**
 * 알람이 울리는 동안 살아 있는 포그라운드 서비스.
 * 앱 화면이 꺼지거나 홈으로 나가도 소리가 계속 나도록 유지한다.
 */
class AlarmService : Service() {

    private var alarmId: String = ""
    private var origMs: Long = 0L
    private var ownedSound: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: AlarmNotify.ACTION_START

        if (action == AlarmNotify.ACTION_STOP || action == AlarmNotify.ACTION_SNOOZE) {
            stopRing()
            return START_NOT_STICKY
        }

        val id = intent?.getStringExtra("alarm_id") ?: alarmId
        if (id.isNotEmpty()) alarmId = id
        val om = intent?.getLongExtra("orig_ms", 0L) ?: 0L
        if (om > 0L) origMs = om

        val alarm = if (alarmId.isNotEmpty()) MangoStore.find(this, alarmId) else null
        val label = if (alarm != null && alarm.label.isNotEmpty()) {
            alarm.label
        } else {
            val extra = intent?.getStringExtra("alarm_label") ?: ""
            if (extra.isNotEmpty()) extra else "알람"
        }

        try {
            val noti = AlarmNotify.build(this, alarmId, label, alarm, origMs)
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(
                    AlarmNotify.notiId(alarmId),
                    noti,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(AlarmNotify.notiId(alarmId), noti)
            }
        } catch (e: Exception) {
        }

        try {
            val ring = Intent(this, AlarmRingActivity::class.java)
            ring.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            ring.putExtra("alarm_id", alarmId)
            ring.putExtra("alarm_label", label)
            ring.putExtra("orig_ms", origMs)
            startActivity(ring)
        } catch (e: Exception) {
        }

        try {
            RingAudio.play(
                this,
                alarm?.soundMode ?: "alarm",
                alarm?.soundUri ?: "",
                alarm?.volume ?: 100
            )
            ownedSound = RingAudio.playing
        } catch (e: Exception) {
        }

        Handler(Looper.getMainLooper()).postDelayed({
            try {
                stopRing()
            } catch (e: Exception) {
            }
        }, 30L * 60L * 1000L)

        return START_NOT_STICKY
    }

    private fun stopRing() {
        if (ownedSound) {
            ownedSound = false
            try {
                RingAudio.stop()
            } catch (e: Exception) {
            }
        }
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(AlarmNotify.notiId(alarmId))
        } catch (e: Exception) {
        }
        try {
            stopForeground(true)
        } catch (e: Exception) {
        }
        try {
            stopSelf()
        } catch (e: Exception) {
        }
    }

    override fun onDestroy() {
        if (ownedSound) {
            ownedSound = false
            try {
                RingAudio.stop()
            } catch (e: Exception) {
            }
        }
        super.onDestroy()
    }
}

/**
 * 알람 화면의 [스누즈] / [알람 끄기] 버튼이 보내는 신호를 처리한다.
 */
class AlarmActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: ""
        val id = intent?.getStringExtra("alarm_id") ?: ""

        try {
            RingAudio.stop()
        } catch (e: Exception) {
        }
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(AlarmNotify.notiId(id))
        } catch (e: Exception) {
        }
        try {
            val svc = Intent(context, AlarmService::class.java)
            svc.action = AlarmNotify.ACTION_STOP
            context.stopService(svc)
        } catch (e: Exception) {
        }

        if (action == AlarmNotify.ACTION_SNOOZE && id.isNotEmpty()) {
            val extra = intent?.getIntExtra("snooze_minutes", 0) ?: 0
            val origMs = intent?.getLongExtra("orig_ms", 0L) ?: 0L
            try {
                val a = MangoStore.find(context, id)
                if (a != null) {
                    val use = if (extra > 0) extra else if (a.snoozeMinutes > 0) a.snoozeMinutes else 5
                    if (use > 0) MangoScheduler.scheduleSnooze(context, a, use, origMs)
                }
            } catch (e: Exception) {
            }
        }
    }
}
