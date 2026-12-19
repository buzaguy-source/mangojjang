package com.mango.alarm

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * 예약 시각에 AlarmManager 가 호출하는 리시버.
 * 1) 반복 알람 재예약 / 1회성 알람 끄기
 * 2) 포그라운드 서비스(AlarmService) 시작 -> 소리 + 알림 + 전체화면 알람
 * 서비스 시작이 막히는 기기에서는 리시버가 직접 소리와 알림을 처리한다.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("alarm_id") ?: ""
        val alarm = if (id.isNotEmpty()) MangoStore.find(context, id) else null
        val label = if (alarm != null && alarm.label.isNotEmpty()) alarm.label else "알람"

        if (intent.action == MangoScheduler.ACTION_PRE) {
            handlePre(context, intent, alarm, label)
            return
        }

        val origMs = intent.getLongExtra("orig_ms", 0L)
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(preNotiId(id))
        } catch (e: Exception) {
        }

        if (alarm != null) {
            try {
                if (alarm.repeat != "1회성") {
                    MangoScheduler.schedule(context, alarm)
                } else {
                    val list = MangoStore.load(context).map { if (it.id == alarm.id) it.copy(enabled = false) else it }
                    MangoStore.save(context, list)
                }
            } catch (e: Exception) {
            }
        }

        var started = false
        try {
            val svc = Intent(context, AlarmService::class.java)
            svc.action = AlarmNotify.ACTION_START
            svc.putExtra("alarm_id", id)
            svc.putExtra("alarm_label", label)
            svc.putExtra("orig_ms", origMs)
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(svc)
            } else {
                context.startService(svc)
            }
            started = true
        } catch (e: Exception) {
            started = false
        }

        if (!started) {
            try {
                RingAudio.play(
                    context,
                    alarm?.soundMode ?: "alarm",
                    alarm?.soundUri ?: "",
                    alarm?.volume ?: 100
                )
            } catch (e: Exception) {
            }
            try {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(AlarmNotify.notiId(id), AlarmNotify.build(context, id, label, alarm, origMs))
            } catch (e: Exception) {
            }
        }
    }

    private fun preNotiId(alarmId: String): Int = AlarmNotify.notiId(alarmId) + 7

    /**
     * 1시간 / 30분 / 10분 전 임박 알림: 기본 알람음 1회 + 알림 한 줄.
     */
    private fun handlePre(context: Context, intent: Intent, alarm: MangoAlarm?, label: String) {
        val minutes = intent.getIntExtra("pre_minutes", 0)
        if (alarm == null || !alarm.enabled || minutes <= 0) return
        val target = nextTrigger(alarm, java.time.LocalDateTime.now()) ?: return
        val left = java.time.Duration.between(java.time.LocalDateTime.now(), target).seconds
        if (left < 0L || left > (minutes.toLong() + 2L) * 60L) return  // 수정/삭제 등으로 이미 바뀐 예약이면 무시

        try {
            val ch = "mango_alarm_pre_v1"
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) {
                val c = android.app.NotificationChannel(ch, "망고짱 임박 알림", NotificationManager.IMPORTANCE_DEFAULT)
                c.setSound(null, null)
                nm.createNotificationChannel(c)
            }
            val b = if (Build.VERSION.SDK_INT >= 26) android.app.Notification.Builder(context, ch) else android.app.Notification.Builder(context)
            b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            b.setContentTitle(minutes.toString() + "분 이내 임박 알람" + (if (minutes <= 10) " !" else ""))
            b.setContentText(label)
            b.setAutoCancel(true)
            if (Build.VERSION.SDK_INT >= 26) b.setTimeoutAfter(left * 1000L + 5000L)
            nm.notify(preNotiId(alarm.id), b.build())
        } catch (e: Exception) {
        }

        val pr = goAsync()
        try {
            RingAudio.playOnce(context, 8000L) {
                try { pr.finish() } catch (e: Exception) { }
            }
        } catch (e: Exception) {
            try { pr.finish() } catch (e2: Exception) { }
        }
    }
}

/**
 * 재부팅 / 앱 업데이트 / 시간 변경 뒤에 저장된 알람을 다시 예약한다.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: ""
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) {
            return
        }
        try {
            MangoScheduler.rescheduleAll(context, MangoStore.load(context))
        } catch (e: Exception) {
        }
    }
}
