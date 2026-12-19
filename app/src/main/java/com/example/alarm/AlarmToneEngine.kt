package com.example.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

enum class AlarmAudioStatus(val label: String) {
    LOCKED("Locked"),
    PLAYING("Playing"),
    MUTED("Muted"),
}

/**
 * Plays WakePact's bundled WAV alarm tones (`res/raw/tone_*.wav`) or a user-uploaded
 * audio file saved inside app storage, with an in-memory PCM AudioTrack fallback so
 * alarm audio always plays cleanly and stops immediately on dismiss/preview stop.
 */
class AlarmToneEngine(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager: AudioManager? =
        appContext.getSystemService(AudioManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var loopingPlayer: MediaPlayer? = null
    private var loopingFallbackTrack: AudioTrack? = null
    private var previewPlayer: MediaPlayer? = null
    private var previewFallbackTrack: AudioTrack? = null
    private var testToneStopJob: Job? = null
    private var focusRequest: AudioFocusRequest? = null

    private var isLoopPlaying: Boolean = false
    private var activeToneId: String = AlarmToneCatalog.DEFAULT_TONE_ID
    private var activeCustomToneUri: String = ""

    private val _status = MutableStateFlow(AlarmAudioStatus.LOCKED)
    val status: StateFlow<AlarmAudioStatus> = _status.asStateFlow()

    private val _previewingToneId = MutableStateFlow<String?>(null)
    val previewingToneId: StateFlow<String?> = _previewingToneId.asStateFlow()

    private val fallbackChimeSamples: ShortArray by lazy {
        synthesizeFallbackChime(sampleRate = SAMPLE_RATE)
    }

    @Synchronized
    fun unlockAndCheckStatus(): AlarmAudioStatus {
        requestAudioFocus()
        val audible = isAnyOutputAudible()
        _status.value = when {
            isLoopPlaying && audible -> AlarmAudioStatus.PLAYING
            !audible -> AlarmAudioStatus.MUTED
            else -> AlarmAudioStatus.LOCKED
        }
        return _status.value
    }

    @Synchronized
    fun enableAudioFromUserTap(): AlarmAudioStatus {
        runCatching {
            val am = audioManager ?: return@runCatching
            val alarmVol = am.getStreamVolume(AudioManager.STREAM_ALARM)
            val alarmMax = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            if (alarmVol == 0 && alarmMax > 0) {
                am.setStreamVolume(
                    AudioManager.STREAM_ALARM,
                    (alarmMax * 0.6f).toInt().coerceAtLeast(1),
                    0,
                )
            }
            val musicVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val musicMax = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (musicVol == 0 && musicMax > 0 && am.getStreamVolume(AudioManager.STREAM_ALARM) == 0) {
                am.setStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    (musicMax * 0.6f).toInt().coerceAtLeast(1),
                    0,
                )
            }
        }
        requestAudioFocus()
        if (isLoopPlaying) {
            startLoopingAlarm(activeToneId, activeCustomToneUri)
        } else {
            playTestTone(activeToneId, activeCustomToneUri)
        }
        return _status.value
    }

    @Synchronized
    fun startLoopingAlarm(
        toneId: String = AlarmToneCatalog.DEFAULT_TONE_ID,
        customToneUri: String = "",
    ): AlarmAudioStatus {
        stopPreview()
        stopLoopOnly()
        activeToneId = toneId
        activeCustomToneUri = customToneUri
        requestAudioFocus()

        val usage = pickOutputUsage()
        val startedPlayer = tryStartMediaPlayer(
            toneId = toneId,
            customToneUri = customToneUri,
            usage = usage,
            looping = true,
        )

        if (startedPlayer != null) {
            loopingPlayer = startedPlayer
            isLoopPlaying = true
        } else {
            val track = tryStartFallbackTrack(usage = usage, looping = true)
            if (track != null) {
                loopingFallbackTrack = track
                isLoopPlaying = true
            } else {
                isLoopPlaying = false
            }
        }

        _status.value = when {
            !isLoopPlaying -> AlarmAudioStatus.LOCKED
            isAnyOutputAudible() -> AlarmAudioStatus.PLAYING
            else -> AlarmAudioStatus.MUTED
        }
        return _status.value
    }

    /**
     * Loops a selected alarm tone inside the Alarm Editor so users can compare tones live.
     */
    @Synchronized
    fun previewTone(toneId: String, customToneUri: String = ""): AlarmAudioStatus {
        stopPreview()
        requestAudioFocus()
        val usage = pickOutputUsage()
        val player = tryStartMediaPlayer(
            toneId = toneId,
            customToneUri = customToneUri,
            usage = usage,
            looping = true,
        )
        if (player != null) {
            previewPlayer = player
            _previewingToneId.value = toneId
            _status.value = if (isAnyOutputAudible()) AlarmAudioStatus.PLAYING else AlarmAudioStatus.MUTED
        } else {
            val track = tryStartFallbackTrack(usage = usage, looping = true)
            if (track != null) {
                previewFallbackTrack = track
                _previewingToneId.value = toneId
                _status.value = if (isAnyOutputAudible()) AlarmAudioStatus.PLAYING else AlarmAudioStatus.MUTED
            }
        }
        return _status.value
    }

    @Synchronized
    fun stopPreview() {
        testToneStopJob?.cancel()
        testToneStopJob = null
        val mp = previewPlayer
        previewPlayer = null
        if (mp != null) {
            runCatching { mp.stop() }
            runCatching { mp.release() }
        }
        val track = previewFallbackTrack
        previewFallbackTrack = null
        if (track != null) {
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.stop() }
            runCatching { track.release() }
        }
        _previewingToneId.value = null
        if (!isLoopPlaying) {
            _status.value = if (isAnyOutputAudible()) AlarmAudioStatus.LOCKED else AlarmAudioStatus.MUTED
        }
    }

    @Synchronized
    fun playTestTone(
        toneId: String = activeToneId,
        customToneUri: String = activeCustomToneUri,
    ): AlarmAudioStatus {
        requestAudioFocus()
        if (isLoopPlaying) {
            _status.value = if (isAnyOutputAudible()) AlarmAudioStatus.PLAYING else AlarmAudioStatus.MUTED
            return _status.value
        }

        stopPreview()
        val usage = pickOutputUsage()
        val player = tryStartMediaPlayer(
            toneId = toneId,
            customToneUri = customToneUri,
            usage = usage,
            looping = false,
        )
        if (player != null) {
            previewPlayer = player
            _previewingToneId.value = toneId
            player.setOnCompletionListener {
                stopPreview()
            }
            _status.value = if (isAnyOutputAudible()) AlarmAudioStatus.PLAYING else AlarmAudioStatus.MUTED
            // Safety auto-stop if a custom uploaded file is very long
            testToneStopJob = scope.launch {
                delay(4000L)
                stopPreview()
            }
        } else {
            val track = tryStartFallbackTrack(usage = usage, looping = false)
            if (track != null) {
                previewFallbackTrack = track
                _previewingToneId.value = toneId
                _status.value = if (isAnyOutputAudible()) AlarmAudioStatus.PLAYING else AlarmAudioStatus.MUTED
                testToneStopJob = scope.launch {
                    val ms = (fallbackChimeSamples.size * 1000L) / SAMPLE_RATE + 100L
                    delay(ms)
                    stopPreview()
                }
            }
        }
        return _status.value
    }

    @Synchronized
    fun stopAll() {
        isLoopPlaying = false
        stopLoopOnly()
        stopPreview()
        abandonAudioFocus()
        _status.value = if (isAnyOutputAudible()) AlarmAudioStatus.LOCKED else AlarmAudioStatus.MUTED
    }

    private fun stopLoopOnly() {
        val mp = loopingPlayer
        loopingPlayer = null
        if (mp != null) {
            runCatching { mp.stop() }
            runCatching { mp.release() }
        }
        val track = loopingFallbackTrack
        loopingFallbackTrack = null
        if (track != null) {
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    private fun tryStartMediaPlayer(
        toneId: String,
        customToneUri: String,
        usage: Int,
        looping: Boolean,
    ): MediaPlayer? {
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        // 1. Try custom uploaded audio file if selected and present
        if (toneId == AlarmToneCatalog.TONE_CUSTOM && customToneUri.isNotBlank()) {
            val customPlayer = runCatching {
                val uri = Uri.parse(customToneUri)
                MediaPlayer().apply {
                    setAudioAttributes(audioAttrs)
                    if (customToneUri.startsWith("file://")) {
                        val path = uri.path
                        if (path.isNullOrBlank() || !File(path).exists()) {
                            release()
                            return@runCatching null
                        }
                        setDataSource(path)
                    } else {
                        setDataSource(appContext, uri)
                    }
                    isLooping = looping
                    prepare()
                    start()
                }
            }.getOrNull()
            if (customPlayer != null) return customPlayer
        }

        // 2. Play bundled res/raw WAV tone
        val rawResId = AlarmToneCatalog.rawResForTone(toneId)
        return runCatching {
            val afd = appContext.resources.openRawResourceFd(rawResId) ?: return@runCatching null
            val mp = MediaPlayer()
            try {
                mp.setAudioAttributes(audioAttrs)
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                mp.isLooping = looping
                mp.prepare()
                mp.start()
                mp
            } catch (ex: Exception) {
                runCatching { mp.release() }
                throw ex
            } finally {
                runCatching { afd.close() }
            }
        }.getOrNull()
    }

    private fun tryStartFallbackTrack(usage: Int, looping: Boolean): AudioTrack? {
        return runCatching {
            val bufferSizeBytes = fallbackChimeSamples.size * 2
            val attributes = AudioAttributes.Builder()
                .setUsage(usage)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            val track = AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferSizeBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(fallbackChimeSamples, 0, fallbackChimeSamples.size)
            if (looping) {
                track.setLoopPoints(0, fallbackChimeSamples.size, -1)
            }
            track.setVolume(AudioTrack.getMaxVolume())
            track.play()
            track
        }.getOrNull()
    }

    private fun pickOutputUsage(): Int {
        val am = audioManager ?: return AudioAttributes.USAGE_ALARM
        return if (am.getStreamVolume(AudioManager.STREAM_ALARM) > 0) {
            AudioAttributes.USAGE_ALARM
        } else {
            AudioAttributes.USAGE_MEDIA
        }
    }

    private fun isAnyOutputAudible(): Boolean {
        val am = audioManager ?: return true
        return am.getStreamVolume(AudioManager.STREAM_ALARM) > 0 ||
            am.getStreamVolume(AudioManager.STREAM_MUSIC) > 0
    }

    @Suppress("DEPRECATION")
    private fun requestAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(pickOutputUsage())
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener { }
                    .build()
                focusRequest = req
                am.requestAudioFocus(req)
            } else {
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_ALARM,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                am.abandonAudioFocus(null)
            }
        }
    }

    private fun synthesizeFallbackChime(sampleRate: Int): ShortArray {
        val totalSamples = (sampleRate * 1.5).toInt()
        val out = ShortArray(totalSamples)
        listOf(0.0 to 880.0, 0.25 to 1174.66, 0.50 to 1318.51).forEach { (startSec, freqHz) ->
            val startIndex = (startSec * sampleRate).toInt()
            val count = (0.20 * sampleRate).toInt()
            val fade = (0.015 * sampleRate).toInt().coerceAtLeast(1)
            for (i in 0 until count) {
                val idx = startIndex + i
                if (idx >= out.size) break
                val t = i.toDouble() / sampleRate
                val env = (minOf(1.0, i.toDouble() / fade) * minOf(1.0, (count - i).toDouble() / fade))
                val sample = sin(2.0 * PI * freqHz * t) * 0.72 * env * Short.MAX_VALUE
                out[idx] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }
        return out
    }

    companion object {
        private const val SAMPLE_RATE = 44100
    }
}
