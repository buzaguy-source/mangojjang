package com.mango.alarm

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime
import kotlinx.coroutines.delay

private val RingBg = Color(0xFF04070D)
private val RingCard = Color(0xFF111C2E)
private val RingLine = Color(0xFF22324D)
private val RingYellow = Color(0xFFF6C74B)
private val RingRed = Color(0xFFC0392B)
private val RingText = Color(0xFFEAF1FB)
private val RingMuted = Color(0xFF93A6C0)
private val RingSky = Color(0xFF7FD6FF)

/**
 * 알람이 울릴 때 잠금화면 위로 뜨는 전체화면 알람 화면.
 * 디자인은 사용자가 합격 판정한 "지정된 알람 시각 도달" 팝업과 같다.
 */
class AlarmRingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= 27) {
            try {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } catch (e: Exception) {
            }
        }
        try {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (Build.VERSION.SDK_INT < 27) {
                window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
            }
        } catch (e: Exception) {
        }

        val id = intent?.getStringExtra("alarm_id") ?: ""
        val labelExtra = intent?.getStringExtra("alarm_label") ?: ""
        val alarm = if (id.isNotEmpty()) MangoStore.find(this, id) else null
        val origMs = intent?.getLongExtra("orig_ms", 0L) ?: 0L

        setContent {
            RingScreen(this@AlarmRingActivity, id, alarm, labelExtra, origMs)
        }
    }
}

@Composable
private fun RingScreen(
    activity: ComponentActivity,
    alarmId: String,
    alarm: MangoAlarm?,
    labelExtra: String,
    origMs: Long
) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = LocalDateTime.now()
        }
    }

    val label = if (alarm != null && alarm.label.isNotEmpty()) {
        alarm.label
    } else if (labelExtra.isNotEmpty()) {
        labelExtra
    } else {
        "알람"
    }
    val snoozeDefault = if (alarm != null && alarm.snoozeMinutes > 0) alarm.snoozeMinutes else 5
    var snoozeDayText by remember { mutableStateOf(two(snoozeDefault / 1440)) }
    var snoozeHourText by remember { mutableStateOf(two((snoozeDefault % 1440) / 60)) }
    var snoozeMinText by remember { mutableStateOf(two(snoozeDefault % 60)) }
    val snoozeTotal = (snoozeDayText.toIntOrNull() ?: 0).coerceIn(0, 99) * 1440 +
        (snoozeHourText.toIntOrNull() ?: 0).coerceIn(0, 23) * 60 +
        (snoozeMinText.toIntOrNull() ?: 0).coerceIn(0, 59)
    val origTime = ringOrigTime(alarm, origMs)
    val snoozeMinutes = if (snoozeTotal > 0) snoozeTotal else snoozeDefault
    val soundLine = if (alarm != null) {
        "내장 사운드: " + alarm.soundName + " · 음량 " + alarm.volume + "%"
    } else {
        "기본 알람음"
    }

    Box(
        Modifier.fillMaxSize().background(RingBg),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(18.dp)
                .background(RingCard, RoundedCornerShape(21.dp))
                .border(1.dp, RingLine, RoundedCornerShape(21.dp))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF14304C), RoundedCornerShape(10.dp))
                    .padding(vertical = 10.dp, horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                // C : 처음 등록한 알람 시각 (스누즈로 다시 울려도 원래 등록 시각이 그대로 보임)
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = RingSky, fontWeight = FontWeight.Bold)) { append("알람 시각") }
                        append("   ")
                        withStyle(SpanStyle(color = RingYellow, fontWeight = FontWeight.Bold)) { append(ringOrigText(origTime)) }
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }
            Spacer(Modifier.height(16.dp))
            // D : 실제로 지금 울리는 시각 (앞에 자명종 아이콘)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Text("⏰", fontSize = 30.sp)
                Spacer(Modifier.width(8.dp))
                Text(
                    meridiemOfHour(now.hour) + " " + ringClockText(now),
                    color = RingYellow,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "[망고] " + label,
                color = RingText,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 3
            )
            Spacer(Modifier.height(8.dp))
            Text(
                soundLine,
                color = RingMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth()) {
                RingNumBox(Modifier.weight(1f), snoozeDayText, "일") { v -> snoozeDayText = v }
                Spacer(Modifier.width(8.dp))
                RingNumBox(Modifier.weight(1f), snoozeHourText, "시간") { v -> snoozeHourText = v }
                Spacer(Modifier.width(8.dp))
                RingNumBox(Modifier.weight(1f), snoozeMinText, "분") { v -> snoozeMinText = v }
            }
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(if (snoozeMinutes > 0) RingYellow else Color(0xFF33425C), RoundedCornerShape(12.dp))
                    .clickable {
                        sendRingAction(activity, AlarmNotify.ACTION_SNOOZE, alarmId, snoozeMinutes, origTime)
                        activity.finish()
                    }
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (snoozeMinutes > 0) snoozeSpanText(snoozeMinutes) + " 스누즈" else "스누즈 사용 안 함",
                    color = if (snoozeMinutes > 0) Color(0xFF201B05) else Color(0xFFCBD8EA),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(RingRed, RoundedCornerShape(12.dp))
                    .clickable {
                        sendRingAction(activity, AlarmNotify.ACTION_STOP, alarmId)
                        activity.finish()
                    }
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("알람 끄기", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun RingTileBox(modifier: Modifier, value: String, caption: String) {
    Column(
        modifier
            .background(Color(0xFF1B2A40), RoundedCornerShape(12.dp))
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = RingText, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(3.dp))
        Text(caption, color = RingMuted, fontSize = 12.sp)
    }
}

private fun ringClockText(now: LocalDateTime): String =
    two(hour12Of(now.hour)) + ":" + two(now.minute) + ":" + two(now.second)

private fun sendRingAction(
    activity: ComponentActivity,
    action: String,
    alarmId: String,
    snoozeMinutes: Int = 0,
    origTime: LocalDateTime? = null
) {
    try {
        val i = Intent(activity, AlarmActionReceiver::class.java)
        i.action = action
        i.putExtra("alarm_id", alarmId)
        i.putExtra("snooze_minutes", snoozeMinutes)
        if (origTime != null) {
            i.putExtra("orig_ms", origTime.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())
        }
        activity.sendBroadcast(i)
    } catch (e: Exception) {
    }
}

@Composable
private fun RingNumBox(modifier: Modifier, value: String, caption: String, onChange: (String) -> Unit) {
    Column(
        modifier
            .background(Color(0xFF1B2A40), RoundedCornerShape(12.dp))
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .width(60.dp)
                .background(Color.White, RoundedCornerShape(7.dp))
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            BasicTextField(
                value = value,
                onValueChange = { raw -> onChange(raw.filter { it.isDigit() }.take(2)) },
                textStyle = TextStyle(color = Color(0xFF10233C), fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                cursorBrush = SolidColor(RingYellow),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(caption, color = RingMuted, fontSize = 12.sp)
    }
}
