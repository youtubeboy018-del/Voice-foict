package com.example.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import com.example.data.SoundSlot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Real A-to-Z game sound engine for FAYSAL OWGE.
 * Plays user-uploaded audio files (MP3/WAV/OGG/M4A) via MediaPlayer and falls back to
 * crisp procedurally synthesized PCM SFX via AudioTrack when a slot has no custom file.
 */
class GameSoundEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var customPaths: Map<String, String> = emptyMap()
    private var bgmPlayer: MediaPlayer? = null
    private var enginePlayer: MediaPlayer? = null
    private var activeBgmPath: String? = null
    private var activeEnginePath: String? = null
    private var muted = false

    fun updateCustomSounds(sounds: Map<String, String>) {
        customPaths = sounds
    }

    fun setMuted(isMuted: Boolean) {
        muted = isMuted
        if (muted) {
            stopLoops()
        }
    }

    fun startBgmIfPlaying() {
        if (muted) return
        val path = customPaths[SoundSlot.BGM.key]
        if (path.isNullOrBlank() || !File(path).exists()) return
        if (activeBgmPath == path && bgmPlayer?.isPlaying == true) return
        stopBgm()
        runCatching {
            bgmPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(path)
                isLooping = true
                setVolume(0.45f, 0.45f)
                prepare()
                start()
            }
            activeBgmPath = path
        }
    }

    fun updateEngineLoop(driving: Boolean, speedRatio: Float) {
        if (muted || !driving) {
            stopEngine()
            return
        }
        val path = customPaths[SoundSlot.ENGINE.key]
        if (!path.isNullOrBlank() && File(path).exists()) {
            if (activeEnginePath != path || enginePlayer == null) {
                stopEngine()
                runCatching {
                    enginePlayer = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        setDataSource(path)
                        isLooping = true
                        setVolume(0.5f, 0.5f)
                        prepare()
                        start()
                    }
                    activeEnginePath = path
                }
            }
            runCatching {
                val vol = (0.35f + speedRatio.coerceIn(0f, 1f) * 0.55f)
                enginePlayer?.setVolume(vol, vol)
            }
        }
    }

    fun playOneShot(slot: SoundSlot) {
        if (muted) return
        val path = customPaths[slot.key]
        if (!path.isNullOrBlank() && File(path).exists()) {
            scope.launch {
                runCatching {
                    val mp = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        setDataSource(path)
                        setVolume(0.9f, 0.9f)
                        setOnCompletionListener { it.release() }
                        prepare()
                        start()
                    }
                    // keep compiler quiet
                    mp.duration
                }
            }
            return
        }
        scope.launch { playSynthFallback(slot) }
    }

    fun stopBgm() {
        runCatching { bgmPlayer?.stop(); bgmPlayer?.release() }
        bgmPlayer = null
        activeBgmPath = null
    }

    fun stopEngine() {
        runCatching { enginePlayer?.stop(); enginePlayer?.release() }
        enginePlayer = null
        activeEnginePath = null
    }

    fun stopLoops() {
        stopBgm()
        stopEngine()
    }

    fun release() {
        stopLoops()
    }

    private fun playSynthFallback(slot: SoundSlot) {
        val sampleRate = 22050
        val durSec = when (slot) {
            SoundSlot.PUNCH -> 0.14f
            SoundSlot.GUNSHOT -> 0.22f
            SoundSlot.CRASH -> 0.36f
            SoundSlot.BRAKE -> 0.26f
            SoundSlot.ENGINE -> 0.18f
            SoundSlot.BGM -> return
        }
        val count = (sampleRate * durSec).toInt()
        val pcm = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val sample = when (slot) {
                SoundSlot.PUNCH -> {
                    val env = exp(-t * 24f)
                    val tone = sin(2.0 * PI * (120.0 - 70.0 * t / durSec) * t).toFloat()
                    (tone * 0.7f + (Random.nextFloat() * 2f - 1f) * 0.3f) * env
                }
                SoundSlot.GUNSHOT -> {
                    val env = exp(-t * 16f)
                    val crack = (Random.nextFloat() * 2f - 1f)
                    val boom = sin(2.0 * PI * 90.0 * t).toFloat()
                    (crack * 0.72f + boom * 0.35f) * env
                }
                SoundSlot.CRASH -> {
                    val env = exp(-t * 7.5f)
                    val crunch = (Random.nextFloat() * 2f - 1f)
                    val metal = sin(2.0 * PI * 68.0 * t).toFloat()
                    (crunch * 0.65f + metal * 0.45f) * env
                }
                SoundSlot.BRAKE -> {
                    val env = (1f - (t / durSec)) * 0.55f
                    val screech = sin(2.0 * PI * (1450.0 + sin(t * 45.0) * 180.0) * t).toFloat()
                    (screech * 0.5f + (Random.nextFloat() * 2f - 1f) * 0.15f) * env
                }
                SoundSlot.ENGINE -> {
                    val env = 0.25f
                    sin(2.0 * PI * 85.0 * t).toFloat() * env
                }
                SoundSlot.BGM -> 0f
            }
            pcm[i] = (sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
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
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size * 2)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((durSec * 1000).toLong() + 40L)
            track.release()
        }
    }
}
