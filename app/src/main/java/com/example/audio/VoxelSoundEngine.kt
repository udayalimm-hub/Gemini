package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class VoxelSoundEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    var enabled: Boolean = true

    fun playPlaceBlock() {
        if (!enabled) return
        playTone(startHz = 210.0, endHz = 340.0, durationMs = 75, gain = 0.28)
    }

    fun playBreakBlock() {
        if (!enabled) return
        playTone(startHz = 290.0, endHz = 110.0, durationMs = 95, gain = 0.30)
    }

    fun playSculptReady() {
        if (!enabled) return
        scope.launch {
            playToneSync(440.0, 520.0, 90, 0.22)
            playToneSync(587.3, 660.0, 110, 0.24)
            playToneSync(784.0, 880.0, 150, 0.24)
        }
    }

    fun playTap() {
        if (!enabled) return
        playTone(startHz = 520.0, endHz = 620.0, durationMs = 45, gain = 0.14)
    }

    private fun playTone(startHz: Double, endHz: Double, durationMs: Int, gain: Double) {
        scope.launch {
            playToneSync(startHz, endHz, durationMs, gain)
        }
    }

    private fun playToneSync(startHz: Double, endHz: Double, durationMs: Int, gain: Double) {
        val sampleRate = 22050
        val count = (sampleRate * durationMs) / 1000
        if (count <= 0) return
        val buffer = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val freq = startHz + (endHz - startHz) * t
            phase += 2.0 * PI * freq / sampleRate
            val env = exp(-t * 4.5)
            val sample = (sin(phase) * env * gain * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buffer[i] = sample.toShort()
        }
        runCatching {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(buffer.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(buffer, 0, buffer.size)
            track.play()
            Thread.sleep(durationMs.toLong() + 30L)
            track.stop()
            track.release()
        }
    }
}
