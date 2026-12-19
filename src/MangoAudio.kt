package com.mango.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri

/**
 * 알람 소리 / 미리듣기 재생기.
 * 같은 프로세스 안에서 하나만 재생되도록 막아 두 번 울리는 것을 방지한다.
 */
object RingAudio {
    private var player: MediaPlayer? = null

    var playing: Boolean = false
        private set

    fun play(context: Context, mode: String, uriString: String, volumePercent: Int) {
        stop()
        if (mode == "silent") return

        val uri: Uri? = when (mode) {
            "file" -> if (uriString.isNotEmpty()) Uri.parse(uriString) else null
            "notification" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            "ringtone" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            else -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        }
        if (uri == null) return

        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            mp.isLooping = true
            mp.setDataSource(context, uri)
            val v = volumePercent.coerceIn(0, 100) / 100f
            mp.setVolume(v, v)
            mp.prepare()
            mp.start()
            player = mp
            playing = true
        } catch (e: Exception) {
            stop()
        }
    }

    /**
     * 임박 알림용: 기본 알람음을 딱 1회만 짧게 울린다.
     * 진짜 알람이 울리는 중이면 건드리지 않는다. 최대 maxMs 안에 끝나고 onDone 이 호출된다.
     */
    fun playOnce(context: Context, maxMs: Long, onDone: () -> Unit) {
        if (playing) {
            onDone()
            return
        }
        var uri: Uri? = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        if (uri == null) {
            onDone()
            return
        }
        try {
            val mp = MediaPlayer()
            var finished = false
            val handler = android.os.Handler(android.os.Looper.getMainLooper())
            val finish = Runnable {
                if (!finished) {
                    finished = true
                    try { mp.stop() } catch (e: Exception) { }
                    try { mp.release() } catch (e: Exception) { }
                    onDone()
                }
            }
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            mp.isLooping = false
            mp.setDataSource(context, uri)
            mp.setOnCompletionListener {
                handler.removeCallbacks(finish)
                finish.run()
            }
            mp.setOnErrorListener { _, _, _ ->
                handler.removeCallbacks(finish)
                finish.run()
                true
            }
            mp.prepare()
            mp.start()
            handler.postDelayed(finish, maxMs)
        } catch (e: Exception) {
            onDone()
        }
    }

    fun stop() {
        val mp = player
        player = null
        playing = false
        if (mp != null) {
            try { mp.stop() } catch (e: Exception) { }
            try { mp.release() } catch (e: Exception) { }
        }
    }
}
