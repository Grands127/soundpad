package com.example.soundpad

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.io.File
import java.util.concurrent.Executors

/**
 * Движок воспроизведения.
 *
 * Без root звук в звонок не подмешивается: собеседник слышит его из динамика
 * через микрофон. Если подключены наушники, запускаются два плеера:
 * "для себя" (наушники) и "для собеседника" (динамик телефона).
 * Android не гарантирует такое разделение на всех устройствах.
 *
 * Режим звонка (MODE_IN_CALL / MODE_IN_COMMUNICATION) только читается:
 * им управляет приложение, которое ведёт звонок.
 */
class SoundEngine(private val context: Context, private val settings: Settings) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val shell = Executors.newSingleThreadExecutor()
    private val players = mutableListOf<Pair<MediaPlayer, LoudnessEnhancer?>>()
    private var generation = 0
    private var mixerOffCommand: String? = null

    fun callStatus(): String = when (audio.mode) {
        AudioManager.MODE_IN_CALL -> "Сотовый звонок"
        AudioManager.MODE_IN_COMMUNICATION -> "Голосовой чат (Discord, Telegram и т.п.)"
        else -> "Звонка нет"
    }

    fun play(file: File) {
        stop()
        vibrate()
        val id = generation
        if (settings.rootMode && audio.mode == AudioManager.MODE_IN_CALL) {
            val on = settings.rootOn
            mixerOffCommand = settings.rootOff
            shell.execute {
                val ok = su(on)
                main.post {
                    // Если за это время нажали "Стоп" или другой звук, ничего не делаем.
                    if (id == generation) {
                        // Команда не прошла: играем обычным способом.
                        if (ok) start(file, settings.lineVolume, null, settings.boost)
                        else startNormal(file)
                    }
                }
            }
        } else {
            startNormal(file)
        }
    }

    private fun startNormal(file: File) {
        val outputs = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val headset = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
        }
        val speaker = outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }

        if (headset != null && speaker != null) {
            start(file, settings.localVolume, headset, false)
            start(file, settings.lineVolume, speaker, settings.boost)
        } else {
            // Один динамик на двоих: берём большую из двух громкостей.
            start(file, maxOf(settings.localVolume, settings.lineVolume), speaker, settings.boost)
        }
    }

    private fun start(file: File, volume: Float, device: AudioDeviceInfo?, boost: Boolean) {
        if (volume <= 0f) return
        val player = MediaPlayer()
        var enhancer: LoudnessEnhancer? = null
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            player.setDataSource(file.absolutePath)
            player.prepare()
            if (device != null) player.setPreferredDevice(device)
            val gain = volume * volume // на слух ровнее, чем линейно
            player.setVolume(gain, gain)
            if (boost) {
                enhancer = runCatching {
                    LoudnessEnhancer(player.audioSessionId).apply {
                        setTargetGain(1200) // +12 дБ, возможны искажения
                        enabled = true
                    }
                }.getOrNull()
            }
            val entry = player to enhancer
            players += entry
            player.setOnCompletionListener {
                if (players.remove(entry)) release(entry)
                if (players.isEmpty()) restoreMixer()
            }
            player.start()
        } catch (e: Exception) {
            players.removeAll { it.first === player }
            enhancer?.release()
            player.release()
        }
    }

    fun stop() {
        generation++
        players.forEach(::release)
        players.clear()
        restoreMixer()
    }

    fun shutdown() {
        stop()
        shell.shutdown() // уже поставленные команды выполнятся
    }

    private fun release(entry: Pair<MediaPlayer, LoudnessEnhancer?>) {
        entry.second?.release()
        entry.first.release()
    }

    private fun restoreMixer() {
        val off = mixerOffCommand ?: return
        mixerOffCommand = null
        shell.execute { su(off) }
    }

    private fun su(command: String): Boolean = try {
        ProcessBuilder("su", "-c", command).start().waitFor() == 0
    } catch (e: Exception) {
        false
    }

    fun vibrate() {
        if (!settings.vibro) return
        val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
        if (!vibrator.hasVibrator()) return
        val amplitude = (settings.vibroPower * 255).toInt().coerceIn(1, 255)
        vibrator.vibrate(VibrationEffect.createOneShot(settings.vibroMs.toLong(), amplitude))
    }
}
