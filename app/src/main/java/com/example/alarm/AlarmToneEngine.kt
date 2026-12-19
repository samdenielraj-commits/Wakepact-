package com.example.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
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
import kotlin.math.PI
import kotlin.math.sin

enum class AlarmAudioStatus(val label: String) {
    LOCKED("Locked"),
    PLAYING("Playing"),
    MUTED("Muted"),
}

/**
 * Self-contained PCM alarm chime synthesizer using Android AudioTrack
 * (native equivalent of Web Audio OscillatorNode + GainNode).
 * Generates a crisp looping harmonic beep/chime in memory with zero external
 * audio files or URLs that can fail or 404.
 */
class AlarmToneEngine(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager: AudioManager? =
        appContext.getSystemService(AudioManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var loopingTrack: AudioTrack? = null
    private var testToneTrack: AudioTrack? = null
    private var testToneStopJob: Job? = null
    private var focusRequest: AudioFocusRequest? = null
    private var unlockedByUser: Boolean = false
    private var isLoopPlaying: Boolean = false

    private val _status = MutableStateFlow(AlarmAudioStatus.LOCKED)
    val status: StateFlow<AlarmAudioStatus> = _status.asStateFlow()

    private val alarmSamples: ShortArray by lazy {
        synthesizeChimeLoop(sampleRate = SAMPLE_RATE)
    }

    private val singleChimeSamples: ShortArray by lazy {
        synthesizeSingleTestChime(sampleRate = SAMPLE_RATE)
    }

    /**
     * Call synchronously inside user tap handlers (Test Alarm, Enable Audio, Test Tone)
     * to acquire audio focus, verify output stream volume, and pre-build the AudioTrack.
     */
    @Synchronized
    fun unlockAndCheckStatus(): AlarmAudioStatus {
        unlockedByUser = true
        requestAudioFocus()
        val computed = when {
            isLoopPlaying && isAnyOutputAudible() -> AlarmAudioStatus.PLAYING
            !isAnyOutputAudible() -> AlarmAudioStatus.MUTED
            else -> AlarmAudioStatus.LOCKED
        }
        if (isLoopPlaying) {
            _status.value = computed
        } else if (!isAnyOutputAudible()) {
            _status.value = AlarmAudioStatus.MUTED
        } else {
            _status.value = AlarmAudioStatus.LOCKED
        }
        return _status.value
    }

    @Synchronized
    fun isStreamMuted(): Boolean = !isAnyOutputAudible()

    /**
     * Called inside user tap handler when the user explicitly taps Enable Audio / Unmute.
     * Gently lifts a zeroed alarm stream to a clear audible level if permitted by the OS.
     */
    @Synchronized
    fun enableAudioFromUserTap(): AlarmAudioStatus {
        unlockedByUser = true
        runCatching {
            val am = audioManager ?: return@runCatching
            val alarmVol = am.getStreamVolume(AudioManager.STREAM_ALARM)
            val alarmMax = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            if (alarmVol == 0 && alarmMax > 0) {
                val target = (alarmMax * 0.6f).toInt().coerceAtLeast(1)
                am.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
            }
            val musicVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val musicMax = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (musicVol == 0 && musicMax > 0 && am.getStreamVolume(AudioManager.STREAM_ALARM) == 0) {
                val target = (musicMax * 0.6f).toInt().coerceAtLeast(1)
                am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
            }
        }
        requestAudioFocus()
        if (isLoopPlaying) {
            // Restart loop so it picks up the newly unmuted stream immediately
            startLoopingAlarm()
        } else {
            playTestTone()
        }
        return _status.value
    }

    @Synchronized
    fun startLoopingAlarm(): AlarmAudioStatus {
        stopTestTone()
        stopLoopTrackOnly()
        requestAudioFocus()

        val usage = pickOutputUsage()
        val built = try {
            createStaticLoopTrack(samples = alarmSamples, usage = usage)
        } catch (_: Exception) {
            null
        }

        if (built == null) {
            isLoopPlaying = false
            _status.value = AlarmAudioStatus.LOCKED
            return _status.value
        }

        return try {
            val frameCount = alarmSamples.size
            built.setLoopPoints(0, frameCount, -1)
            built.setVolume(AudioTrack.getMaxVolume())
            built.play()
            loopingTrack = built
            isLoopPlaying = true
            _status.value = if (isAnyOutputAudible()) {
                AlarmAudioStatus.PLAYING
            } else {
                AlarmAudioStatus.MUTED
            }
            _status.value
        } catch (_: Exception) {
            runCatching { built.release() }
            loopingTrack = null
            isLoopPlaying = false
            _status.value = AlarmAudioStatus.LOCKED
            _status.value
        }
    }

    @Synchronized
    fun playTestTone(): AlarmAudioStatus {
        unlockedByUser = true
        requestAudioFocus()

        // If the alarm loop is already actively playing, confirm status and return
        if (isLoopPlaying) {
            _status.value = if (isAnyOutputAudible()) {
                AlarmAudioStatus.PLAYING
            } else {
                AlarmAudioStatus.MUTED
            }
            return _status.value
        }

        stopTestTone()
        val usage = pickOutputUsage()
        val built = try {
            createStaticLoopTrack(samples = singleChimeSamples, usage = usage)
        } catch (_: Exception) {
            null
        }

        if (built == null) {
            _status.value = AlarmAudioStatus.LOCKED
            return _status.value
        }

        return try {
            built.setVolume(AudioTrack.getMaxVolume())
            built.play()
            testToneTrack = built
            val audible = isAnyOutputAudible()
            _status.value = if (audible) AlarmAudioStatus.PLAYING else AlarmAudioStatus.MUTED
            testToneStopJob = scope.launch {
                val durationMs = (singleChimeSamples.size * 1000L) / SAMPLE_RATE + 120L
                delay(durationMs)
                stopTestTone()
                if (!isLoopPlaying) {
                    _status.value = if (isAnyOutputAudible()) {
                        AlarmAudioStatus.LOCKED
                    } else {
                        AlarmAudioStatus.MUTED
                    }
                }
            }
            _status.value
        } catch (_: Exception) {
            runCatching { built.release() }
            testToneTrack = null
            _status.value = AlarmAudioStatus.LOCKED
            _status.value
        }
    }

    @Synchronized
    fun stopAll() {
        isLoopPlaying = false
        stopLoopTrackOnly()
        stopTestTone()
        abandonAudioFocus()
        _status.value = if (isAnyOutputAudible()) {
            AlarmAudioStatus.LOCKED
        } else {
            AlarmAudioStatus.MUTED
        }
    }

    private fun stopLoopTrackOnly() {
        val track = loopingTrack ?: return
        loopingTrack = null
        runCatching { track.pause() }
        runCatching { track.flush() }
        runCatching { track.stop() }
        runCatching { track.release() }
    }

    private fun stopTestTone() {
        testToneStopJob?.cancel()
        testToneStopJob = null
        val track = testToneTrack ?: return
        testToneTrack = null
        runCatching { track.pause() }
        runCatching { track.flush() }
        runCatching { track.stop() }
        runCatching { track.release() }
    }

    private fun pickOutputUsage(): Int {
        val am = audioManager ?: return AudioAttributes.USAGE_ALARM
        val alarmVol = am.getStreamVolume(AudioManager.STREAM_ALARM)
        return if (alarmVol > 0) {
            AudioAttributes.USAGE_ALARM
        } else {
            // Fall back to media stream if alarm volume is 0 so users still hear alerts
            AudioAttributes.USAGE_MEDIA
        }
    }

    private fun isAnyOutputAudible(): Boolean {
        val am = audioManager ?: return true
        val alarmVol = am.getStreamVolume(AudioManager.STREAM_ALARM)
        val musicVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return alarmVol > 0 || musicVol > 0
    }

    private fun createStaticLoopTrack(samples: ShortArray, usage: Int): AudioTrack {
        val bufferSizeBytes = samples.size * 2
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
        track.write(samples, 0, samples.size)
        return track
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

    /**
     * Synthesizes a 1.5s looping three-note wake-up chime (A5 -> D6 -> E6) with a warm
     * second harmonic and smooth gain envelope so there are zero clicks or harsh edges.
     */
    private fun synthesizeChimeLoop(sampleRate: Int): ShortArray {
        val totalDurationSec = 1.50
        val totalSamples = (sampleRate * totalDurationSec).toInt()
        val out = ShortArray(totalSamples)

        writeTone(out, sampleRate, startSec = 0.00, durationSec = 0.19, freqHz = 880.0, peakGain = 0.85)
        writeTone(out, sampleRate, startSec = 0.25, durationSec = 0.19, freqHz = 1174.66, peakGain = 0.90)
        writeTone(out, sampleRate, startSec = 0.50, durationSec = 0.28, freqHz = 1318.51, peakGain = 0.92)
        return out
    }

    private fun synthesizeSingleTestChime(sampleRate: Int): ShortArray {
        val totalDurationSec = 0.72
        val totalSamples = (sampleRate * totalDurationSec).toInt()
        val out = ShortArray(totalSamples)
        writeTone(out, sampleRate, startSec = 0.00, durationSec = 0.20, freqHz = 880.0, peakGain = 0.85)
        writeTone(out, sampleRate, startSec = 0.24, durationSec = 0.34, freqHz = 1174.66, peakGain = 0.90)
        return out
    }

    private fun writeTone(
        buffer: ShortArray,
        sampleRate: Int,
        startSec: Double,
        durationSec: Double,
        freqHz: Double,
        peakGain: Double,
    ) {
        val startIndex = (startSec * sampleRate).toInt().coerceAtLeast(0)
        val count = (durationSec * sampleRate).toInt()
        val fadeSamples = (0.018 * sampleRate).toInt().coerceAtLeast(1)

        for (i in 0 until count) {
            val idx = startIndex + i
            if (idx >= buffer.size) break
            val t = i.toDouble() / sampleRate.toDouble()

            val attack = if (i < fadeSamples) i.toDouble() / fadeSamples.toDouble() else 1.0
            val release = if (i > count - fadeSamples) {
                (count - i).toDouble() / fadeSamples.toDouble()
            } else 1.0
            val env = (attack * release).coerceIn(0.0, 1.0)

            val fundamental = sin(2.0 * PI * freqHz * t)
            val harmonic = sin(2.0 * PI * freqHz * 2.0 * t) * 0.22
            val mixed = (fundamental + harmonic) * peakGain * env
            val sample = (mixed * Short.MAX_VALUE * 0.78).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buffer[idx] = sample.toShort()
        }
    }

    companion object {
        private const val SAMPLE_RATE = 44100
    }
}
