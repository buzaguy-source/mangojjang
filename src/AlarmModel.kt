package com.mango.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * 망고짱 알람 - 데이터 모델 / 저장소 / 알람 예약
 * (화면 코드와 분리해서 BAT 파일이 파일 단위로 갱신할 수 있게 3개 파일로 나눔)
 */
data class MangoAlarm(
    val id: String = UUID.randomUUID().toString(),
    val hour: Int = 8,
    val minute: Int = 0,
    val label: String = "",
    val repeat: String = "1회성",        // 1회성 / 평일 / 주말 / 매일 / 매주 / 매월 / 매년 / 요일지정
    val days: List<Int> = emptyList(),   // 1=월 ... 7=일
    val date: String = "",               // 1회성 특정 날짜 (yyyy-MM-dd)
    val enabled: Boolean = true,
    val soundMode: String = "alarm",     // alarm / notification / ringtone / silent / file
    val soundName: String = "기본 알람음",
    val soundUri: String = "",
    val volume: Int = 100,
    val snoozeMinutes: Int = 5,          // 예비 알람(스누즈) 총 분 (일*1440 + 시간*60 + 분), 0 = 사용 안 함
    val special: Boolean = false,        // true = [특정일 알람] 으로 만든 알람 (특정일 알람 영역에만 표시)
    val textColor: Int = 0               // 알람 글자색 (ARGB Int), 0 = 기본색
)

private val WEEK_NAMES = listOf("월", "화", "수", "목", "금", "토", "일")

fun two(n: Int): String = if (n < 10) "0" + n else "" + n

fun hour12Of(hour24: Int): Int {
    val x = hour24 % 12
    return if (x == 0) 12 else x
}

fun combine12(hour12: Int, pm: Boolean): Int {
    var h = hour12 % 12
    if (pm) h += 12
    return h
}

fun step12(hour12: Int, delta: Int): Int {
    var h = hour12 + delta
    if (h < 1) h = 12
    if (h > 12) h = 1
    return h
}

fun stepMinute(minute: Int, delta: Int): Int {
    var m = minute + delta
    if (m < 0) m = 59
    if (m > 59) m = 0
    return m
}

fun meridiemOfHour(hour24: Int): String = if (hour24 < 12) "오전" else "오후"

fun meridiemText(a: MangoAlarm): String = meridiemOfHour(a.hour)

fun timeText(a: MangoAlarm): String = two(a.hour) + ":" + two(a.minute)

val REPEAT_WEEK_BASED = listOf("평일", "주말", "매일", "매주", "요일지정")

private fun seedDate(a: MangoAlarm, now: LocalDate): LocalDate {
    if (a.date.isNotEmpty()) {
        try { return LocalDate.parse(a.date) } catch (e: Exception) { }
    }
    return now
}

/** 반복 방식에 따라 실제로 울리는 요일 목록 (1=월 ... 7=일). 요일 기반이 아니면 빈 목록. */
fun weekDaysOf(a: MangoAlarm): List<Int> = when (a.repeat) {
    "평일" -> listOf(1, 2, 3, 4, 5)
    "주말" -> listOf(6, 7)
    "매일" -> listOf(1, 2, 3, 4, 5, 6, 7)
    "매주" -> if (a.days.isNotEmpty()) a.days.sorted() else listOf(seedDate(a, LocalDate.now()).dayOfWeek.value)
    "요일지정" -> a.days.sorted()
    else -> emptyList()
}

fun repeatText(a: MangoAlarm): String {
    when (a.repeat) {
        "평일", "주말", "매일", "매월", "매년" -> return a.repeat
        "매주" -> return "매주 " + weekDaysOf(a).joinToString("") { d -> if (d in 1..7) WEEK_NAMES[d - 1] else "" }
        "요일지정" -> {
            if (a.days.isEmpty()) return "요일 미지정"
            return a.days.sorted().joinToString("") { d -> if (d in 1..7) WEEK_NAMES[d - 1] else "" } + " 반복"
        }
    }
    if (a.date.isNotEmpty()) {
        return try {
            LocalDate.parse(a.date).format(DateTimeFormatter.ofPattern("yyyy년 M월 d일 (E)", Locale.KOREA)) + " 1회성"
        } catch (e: Exception) {
            "1회성 " + a.date
        }
    }
    return "1회성"
}

fun nextTrigger(a: MangoAlarm, now: LocalDateTime): LocalDateTime? {
    if (!a.enabled) return null
    val time = LocalTime.of(a.hour.coerceIn(0, 23), a.minute.coerceIn(0, 59))

    if (a.repeat in REPEAT_WEEK_BASED) {
        val days = weekDaysOf(a)
        if (days.isEmpty()) return null
        for (i in 0..7) {
            val d = now.toLocalDate().plusDays(i.toLong())
            if (days.contains(d.dayOfWeek.value)) {
                val cand = LocalDateTime.of(d, time)
                if (cand.isAfter(now)) return cand
            }
        }
        return null
    }

    if (a.repeat == "매월") {
        val day = seedDate(a, now.toLocalDate()).dayOfMonth
        val first = YearMonth.from(now.toLocalDate())
        for (i in 0..13) {
            val ym = first.plusMonths(i.toLong())
            val d = minOf(day, ym.lengthOfMonth())
            val cand = LocalDateTime.of(ym.atDay(d), time)
            if (cand.isAfter(now)) return cand
        }
        return null
    }

    if (a.repeat == "매년") {
        val seed = seedDate(a, now.toLocalDate())
        val month = seed.monthValue
        val day = seed.dayOfMonth
        for (i in 0..8) {
            try {
                val cand = LocalDateTime.of(LocalDate.of(now.year + i, month, day), time)
                if (cand.isAfter(now)) return cand
            } catch (e: Exception) {
            }
        }
        return null
    }

    val base = seedDate(a, now.toLocalDate())
    if (base.isBefore(now.toLocalDate())) return null
    var cand = LocalDateTime.of(base, time)
    if (!cand.isAfter(now)) {
        if (base.isEqual(now.toLocalDate())) cand = cand.plusDays(1) else return null
    }
    return cand
}

/** 예비 알람(스누즈) 총 분 -> "5일 7시간 30분" 형태 글자 */
fun snoozeSpanText(totalMinutes: Int): String {
    if (totalMinutes <= 0) return "사용 안 함"
    val d = totalMinutes / 1440
    val h = (totalMinutes % 1440) / 60
    val m = totalMinutes % 60
    val sb = StringBuilder()
    if (d > 0) sb.append(d).append("일 ")
    if (h > 0) sb.append(h).append("시간 ")
    if (m > 0) sb.append(m).append("분 ")
    return sb.toString().trim()
}

/** 알람 울림 화면 위쪽 "알람 시각" 줄에 쓰는 날짜+시각 글자. 예) 2026년 12월 19일 (토) 오후 10:24 */
fun ringOrigText(t: LocalDateTime): String =
    t.format(DateTimeFormatter.ofPattern("yyyy년 M월 d일 (E)", Locale.KOREA)) + " " +
        meridiemOfHour(t.hour) + " " + two(hour12Of(t.hour)) + ":" + two(t.minute)

/**
 * 이번 울림의 "원래 등록 시각". 예약 때 받아 둔 값(origMs)이 있으면 그것을 쓰고,
 * 없으면 알람에 등록된 시:분을 오늘 날짜에 붙여서 쓴다.
 */
fun ringOrigTime(alarm: MangoAlarm?, origMs: Long): LocalDateTime {
    if (origMs > 0L) {
        return LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(origMs), ZoneId.systemDefault())
    }
    val now = LocalDateTime.now()
    if (alarm == null) return now.withSecond(0).withNano(0)
    return LocalDateTime.of(now.toLocalDate(), LocalTime.of(alarm.hour.coerceIn(0, 23), alarm.minute.coerceIn(0, 59)))
}

fun remainingText(target: LocalDateTime, now: LocalDateTime): String {
    val secs = Duration.between(now, target).seconds
    if (secs <= 0) return "곧 울림"
    val d = secs / 86400
    val h = (secs % 86400) / 3600
    val m = (secs % 3600) / 60
    val s = secs % 60
    if (d > 0) return d.toString() + "일 " + h + "시간 " + m + "분 남음"
    if (h > 0) return h.toString() + "시간 " + m + "분 남음"
    if (m > 0) return m.toString() + "분 " + s + "초 남음"
    return s.toString() + "초 남음"
}

fun targetDateText(a: MangoAlarm): String {
    val t = nextTrigger(a, LocalDateTime.now())
    if (t == null) return "예약 없음"
    return t.format(DateTimeFormatter.ofPattern("M월 d일 (E) HH:mm", Locale.KOREA))
}

object MangoStore {
    private const val PREFS = "mango_alarm_settings"
    private const val KEY = "alarms_json_v3"

    fun load(context: Context): List<MangoAlarm> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY, "") ?: ""
        val out = mutableListOf<MangoAlarm>()
        if (raw.isNotEmpty()) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val days = mutableListOf<Int>()
                    val da = o.optJSONArray("days")
                    if (da != null) {
                        for (j in 0 until da.length()) days.add(da.getInt(j))
                    }
                    out.add(
                        MangoAlarm(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            hour = o.optInt("hour", 8),
                            minute = o.optInt("minute", 0),
                            label = o.optString("label", ""),
                            repeat = o.optString("repeat", "1회성"),
                            days = days,
                            date = o.optString("date", ""),
                            enabled = o.optBoolean("enabled", true),
                            soundMode = o.optString("soundMode", "alarm"),
                            soundName = o.optString("soundName", "기본 알람음"),
                            soundUri = o.optString("soundUri", ""),
                            volume = o.optInt("volume", 100),
                            snoozeMinutes = o.optInt("snoozeMinutes", 5),
                            special = o.optBoolean("special", false),
                            textColor = o.optInt("textColor", 0)
                        )
                    )
                }
            } catch (e: Exception) {
            }
        }
        if (out.isEmpty()) {
            out.addAll(defaultAlarms())
            save(context, out)
        }
        return out
    }

    fun save(context: Context, alarms: List<MangoAlarm>) {
        val arr = JSONArray()
        for (a in alarms) {
            val o = JSONObject()
            o.put("id", a.id)
            o.put("hour", a.hour)
            o.put("minute", a.minute)
            o.put("label", a.label)
            o.put("repeat", a.repeat)
            val da = JSONArray()
            for (d in a.days) da.put(d)
            o.put("days", da)
            o.put("date", a.date)
            o.put("enabled", a.enabled)
            o.put("soundMode", a.soundMode)
            o.put("soundName", a.soundName)
            o.put("soundUri", a.soundUri)
            o.put("volume", a.volume)
            o.put("snoozeMinutes", a.snoozeMinutes)
            o.put("special", a.special)
            o.put("textColor", a.textColor)
            arr.put(o)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }

    fun find(context: Context, id: String): MangoAlarm? = load(context).firstOrNull { it.id == id }

    private fun defaultAlarms(): List<MangoAlarm> = listOf(
        MangoAlarm(
            hour = 6, minute = 50, label = "기상 알람 · 망고 모닝",
            repeat = "평일", days = listOf(1, 2, 3, 4, 5),
            soundName = "기본 알람음", soundMode = "alarm", snoozeMinutes = 5
        ),
        MangoAlarm(
            hour = 12, minute = 30, label = "점심 약 먹기",
            repeat = "매일", days = emptyList(),
            soundName = "부드러운 차임벨 (Chime)", soundMode = "notification", snoozeMinutes = 3
        ),
        MangoAlarm(
            hour = 21, minute = 0, label = "운동장 5바퀴 뛰기",
            repeat = "요일지정", days = listOf(1, 3, 5),
            soundName = "모닝 벨 (Morning Bell)", soundMode = "ringtone", snoozeMinutes = 5
        )
    )
}

object MangoScheduler {
    private const val ACTION_RING = "com.mango.alarm.ACTION_RING"
    const val ACTION_PRE = "com.mango.alarm.ACTION_PRE"

    /** 임박 알림 시점 (알람 울림 몇 분 전) -> PendingIntent 구분용 offset */
    private val PRE_MINUTES = listOf(60, 30, 10)
    private val PRE_OFFSETS = listOf(2, 3, 4)

    private fun ringIntent(context: Context, alarmId: String, origMs: Long): Intent {
        val i = Intent(context, AlarmReceiver::class.java)
        i.action = ACTION_RING
        i.putExtra("alarm_id", alarmId)
        i.putExtra("orig_ms", origMs)
        return i
    }

    private fun flags(): Int =
        if (Build.VERSION.SDK_INT >= 23) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

    private fun pending(context: Context, alarmId: String, offset: Int, origMs: Long): PendingIntent {
        return PendingIntent.getBroadcast(context, alarmId.hashCode() + offset, ringIntent(context, alarmId, origMs), flags())
    }

    private fun prePending(context: Context, alarmId: String, index: Int, targetMs: Long): PendingIntent {
        val i = Intent(context, AlarmReceiver::class.java)
        i.action = ACTION_PRE
        i.putExtra("alarm_id", alarmId)
        i.putExtra("pre_minutes", PRE_MINUTES[index])
        i.putExtra("orig_ms", targetMs)
        return PendingIntent.getBroadcast(context, alarmId.hashCode() + PRE_OFFSETS[index], i, flags())
    }

    private fun setExact(am: AlarmManager, ms: Long, pi: PendingIntent) {
        try {
            if (Build.VERSION.SDK_INT >= 23) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, ms, pi)
            }
        } catch (e: Exception) {
            try {
                am.set(AlarmManager.RTC_WAKEUP, ms, pi)
            } catch (e2: Exception) {
            }
        }
    }

    fun schedule(context: Context, alarm: MangoAlarm) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pending(context, alarm.id, 0, 0L))
        for (k in PRE_MINUTES.indices) am.cancel(prePending(context, alarm.id, k, 0L))
        if (!alarm.enabled) return
        val target = nextTrigger(alarm, LocalDateTime.now()) ?: return
        val ms = target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        setExact(am, ms, pending(context, alarm.id, 0, ms))

        // 1시간 / 30분 / 10분 전 임박 알림 (기본 알람음 1회). 이미 지난 시점은 건너뜀.
        val nowMs = System.currentTimeMillis()
        for (k in PRE_MINUTES.indices) {
            val preMs = ms - PRE_MINUTES[k].toLong() * 60L * 1000L
            if (preMs > nowMs + 1000L) setExact(am, preMs, prePending(context, alarm.id, k, ms))
        }
    }

    /** origMs = 처음 등록한 알람 시각 (스누즈로 다시 울려도 원래 시각을 알려 주기 위해 전달) */
    fun scheduleSnooze(context: Context, alarm: MangoAlarm, minutes: Int, origMs: Long = 0L) {
        if (minutes <= 0) return
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val ms = System.currentTimeMillis() + minutes.toLong() * 60L * 1000L
        val orig = if (origMs > 0L) origMs else ringOrigTime(alarm, 0L).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        setExact(am, ms, pending(context, alarm.id, 1, orig))
    }

    fun cancel(context: Context, alarm: MangoAlarm) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pending(context, alarm.id, 0, 0L))
        am.cancel(pending(context, alarm.id, 1, 0L))
        for (k in PRE_MINUTES.indices) am.cancel(prePending(context, alarm.id, k, 0L))
    }

    fun rescheduleAll(context: Context, alarms: List<MangoAlarm>) {
        for (a in alarms) schedule(context, a)
    }
}
