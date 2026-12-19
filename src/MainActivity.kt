package com.mango.alarm

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

private val Bg = Color(0xFF070F1B)
private val CardBg = Color(0xFF111C2E)
private val CardBg2 = Color(0xFF17253A)
private val Line = Color(0xFF22324D)
private val Mint = Color(0xFFD9F3B8)
private val Yellow = Color(0xFFF6C74B)
private val Blue = Color(0xFF2F6FE4)
private val Red = Color(0xFFC0392B)
private val Teal = Color(0xFF38C7C7)
private val TextMain = Color(0xFFEAF1FB)
private val TextMuted = Color(0xFF93A6C0)
private val DeepField = Color(0xFF0B1524)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val ringId = intent?.getStringExtra("alarm_id") ?: ""
        val ringLabel = intent?.getStringExtra("alarm_label") ?: ""

        if (ringId.isNotEmpty()) {
            try {
                if (Build.VERSION.SDK_INT >= 27) {
                    setShowWhenLocked(true)
                    setTurnScreenOn(true)
                }
            } catch (e: Exception) {
            }
            try {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } catch (e: Exception) {
            }
        }

        if (Build.VERSION.SDK_INT >= 33) {
            try {
                requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 10)
            } catch (e: Exception) {
            }
        }

        setContent {
            MangoApp(this@MainActivity, ringId, ringLabel)
        }
    }
}

@Composable
private fun MangoApp(activity: ComponentActivity, ringId: String, ringLabel: String) {
    var alarms by remember { mutableStateOf(MangoStore.load(activity)) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    var showEditor by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(MangoAlarm()) }
    var ringVisible by remember { mutableStateOf(ringId.isNotEmpty()) }

    LaunchedEffect(Unit) {
        MangoScheduler.rescheduleAll(activity, alarms)
        while (true) {
            delay(1000)
            now = LocalDateTime.now()
        }
    }

    // 일반 알람 목록에는 [특정일 알람] 으로 만든 알람을 넣지 않는다.
    val generalAlarms = alarms.filter { !it.special }
    val specialAlarms = alarms.filter { it.special }
        .sortedBy { a -> nextTrigger(a, now)?.toString() ?: "9999-12-31T23:59:59" }
    val sorted = generalAlarms.sortedBy { a -> nextTrigger(a, now)?.toString() ?: "9999-12-31T23:59:59" }
    val ringAlarm = alarms.firstOrNull { it.id == ringId }
    val ringSnooze = if (ringAlarm != null) ringAlarm.snoozeMinutes else 5

    fun toggleAlarm(a: MangoAlarm) {
        val list = alarms.map { if (it.id == a.id) it.copy(enabled = !it.enabled) else it }
        alarms = list
        MangoStore.save(activity, list)
        MangoScheduler.rescheduleAll(activity, list)
    }

    fun deleteAlarm(a: MangoAlarm) {
        val list = alarms.filter { it.id != a.id }
        alarms = list
        MangoStore.save(activity, list)
        MangoScheduler.cancel(activity, a)
    }

    fun newDraft(special: Boolean) {
        val t = LocalDateTime.now().plusHours(1)
        draft = MangoAlarm(
            hour = t.hour,
            minute = t.minute,
            label = "",
            repeat = "1회성",
            date = LocalDate.now().toString(),
            soundMode = "alarm",
            soundName = "기본 알람음",
            snoozeMinutes = 5,
            special = special
        )
        showEditor = true
    }

    Box(Modifier.fillMaxSize().background(Bg)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp)) {
            TopTitle()
            Spacer(Modifier.height(10.dp))
            ClockCard(now)
            Spacer(Modifier.height(10.dp))
            SpecialArea(
                list = specialAlarms,
                now = now,
                onAdd = { newDraft(true) },
                onToggle = { a -> toggleAlarm(a) },
                onEdit = { a ->
                    draft = a
                    showEditor = true
                },
                onDelete = { a -> deleteAlarm(a) }
            )
            Spacer(Modifier.height(10.dp))
            NextCard(alarms, now)
            Spacer(Modifier.height(14.dp))
            ListHeader(generalAlarms.size) { newDraft(false) }
            Spacer(Modifier.height(8.dp))
            sorted.forEachIndexed { i, a ->
                AlarmRow(
                    index = i + 1,
                    alarm = a,
                    now = now,
                    onToggle = { toggleAlarm(a) },
                    onEdit = {
                        draft = a
                        showEditor = true
                    },
                    onDelete = { deleteAlarm(a) }
                )
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(24.dp))
        }

        if (showEditor) {
            AlarmEditor(
                activity = activity,
                initial = draft,
                onCancel = { showEditor = false },
                onSave = { updated ->
                    val list = alarms.toMutableList()
                    val idx = list.indexOfFirst { it.id == updated.id }
                    if (idx >= 0) list[idx] = updated else list.add(updated)
                    alarms = list
                    MangoStore.save(activity, list)
                    MangoScheduler.rescheduleAll(activity, list)
                    showEditor = false
                }
            )
        }

        if (ringVisible) {
            RingPanel(
                alarm = ringAlarm,
                label = ringLabel,
                now = now,
                snoozeMinutes = ringSnooze,
                onSnooze = {
                    val a = ringAlarm
                    val mins = if (a != null) a.snoozeMinutes else 5
                    RingAudio.stop()
                    cancelRingNotification(activity, ringId)
                    if (a != null && mins > 0) MangoScheduler.scheduleSnooze(activity, a, mins)
                    ringVisible = false
                    alarms = MangoStore.load(activity)
                },
                onOff = {
                    RingAudio.stop()
                    cancelRingNotification(activity, ringId)
                    ringVisible = false
                    alarms = MangoStore.load(activity)
                }
            )
        }
    }
}

private fun cancelRingNotification(context: Context, alarmId: String) {
    try {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(if (alarmId.isEmpty()) 1099 else alarmId.hashCode())
    } catch (e: Exception) {
    }
}

private fun clockText(now: LocalDateTime): String =
    two(hour12Of(now.hour)) + ":" + two(now.minute) + ":" + two(now.second)

private fun initialYearMonth(a: MangoAlarm): YearMonth {
    if (a.date.isNotEmpty()) {
        try {
            return YearMonth.from(LocalDate.parse(a.date))
        } catch (e: Exception) {
        }
    }
    return YearMonth.now()
}

private fun fileNameOf(context: Context, uri: Uri): String {
    var name = "선택한 파일"
    try {
        val c = context.contentResolver.query(uri, null, null, null, null)
        if (c != null) {
            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (c.moveToFirst() && idx >= 0) {
                val v = c.getString(idx)
                if (v != null && v.isNotEmpty()) name = v
            }
            c.close()
        }
    } catch (e: Exception) {
    }
    return name
}

@Composable
private fun TopTitle() {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "MANGO-JANG ALARM",
            color = TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        Text("KST · 망고짱 알람기", color = Color(0xFF5C718F), fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun ClockCard(now: LocalDateTime) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(CardBg, RoundedCornerShape(16.dp))
            .border(1.dp, Line, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(meridiemOfHour(now.hour), color = Yellow, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            Text(clockText(now), color = Yellow, fontSize = 36.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "한국 표준시(KST) · " + now.format(DateTimeFormatter.ofPattern("yyyy년 M월 d일 (E)", Locale.KOREA)),
            color = Yellow,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private val SpecialRed = Color(0xFFC0392B)
private val SpecialAreaBg = Color(0xFF0E1626)

private fun levelOf(secs: Long): Int = if (secs <= 600L) 2 else if (secs <= 1800L) 1 else 0

@Composable
private fun MiniAction(text: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .background(bg, RoundedCornerShape(5.dp))
            .border(1.dp, Line, RoundedCornerShape(5.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = fg, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * 특정일 알람 영역.
 * 빨간 [특정일 알람] 버튼을 누르면 알람 설정창이 뜨고, 거기서 만든 알람은 이 영역에만 표시된다.
 * 글자는 연두색(Mint), 남은 시간은 노란 황금색으로 오른쪽 끝선에 맞춰 표시한다.
 */
@Composable
private fun SpecialArea(
    list: List<MangoAlarm>,
    now: LocalDateTime,
    onAdd: () -> Unit,
    onToggle: (MangoAlarm) -> Unit,
    onEdit: (MangoAlarm) -> Unit,
    onDelete: (MangoAlarm) -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(SpecialAreaBg, RoundedCornerShape(10.dp))
            .border(1.dp, Line, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .background(SpecialRed, RoundedCornerShape(4.dp))
                    .clickable { onAdd() }
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text("특정일 알람", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                if (list.isEmpty()) "버튼을 눌러 특정일 알람을 추가하세요" else list.size.toString() + "건 · 임박순",
                color = TextMuted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        list.forEach { a ->
            Spacer(Modifier.height(8.dp))
            val t = nextTrigger(a, now)
            val nameColor = if (a.enabled) Mint else TextMuted
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (a.label.isEmpty()) "알람" else a.label,
                        color = nameColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        alarmDateText(a) + " " + meridiemText(a) + " " + timeText(a) + " · " + repeatLabel(a),
                        color = nameColor,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(6.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        if (t == null) "예약 없음" else compactRemain(t, now),
                        color = if (a.enabled) Yellow else TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(4.dp))
                    Row {
                        MiniAction(if (a.enabled) "ON" else "OFF", if (a.enabled) Blue else Color(0xFF2A3A55), Color.White) { onToggle(a) }
                        Spacer(Modifier.width(3.dp))
                        MiniAction("수정", CardBg2, TextMain) { onEdit(a) }
                        Spacer(Modifier.width(3.dp))
                        MiniAction("삭제", CardBg2, Color(0xFFE58B8B)) { onDelete(a) }
                    }
                }
            }
        }
    }
}

/**
 * 1시간 내 임박 알람 영역 (일반 알람 + 특정일 알람 모두 표시).
 *  - 30분 이내 : 남은시간 / 알람이름 주황색
 *  - 10분 이내 : 남은시간 / 알람이름 빨간색 + 끝에 ! 표
 * (임박 시점마다 기본 알람음이 1회 울리는 것은 AlarmReceiver 가 처리한다)
 */
@Composable
private fun NextCard(alarms: List<MangoAlarm>, now: LocalDateTime) {
    val soon = alarms.filter { it.enabled }
        .mapNotNull { a -> nextTrigger(a, now)?.let { t -> Pair(a, t) } }
        .filter { p -> Duration.between(now, p.second).seconds in 0L..3600L }
        .sortedBy { p -> p.second }
        .take(6)

    Column(
        Modifier
            .fillMaxWidth()
            .background(Mint, RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .background(Color(0xFFB7DBA0), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text("1시간 내 임박 알람", color = Color(0xFF1B3316), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            Text(soon.size.toString() + "건", color = Color(0xFF2C4027), fontSize = 10.sp)
        }
        Spacer(Modifier.height(10.dp))
        if (soon.isEmpty()) {
            Text("1시간 내 알람 없음", color = Color(0xFF22331E), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        } else {
            soon.forEach { p ->
                val a = p.first
                val t = p.second
                val secs = Duration.between(now, t).seconds
                val level = levelOf(secs)
                val name = if (a.label.isEmpty()) "알람" else a.label
                if (a.special) {
                    // 특정일 알람 : 어두운 바탕 줄 위에 연두색 글자 + 우측 정렬 노란 황금색 남은 시간
                    val nameColor = when (level) {
                        2 -> Color(0xFFFF5252)
                        1 -> Color(0xFFFFA726)
                        else -> Mint
                    }
                    val timeColor = if (level == 0) Yellow else nameColor
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF16241A), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            name,
                            color = nameColor,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            withinHourText(t, now) + (if (level == 2) " !" else ""),
                            color = timeColor,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                } else {
                    val c = when (level) {
                        2 -> Color(0xFFC62828)
                        1 -> Color(0xFFE65100)
                        else -> Color(0xFF14240F)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "- " + withinHourText(t, now) + " ",
                            color = c,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            name,
                            color = c,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (level == 2) {
                            Text(" !", color = c, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun ListHeader(count: Int, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "등록된 알람 (" + count + "개 · 현재 시각 기준 임박순)",
            color = Teal,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        Box(
            Modifier
                .background(Blue, RoundedCornerShape(8.dp))
                .clickable { onAdd() }
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text("+ 새 알람 추가", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AlarmRow(
    index: Int,
    alarm: MangoAlarm,
    now: LocalDateTime,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(CardBg, RoundedCornerShape(14.dp))
            .border(1.dp, Line, RoundedCornerShape(14.dp))
            .padding(10.dp)
    ) {
        Column(Modifier.width(88.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("#" + index, color = TextMuted, fontSize = 10.sp)
                Spacer(Modifier.width(4.dp))
                Text(
                    meridiemText(alarm) + " " + timeText(alarm),
                    color = if (alarm.enabled) Yellow else TextMuted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                val activeDays = if (alarm.repeat in REPEAT_WEEK_BASED) weekDaysOf(alarm) else alarm.days
                for (d in 1..7) {
                    val on = activeDays.contains(d)
                    Text(
                        WEEK_LETTERS[d - 1],
                        color = if (on) Color(0xFF0B1524) else Color(0xFF5C718F),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .weight(1f)
                            .background(if (on) Mint else Color(0xFF17253A), RoundedCornerShape(3.dp))
                            .padding(vertical = 2.dp)
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (alarm.label.isEmpty()) "알람" else alarm.label,
                color = if (alarm.textColor != 0) Color(alarm.textColor) else TextMain,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            alarmDateText(alarm),
                            color = Color(0xFF8FA8C8),
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            repeatLabel(alarm),
                            color = Color(0xFF9AE6B4),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    val t = nextTrigger(alarm, now)
                    Text(
                        if (t == null) "남은시간 - 예약 없음" else "남은시간 - " + remainingText(t, now),
                        color = Color(0xFF7FA6D6),
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.width(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SmallAction(if (alarm.enabled) "ON" else "OFF", if (alarm.enabled) Blue else Color(0xFF2A3A55), Color.White, onToggle)
                    Spacer(Modifier.width(4.dp))
                    SmallAction("수정", CardBg2, TextMain, onEdit)
                    Spacer(Modifier.width(4.dp))
                    SmallAction("삭제", CardBg2, Color(0xFFE58B8B), onDelete)
                }
            }
        }
    }
}

@Composable
private fun SmallAction(text: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .background(bg, RoundedCornerShape(6.dp))
            .border(1.dp, Line, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        color = Color(0xFF9FB4D0),
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 9.dp, bottom = 4.dp)
    )
}

@Composable
private fun MangoField(value: String, hint: String, onChange: (String) -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(DeepField, RoundedCornerShape(8.dp))
            .border(1.dp, Line, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        if (value.isEmpty()) {
            Text(hint, color = Color(0xFF55688A), fontSize = 13.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = TextMain, fontSize = 13.sp),
            cursorBrush = SolidColor(Yellow),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ChoiceChip(modifier: Modifier, label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier
            .height(38.dp)
            .background(if (selected) Blue else DeepField, RoundedCornerShape(8.dp))
            .border(1.dp, if (selected) Blue else Line, RoundedCornerShape(8.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) Color.White else TextMuted,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(30.dp).background(CardBg2, RoundedCornerShape(7.dp)).clickable { onMinus() },
                contentAlignment = Alignment.Center
            ) {
                Text("-", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(3.dp))
            Box(
                Modifier
                    .width(46.dp)
                    .height(38.dp)
                    .background(DeepField, RoundedCornerShape(7.dp))
                    .border(1.dp, Line, RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(value, color = TextMain, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(3.dp))
            Box(
                Modifier.size(30.dp).background(CardBg2, RoundedCornerShape(7.dp)).clickable { onPlus() },
                contentAlignment = Alignment.Center
            ) {
                Text("+", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(label, color = TextMuted, fontSize = 10.sp)
    }
}

@Composable
private fun DayChip(modifier: Modifier, label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier
            .height(30.dp)
            .background(if (selected) Blue else DeepField, RoundedCornerShape(6.dp))
            .border(1.dp, if (selected) Blue else Line, RoundedCornerShape(6.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) Color.White else TextMain, fontSize = 11.sp)
    }
}

@Composable
private fun SoundRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .background(DeepField, RoundedCornerShape(8.dp))
            .border(1.dp, if (selected) Blue else Line, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(14.dp)
                .background(if (selected) Blue else Color(0xFF24354F), RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(Modifier.size(5.dp).background(Color.White, RoundedCornerShape(3.dp))) { }
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(label, color = if (selected) Color.White else TextMuted, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun VolumeBar(value: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f)) {
            for (i in 1..10) {
                val on = value >= i * 10
                Box(
                    Modifier
                        .weight(1f)
                        .height(16.dp)
                        .padding(1.dp)
                        .background(if (on) Yellow else Color(0xFF24354F), RoundedCornerShape(3.dp))
                        .clickable { onChange(i * 10) }
                ) { }
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(value.toString() + "%", color = TextMain, fontSize = 11.sp)
    }
}

@Composable
private fun MonthCalendar(month: YearMonth, selected: String, onMonth: (YearMonth) -> Unit, onPick: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(DeepField, RoundedCornerShape(10.dp))
            .border(1.dp, Line, RoundedCornerShape(10.dp))
            .padding(8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .background(CardBg2, RoundedCornerShape(6.dp))
                    .clickable { onMonth(month.minusMonths(1)) }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text("< 이전", color = TextMain, fontSize = 10.sp)
            }
            Text(
                month.year.toString() + "년 " + month.monthValue + "월",
                color = Color(0xFFCFE0F5),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            Box(
                Modifier
                    .background(CardBg2, RoundedCornerShape(6.dp))
                    .clickable { onMonth(month.plusMonths(1)) }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text("다음 >", color = TextMain, fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            val names = listOf("월", "화", "수", "목", "금", "토", "일")
            names.forEach { d ->
                Text(
                    d,
                    color = Color(0xFF7F94B2),
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        val offset = month.atDay(1).dayOfWeek.value - 1
        val len = month.lengthOfMonth()
        val rows = (offset + len + 6) / 7
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (c in 0 until 7) {
                    val dayNum = r * 7 + c - offset + 1
                    Box(Modifier.weight(1f).padding(horizontal = 2.dp, vertical = 1.dp)) {
                        if (dayNum in 1..len) {
                            val ds = month.atDay(dayNum).toString()
                            val isSel = ds == selected
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(28.dp)
                                    .background(if (isSel) Blue else CardBg2, RoundedCornerShape(6.dp))
                                    .border(1.dp, if (isSel) Blue else Line, RoundedCornerShape(6.dp))
                                    .clickable { onPick(ds) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    dayNum.toString(),
                                    color = if (isSel) Color.White else TextMain,
                                    fontSize = 11.sp
                                )
                            }
                        } else {
                            Box(Modifier.fillMaxWidth().height(28.dp)) { }
                        }
                    }
                }
            }
        }
    }
}

private val TEXT_COLOR_CHOICES: List<Pair<String, Int>> = listOf(
    Pair("기본", 0),
    Pair("흰색", 0xFFFFFFFF.toInt()),
    Pair("노랑", 0xFFFFD54F.toInt()),
    Pair("주황", 0xFFFF9800.toInt()),
    Pair("빨강", 0xFFFF5252.toInt()),
    Pair("분홍", 0xFFFF80AB.toInt()),
    Pair("보라", 0xFFB388FF.toInt()),
    Pair("파랑", 0xFF64B5F6.toInt()),
    Pair("하늘", 0xFF4DD0E1.toInt()),
    Pair("초록", 0xFF69F0AE.toInt()),
    Pair("연두", 0xFFC5E1A5.toInt()),
    Pair("회색", 0xFFB0BEC5.toInt())
)

@Composable
private fun ColorSwatch(modifier: Modifier, name: String, argb: Int, selected: Boolean, onClick: () -> Unit) {
    Column(modifier.clickable { onClick() }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(26.dp)
                .background(if (argb == 0) TextMain else Color(argb), RoundedCornerShape(13.dp))
                .border(if (selected) 2.dp else 1.dp, if (selected) Color.White else Line, RoundedCornerShape(13.dp))
        ) { }
        Text(name, color = if (selected) Color.White else TextMuted, fontSize = 9.sp, maxLines = 1)
    }
}

@Composable
private fun AlarmEditor(
    activity: ComponentActivity,
    initial: MangoAlarm,
    onCancel: () -> Unit,
    onSave: (MangoAlarm) -> Unit
) {
    var draft by remember(initial.id) { mutableStateOf(initial) }
    var hourText by remember(initial.id) { mutableStateOf(two(hour12Of(initial.hour))) }
    var minuteText by remember(initial.id) { mutableStateOf(two(initial.minute)) }
    var calMonth by remember(initial.id) { mutableStateOf(initialYearMonth(initial)) }
    var showCal by remember(initial.id) { mutableStateOf(false) }
    var showColors by remember(initial.id) { mutableStateOf(false) }
    var snoozeDay by remember(initial.id) { mutableStateOf(two((initial.snoozeMinutes / 1440).coerceIn(0, 99))) }
    var snoozeHour by remember(initial.id) { mutableStateOf(two((initial.snoozeMinutes % 1440) / 60)) }
    var snoozeMin by remember(initial.id) { mutableStateOf(two(initial.snoozeMinutes % 60)) }

    val repOptions = listOf("1회성", "평일", "주말", "매일", "매주", "매월", "매년", "요일지정")
    val soundNames = listOf("기본 알람음", "부드러운 차임벨 (Chime)", "모닝 벨 (Morning Bell)", "무음")
    val soundModes = listOf("alarm", "notification", "ringtone", "silent")

    fun snoozeTotalOf(d: String, h: String, m: String): Int =
        (d.toIntOrNull() ?: 0).coerceIn(0, 99) * 1440 +
            (h.toIntOrNull() ?: 0).coerceIn(0, 23) * 60 +
            (m.toIntOrNull() ?: 0).coerceIn(0, 59)

    fun askList(title: String, items: List<String>, onPick: (Int) -> Unit) {
        try {
            val arr = Array<CharSequence>(items.size) { items[it] as CharSequence }
            android.app.AlertDialog.Builder(activity)
                .setTitle(title)
                .setItems(arr) { d, which ->
                    d.dismiss()
                    onPick(which)
                }
                .show()
        } catch (e: Exception) {
        }
    }

    // 반복 주기를 고르면 요일 버튼(4번)도 같이 선택 반전된다.
    fun pickRepeat(r: String) {
        val d = draft
        draft = when (r) {
            "1회성" -> d.copy(repeat = r, days = emptyList())
            "평일" -> d.copy(repeat = r, days = listOf(1, 2, 3, 4, 5))
            "주말" -> d.copy(repeat = r, days = listOf(6, 7))
            "매일" -> d.copy(repeat = r, days = listOf(1, 2, 3, 4, 5, 6, 7))
            "매주" -> {
                val wd = if (d.date.isNotEmpty()) {
                    try { LocalDate.parse(d.date).dayOfWeek.value } catch (e: Exception) { LocalDate.now().dayOfWeek.value }
                } else if (d.days.isNotEmpty()) {
                    d.days.sorted().first()
                } else {
                    LocalDate.now().dayOfWeek.value
                }
                d.copy(repeat = r, days = listOf(wd))
            }
            "매월", "매년" -> d.copy(
                repeat = r,
                days = emptyList(),
                date = if (d.date.isEmpty()) LocalDate.now().toString() else d.date
            )
            else -> d.copy(repeat = r)
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                activity.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) {
            }
            draft = draft.copy(soundMode = "file", soundUri = uri.toString(), soundName = fileNameOf(activity, uri))
        }
    }

    BackHandler {
        RingAudio.stop()
        onCancel()
    }

    Box(Modifier.fillMaxSize().background(Color(0xF20A1220))) {
        Column(
            Modifier
                .fillMaxSize()
                .background(CardBg, RoundedCornerShape(18.dp))
                .border(1.dp, Line, RoundedCornerShape(18.dp))
        ) {
            // 위쪽 [알람 설정 / 닫기] 줄은 없앴고, 아래 설정 항목들이 그 자리까지 올라왔다.
            // 취소/저장 버튼은 화면 맨 아래에 고정해서 달력을 펼쳐도 항상 보인다.
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 14.dp, end = 14.dp, top = 4.dp)
            ) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (draft.special) "1. 특정일 알람 이름 / 메모" else "1. 알람 이름 / 메모",
                        color = Color(0xFF9FB4D0),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        Modifier
                            .background(CardBg2, RoundedCornerShape(6.dp))
                            .border(1.dp, if (showColors) Yellow else Color(0xFFCFE0F5), RoundedCornerShape(6.dp))
                            .clickable { showColors = !showColors }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(12.dp)
                                .background(if (draft.textColor == 0) TextMain else Color(draft.textColor), RoundedCornerShape(6.dp))
                        ) { }
                        Spacer(Modifier.width(5.dp))
                        Text("글자색", color = TextMain, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.White, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    if (draft.label.isEmpty()) {
                        Text("알람 이름을 입력하세요", color = Color(0xFF8A9AB0), fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = draft.label,
                        onValueChange = { draft = draft.copy(label = it) },
                        textStyle = TextStyle(color = Color(0xFF0B1524), fontSize = 14.sp, fontWeight = FontWeight.Bold),
                        cursorBrush = SolidColor(Blue),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (showColors) {
                    Spacer(Modifier.height(6.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(DeepField, RoundedCornerShape(10.dp))
                            .border(1.dp, Line, RoundedCornerShape(10.dp))
                            .padding(8.dp)
                    ) {
                        Text(
                            "미리보기 : " + (if (draft.label.isEmpty()) "알람 이름" else draft.label),
                            color = if (draft.textColor == 0) TextMain else Color(draft.textColor),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(6.dp))
                        for (rowIdx in 0..1) {
                            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                                for (c in 0..5) {
                                    val item = TEXT_COLOR_CHOICES[rowIdx * 6 + c]
                                    ColorSwatch(Modifier.weight(1f), item.first, item.second, draft.textColor == item.second) {
                                        draft = draft.copy(textColor = item.second)
                                    }
                                }
                            }
                        }
                    }
                }

                SectionTitle("2. 알람 시각 (오전/오후 버튼 · 숫자 직접 입력)")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .background(Blue, RoundedCornerShape(8.dp))
                            .clickable {
                                val isPm = draft.hour >= 12
                                val h12 = hour12Of(draft.hour)
                                draft = draft.copy(hour = combine12(h12, !isPm))
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(meridiemOfHour(draft.hour), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(8.dp))
                    NumField(hourText) { v ->
                        hourText = v
                        val h = v.toIntOrNull()
                        if (h != null && h in 1..12) draft = draft.copy(hour = combine12(h, draft.hour >= 12))
                    }
                    Text(" 시", color = TextMuted, fontSize = 12.sp)
                    Spacer(Modifier.width(8.dp))
                    NumField(minuteText) { v ->
                        minuteText = v
                        val m = v.toIntOrNull()
                        if (m != null && m in 0..59) draft = draft.copy(minute = m)
                    }
                    Text(" 분", color = TextMuted, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    Text("숫자 직접 입력", color = TextMuted, fontSize = 10.sp)
                }

                SectionTitle("3. 특정 날짜")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        draftDateLabel(draft.date),
                        color = Color(0xFFCFE0F5),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        Modifier
                            .background(CardBg2, RoundedCornerShape(6.dp))
                            .clickable { showCal = !showCal }
                            .padding(horizontal = 9.dp, vertical = 6.dp)
                    ) {
                        Text(if (showCal) "달력 접기" else "달력 열기", color = TextMuted, fontSize = 11.sp)
                    }
                    if (draft.date.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            Modifier
                                .background(CardBg2, RoundedCornerShape(6.dp))
                                .clickable { draft = draft.copy(date = "") }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            Text("해제", color = Color(0xFFE58B8B), fontSize = 11.sp)
                        }
                    }
                }
                if (showCal) {
                    Spacer(Modifier.height(6.dp))
                    MonthCalendar(calMonth, draft.date, { m -> calMonth = m }, { ds -> draft = draft.copy(date = ds) })
                }

                SectionTitle("4. 요일 선택 (월 ~ 일)")
                Row(Modifier.fillMaxWidth()) {
                    val names = listOf("월", "화", "수", "목", "금", "토", "일")
                    names.forEachIndexed { i, n ->
                        DayChip(Modifier.weight(1f), n, draft.days.contains(i + 1)) {
                            val d = i + 1
                            val newDays = if (draft.days.contains(d)) draft.days.filter { it != d } else draft.days + d
                            draft = draft.copy(days = newDays, repeat = if (newDays.isEmpty()) "1회성" else "요일지정")
                        }
                        if (i < 6) Spacer(Modifier.width(3.dp))
                    }
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text(
                        "5. 반복 주기",
                        color = Color(0xFF9FB4D0),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(0.8f).padding(top = 9.dp, bottom = 4.dp)
                    )
                    Text(
                        "6. 예비 알람 (스누즈)",
                        color = Yellow,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.weight(1.2f).padding(start = 14.dp, top = 9.dp, bottom = 4.dp)
                    )
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Selector(Modifier.weight(0.8f), draft.repeat) {
                        askList("반복 주기", repOptions) { i -> pickRepeat(repOptions[i]) }
                    }
                    Spacer(Modifier.width(6.dp))
                    Row(Modifier.weight(1.2f), verticalAlignment = Alignment.CenterVertically) {
                        NumField(snoozeDay, 40.dp) { v ->
                            snoozeDay = v
                            draft = draft.copy(snoozeMinutes = snoozeTotalOf(v, snoozeHour, snoozeMin))
                        }
                        Text("일", color = TextMuted, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 2.dp))
                        NumField(snoozeHour, 40.dp) { v ->
                            snoozeHour = v
                            draft = draft.copy(snoozeMinutes = snoozeTotalOf(snoozeDay, v, snoozeMin))
                        }
                        Text("시간", color = TextMuted, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 2.dp))
                        NumField(snoozeMin, 40.dp) { v ->
                            snoozeMin = v
                            draft = draft.copy(snoozeMinutes = snoozeTotalOf(snoozeDay, snoozeHour, v))
                        }
                        Text("분", color = TextMuted, fontSize = 11.sp, modifier = Modifier.padding(start = 2.dp))
                    }
                }

                SectionTitle("7. 알람 사운드 (내장 선택 / MP3·WAV 파일)")
                Selector(Modifier.fillMaxWidth(), if (draft.soundName.isEmpty()) "사운드 선택" else draft.soundName) {
                    askList("내장 사운드", soundNames) { i ->
                        draft = draft.copy(soundMode = soundModes[i], soundUri = "", soundName = soundNames[i])
                    }
                }
                Spacer(Modifier.height(6.dp))
                // 미리듣기 / 정지는 왼쪽, 파일 찾기는 가장 오른쪽 (위 선택창의 오른쪽 끝선에 맞춤)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .background(Color(0xFF1F7A4C), RoundedCornerShape(8.dp))
                            .clickable {
                                RingAudio.play(activity, draft.soundMode, draft.soundUri, draft.volume)
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text("미리듣기", color = Color.White, fontSize = 11.sp)
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .background(Color(0xFF8E2B2B), RoundedCornerShape(8.dp))
                            .clickable { RingAudio.stop() }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text("정지", color = Color.White, fontSize = 11.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier
                            .background(Blue, RoundedCornerShape(8.dp))
                            .clickable { picker.launch(arrayOf("*/*")) }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text("파일 찾기", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (draft.soundMode == "file") {
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "선택한 파일: " + draft.soundName,
                        color = Color(0xFFCFE0F5),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(6.dp))
                VolumeBar(draft.volume) { v -> draft = draft.copy(volume = v) }
                Spacer(Modifier.height(6.dp))
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 10.dp)
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .background(CardBg2, RoundedCornerShape(8.dp))
                        .clickable {
                            RingAudio.stop()
                            onCancel()
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("취소", color = TextMuted, fontSize = 13.sp)
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .weight(1f)
                        .background(Blue, RoundedCornerShape(8.dp))
                        .clickable {
                            RingAudio.stop()
                            var out = draft
                            val hh = hourText.toIntOrNull()
                            if (hh != null && hh in 1..12) out = out.copy(hour = combine12(hh, out.hour >= 12))
                            val mm = minuteText.toIntOrNull()
                            if (mm != null && mm in 0..59) out = out.copy(minute = mm)
                            out = out.copy(snoozeMinutes = snoozeTotalOf(snoozeDay, snoozeHour, snoozeMin))
                            onSave(out)
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("저장하기", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun NumField(value: String, width: androidx.compose.ui.unit.Dp = 46.dp, onChange: (String) -> Unit) {
    Box(
        Modifier
            .width(width)
            .background(Color.White, RoundedCornerShape(6.dp))
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicTextField(
            value = value,
            onValueChange = { raw -> onChange(raw.filter { it.isDigit() }.take(2)) },
            textStyle = TextStyle(
                color = Color(0xFF0B1524),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            ),
            cursorBrush = SolidColor(Blue),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun Selector(modifier: Modifier, value: String, onClick: () -> Unit) {
    Row(
        modifier
            .background(DeepField, RoundedCornerShape(8.dp))
            .border(1.dp, Line, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            value,
            color = Color(0xFFCFE0F5),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text("▼", color = TextMuted, fontSize = 10.sp)
    }
}

@Composable
private fun RingTile(modifier: Modifier, value: String, caption: String) {
    Column(
        modifier
            .background(Color(0xFF1B2A40), RoundedCornerShape(12.dp))
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(caption, color = TextMuted, fontSize = 11.sp)
    }
}

@Composable
private fun RingPanel(
    alarm: MangoAlarm?,
    label: String,
    now: LocalDateTime,
    snoozeMinutes: Int,
    onSnooze: () -> Unit,
    onOff: () -> Unit
) {
    Box(
        Modifier.fillMaxSize().background(Color(0xF203060C)).clickable { },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(18.dp)
                .background(CardBg, RoundedCornerShape(20.dp))
                .border(1.dp, Line, RoundedCornerShape(20.dp))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF14304C), RoundedCornerShape(10.dp))
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = Color(0xFF7FD6FF), fontWeight = FontWeight.Bold)) { append("알람 시각") }
                        append("   ")
                        withStyle(SpanStyle(color = Yellow, fontWeight = FontWeight.Bold)) {
                            append(ringOrigText(ringOrigTime(alarm, 0L)))
                        }
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("⏰", fontSize = 28.sp)
                Spacer(Modifier.width(8.dp))
                Text(
                    meridiemOfHour(now.hour) + " " + clockText(now),
                    color = Yellow,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "[망고] " + (if (label.isNotEmpty()) label else "알람"),
                color = TextMain,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "사운드: " + (if (alarm != null) alarm.soundName else "기본 알람음") +
                    " · 음량 " + (if (alarm != null) alarm.volume else 100) + "%",
                color = TextMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                RingTile(Modifier.weight(1f), if (alarm != null) timeText(alarm) else "--:--", "알람 시각")
                Spacer(Modifier.width(8.dp))
                RingTile(
                    Modifier.weight(1f),
                    if (snoozeMinutes > 0) snoozeSpanText(snoozeMinutes) else "--",
                    if (snoozeMinutes > 0) "스누즈" else "스누즈 없음"
                )
            }
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(if (snoozeMinutes > 0) Yellow else Color(0xFF33425C), RoundedCornerShape(12.dp))
                    .clickable { onSnooze() }
                    .padding(vertical = 15.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (snoozeMinutes > 0) snoozeSpanText(snoozeMinutes) + " 스누즈" else "스누즈 사용 안 함",
                    color = if (snoozeMinutes > 0) Color(0xFF201B05) else Color(0xFFCBD8EA),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Red, RoundedCornerShape(12.dp))
                    .clickable { onOff() }
                    .padding(vertical = 15.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("알람 끄기", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private val WEEK_LETTERS = listOf("월", "화", "수", "목", "금", "토", "일")

private fun draftDateLabel(date: String): String {
    if (date.isEmpty()) return "지정 안 함 (요일 / 주기 반복)"
    return try {
        LocalDate.parse(date).format(DateTimeFormatter.ofPattern("yyyy년 M월 d일 (E)", Locale.KOREA))
    } catch (e: Exception) {
        date
    }
}

private fun alarmDateText(a: MangoAlarm): String {
    if (a.date.isNotEmpty()) {
        return try {
            LocalDate.parse(a.date).format(DateTimeFormatter.ofPattern("yyyy년 M월 d일 (E)", Locale.KOREA))
        } catch (e: Exception) {
            a.date
        }
    }
    val t = nextTrigger(a, LocalDateTime.now()) ?: return "날짜 없음"
    return try {
        t.toLocalDate().format(DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREA))
    } catch (e: Exception) {
        "날짜 없음"
    }
}

private fun repeatLabel(a: MangoAlarm): String {
    if (a.repeat == "요일지정") {
        val set = a.days.toSet()
        if (set.isEmpty()) return "요일 미지정"
        if (set == setOf(1, 2, 3, 4, 5)) return "평일"
        if (set == setOf(6, 7)) return "주말"
        if (set.size == 7) return "매일"
        return "매주"
    }
    return a.repeat
}

private fun compactRemain(target: LocalDateTime, now: LocalDateTime): String {
    val secs = Duration.between(now, target).seconds
    if (secs <= 0L) return "곧 울림"
    val d = (secs / 86400L).toInt()
    val h = ((secs % 86400L) / 3600L).toInt()
    val m = ((secs % 3600L) / 60L).toInt()
    val sec = (secs % 60L).toInt()
    val sb = StringBuilder()
    if (d > 0) sb.append(d).append("일")
    if (d > 0 || h > 0) sb.append(two(h)).append("시")
    sb.append(two(m)).append("분").append(two(sec)).append("초")
    return sb.toString()
}

private fun withinHourText(target: LocalDateTime, now: LocalDateTime): String {
    val raw = Duration.between(now, target).seconds
    val secs = if (raw < 0L) 0L else raw
    val m = (secs / 60L).toInt()
    val sec = (secs % 60L).toInt()
    return two(m) + "분 " + two(sec) + "초"
}
