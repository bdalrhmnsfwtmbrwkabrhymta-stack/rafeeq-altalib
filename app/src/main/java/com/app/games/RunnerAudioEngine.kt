package com.app.games

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.SoundPool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-bloat, ultra-low-latency procedural AAA Arcade Audio Engine for Study Runner.
 * Synthesizes 13 crisp studio SFX clips into SoundPool (with dynamic combo pitch shifting)
 * and streams an energetic, adaptive endless-runner synthwave/arcade soundtrack via AudioTrack.
 */
class RunnerAudioEngine(context: Context) {

    private val appContext = context.applicationContext
    private val sampleRateSfx = 22050
    private val sampleRateBgm = 22050

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var soundPool: SoundPool? = null
    private var bgmJob: Job? = null
    private var audioTrack: AudioTrack? = null

    @Volatile
    var isMuted: Boolean = false
        set(value) {
            field = value
            if (value) {
                stopBgmInternal()
            } else if (bgmRequestedPlaying) {
                startBgmInternal()
            }
        }

    @Volatile
    private var bgmRequestedPlaying: Boolean = false

    @Volatile
    private var bgmStageSeed: Int = 1

    @Volatile
    private var bgmEnergyBoost: Float = 1.0f

    @Volatile
    private var released: Boolean = false

    private var sfxSwipe = 0
    private var sfxJump = 0
    private var sfxFastDrop = 0
    private var sfxSlide = 0
    private var sfxCoin = 0
    private var sfxDodgeBonus = 0
    private var sfxCrash = 0
    private var sfxShieldBreak = 0
    private var sfxPowerUp = 0
    private var sfxGateWarning = 0
    private var sfxGateCorrect = 0
    private var sfxGateWrong = 0
    private var sfxVictory = 0

    // Ascending pentatonic coin chain pitch multiplier (Subway Surfers signature dopamine hook!)
    private var coinStreakCount = 0
    private var lastCoinTimeMs = 0L

    init {
        engineScope.launch {
            initSoundPoolSafely()
        }
    }

    private fun initSoundPoolSafely() {
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val pool = SoundPool.Builder()
                .setMaxStreams(10)
                .setAudioAttributes(attrs)
                .build()
            soundPool = pool

            val sfxDir = File(appContext.cacheDir, "runner_sfx_v2").apply { mkdirs() }

            sfxSwipe = loadSynthClip(pool, sfxDir, "swipe.wav") { synthSwipe() }
            sfxJump = loadSynthClip(pool, sfxDir, "jump.wav") { synthJump() }
            sfxFastDrop = loadSynthClip(pool, sfxDir, "fast_drop.wav") { synthFastDrop() }
            sfxSlide = loadSynthClip(pool, sfxDir, "slide.wav") { synthSlide() }
            sfxCoin = loadSynthClip(pool, sfxDir, "coin.wav") { synthCoin() }
            sfxDodgeBonus = loadSynthClip(pool, sfxDir, "dodge_bonus.wav") { synthDodgeBonus() }
            sfxCrash = loadSynthClip(pool, sfxDir, "crash.wav") { synthCrash() }
            sfxShieldBreak = loadSynthClip(pool, sfxDir, "shield_break.wav") { synthShieldBreak() }
            sfxPowerUp = loadSynthClip(pool, sfxDir, "powerup.wav") { synthPowerUp() }
            sfxGateWarning = loadSynthClip(pool, sfxDir, "gate_warning.wav") { synthGateWarning() }
            sfxGateCorrect = loadSynthClip(pool, sfxDir, "gate_correct.wav") { synthGateCorrect() }
            sfxGateWrong = loadSynthClip(pool, sfxDir, "gate_wrong.wav") { synthGateWrong() }
            sfxVictory = loadSynthClip(pool, sfxDir, "victory.wav") { synthVictory() }
        } catch (_: Throwable) {
            // Gracefully degrade on restricted devices
        }
    }

    private fun loadSynthClip(
        pool: SoundPool,
        dir: File,
        filename: String,
        generator: () -> ShortArray
    ): Int {
        if (released) return 0
        return try {
            val outFile = File(dir, filename)
            if (!outFile.exists() || outFile.length() < 64L) {
                val pcm = generator()
                writeMonoWav(outFile, pcm, sampleRateSfx)
            }
            pool.load(outFile.absolutePath, 1)
        } catch (_: Throwable) {
            0
        }
    }

    private fun playClip(soundId: Int, volume: Float = 0.85f, rate: Float = 1.0f) {
        if (isMuted || released || soundId == 0) return
        try {
            soundPool?.play(soundId, volume, volume, 1, 0, rate.coerceIn(0.5f, 2.0f))
        } catch (_: Throwable) {
        }
    }

    fun playSwipe(directionDelta: Int) {
        val rate = if (directionDelta > 0) 1.06f else 0.95f
        playClip(sfxSwipe, volume = 0.62f, rate = rate)
    }

    fun playJump() = playClip(sfxJump, volume = 0.78f, rate = 1.0f)

    fun playFastDropLand() = playClip(sfxFastDrop, volume = 0.85f, rate = 1.0f)

    fun playSlide() = playClip(sfxSlide, volume = 0.70f, rate = 1.0f)

    fun playCoinPickup() {
        val now = System.currentTimeMillis()
        if (now - lastCoinTimeMs < 720L) {
            coinStreakCount = (coinStreakCount + 1).coerceAtMost(7)
        } else {
            coinStreakCount = 0
        }
        lastCoinTimeMs = now
        val pentatonicRates = floatArrayOf(1.00f, 1.122f, 1.260f, 1.335f, 1.498f, 1.682f, 1.782f, 2.00f)
        playClip(sfxCoin, volume = 0.72f, rate = pentatonicRates[coinStreakCount])
    }

    fun playDodgeBonus() = playClip(sfxDodgeBonus, volume = 0.76f, rate = 1.05f)

    fun playCrash() = playClip(sfxCrash, volume = 0.95f, rate = 1.0f)

    fun playShieldBreak() = playClip(sfxShieldBreak, volume = 0.90f, rate = 1.0f)

    fun playPowerUp() = playClip(sfxPowerUp, volume = 0.86f, rate = 1.0f)

    fun playGateWarning() = playClip(sfxGateWarning, volume = 0.74f, rate = 1.0f)

    fun playGateCorrect(combo: Int) {
        val rate = (1.0f + (combo - 1) * 0.035f).coerceIn(1.0f, 1.24f)
        playClip(sfxGateCorrect, volume = 0.90f, rate = rate)
    }

    fun playGateWrong() = playClip(sfxGateWrong, volume = 0.88f, rate = 1.0f)

    fun playVictoryFanfare() = playClip(sfxVictory, volume = 0.95f, rate = 1.0f)

    fun updateBgmState(stageNumber: Int, combo: Int, shouldPlay: Boolean) {
        bgmStageSeed = stageNumber
        bgmEnergyBoost = (1.0f + (combo - 1) * 0.025f).coerceIn(1.0f, 1.18f)
        bgmRequestedPlaying = shouldPlay
        if (shouldPlay && !isMuted && !released) {
            if (bgmJob?.isActive != true) {
                startBgmInternal()
            }
        } else {
            stopBgmInternal()
        }
    }

    private fun startBgmInternal() {
        if (released || isMuted) return
        bgmJob?.cancel()
        bgmJob = engineScope.launch {
            var track: AudioTrack? = null
            try {
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRateBgm,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)

                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRateBgm)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                audioTrack = track
                track.play()

                // Energetic 16-step arcade runner groove (Kick + Snare + Hi-Hat + Funk Bass + Bright Lead)
                val bassNotesA = doubleArrayOf(
                    110.0, 0.0, 110.0, 130.81, 146.83, 0.0, 130.81, 146.83,
                    164.81, 0.0, 164.81, 146.83, 130.81, 0.0, 146.83, 164.81
                )
                val leadNotesA = doubleArrayOf(
                    440.0, 0.0, 523.25, 0.0, 587.33, 659.25, 587.33, 523.25,
                    659.25, 0.0, 783.99, 0.0, 659.25, 587.33, 523.25, 440.0
                )
                val leadNotesB = doubleArrayOf(
                    523.25, 659.25, 783.99, 0.0, 880.0, 783.99, 659.25, 523.25,
                    587.33, 659.25, 783.99, 880.0, 783.99, 659.25, 587.33, 0.0
                )

                var stepIndex = 0
                var barIndex = 0
                val rng = Random(42)
                var bassPhase = 0.0
                var leadPhase = 0.0

                while (isActive && bgmRequestedPlaying && !isMuted && !released) {
                    val bpm = (128.0 + ((bgmStageSeed % 4) * 3.0)) * bgmEnergyBoost.toDouble()
                    val stepDurationSec = 60.0 / bpm / 4.0 // 16th note
                    val samplesPerStep = (sampleRateBgm * stepDurationSec).toInt().coerceIn(1200, 4400)
                    val buffer = ShortArray(samplesPerStep)

                    val step = stepIndex % 16
                    val stagePitchShift = when (bgmStageSeed % 3) {
                        0 -> 1.12246 // +2 semitones
                        2 -> 0.94387 // -1 semitone
                        else -> 1.0
                    }

                    val bassFreq = bassNotesA[step] * stagePitchShift
                    val leadPattern = if ((barIndex % 2) == 0) leadNotesA else leadNotesB
                    val leadFreq = leadPattern[step] * stagePitchShift

                    val hasKick = step == 0 || step == 4 || step == 8 || step == 12 || step == 14
                    val hasSnare = step == 4 || step == 12
                    val hasHat = step % 2 == 1

                    for (i in 0 until samplesPerStep) {
                        val t = i.toDouble() / sampleRateBgm
                        val envNorm = i.toDouble() / samplesPerStep
                        var mix = 0.0

                        // Punchy electronic kick drum
                        if (hasKick && t < 0.095) {
                            val kickFreq = 135.0 * exp(-t * 28.0) + 42.0
                            val kickEnv = exp(-t * 22.0)
                            mix += sin(2.0 * PI * kickFreq * t) * kickEnv * 0.42
                        }

                        // Crisp snare hit
                        if (hasSnare && t < 0.085) {
                            val snareEnv = exp(-t * 32.0)
                            val noise = (rng.nextDouble() * 2.0 - 1.0)
                            mix += (noise * 0.24 + sin(2.0 * PI * 195.0 * t) * 0.14) * snareEnv
                        }

                        // Light hi-hat tick
                        if (hasHat && t < 0.032) {
                            val hatEnv = exp(-t * 95.0)
                            mix += (rng.nextDouble() * 2.0 - 1.0) * hatEnv * 0.09
                        }

                        // Warm groovy saw-like synth bass
                        if (bassFreq > 0.0) {
                            bassPhase += 2.0 * PI * bassFreq / sampleRateBgm
                            val bassEnv = (1.0 - envNorm * 0.65).coerceAtLeast(0.0)
                            val bassWave = sin(bassPhase) * 0.7 + sin(bassPhase * 2.0) * 0.3
                            mix += bassWave * bassEnv * 0.20
                        }

                        // Bright arcade lead melody
                        if (leadFreq > 0.0) {
                            leadPhase += 2.0 * PI * leadFreq / sampleRateBgm
                            val leadEnv = exp(-t * 8.5) * (1.0 - exp(-t * 140.0))
                            val leadWave = sin(leadPhase) * 0.72 + sin(leadPhase * 3.0) * 0.16
                            mix += leadWave * leadEnv * 0.17
                        }

                        // Gentle master limiter & comfortable background level so SFX always shine
                        val scaled = (mix * 0.46).coerceIn(-0.92, 0.92)
                        buffer[i] = (scaled * Short.MAX_VALUE).toInt().toShort()
                    }

                    if (bassPhase > 1000.0) bassPhase %= (2.0 * PI)
                    if (leadPhase > 1000.0) leadPhase %= (2.0 * PI)

                    val written = track.write(buffer, 0, buffer.size)
                    if (written < 0) break

                    stepIndex += 1
                    if (stepIndex % 16 == 0) barIndex += 1
                }
            } catch (_: Throwable) {
                // Ignore audio hardware interruptions safely
            } finally {
                try {
                    track?.pause()
                    track?.flush()
                    track?.stop()
                    track?.release()
                } catch (_: Throwable) {
                }
                if (audioTrack === track) {
                    audioTrack = null
                }
            }
        }
    }

    private fun stopBgmInternal() {
        bgmJob?.cancel()
        bgmJob = null
        try {
            audioTrack?.pause()
            audioTrack?.flush()
        } catch (_: Throwable) {
        }
    }

    fun release() {
        released = true
        bgmRequestedPlaying = false
        stopBgmInternal()
        try {
            soundPool?.release()
        } catch (_: Throwable) {
        }
        soundPool = null
        engineScope.cancel()
    }

    // =========================================================================
    // PROCEDURAL STUDIO SFX SYNTHESIZERS (16-BIT PCM, ZERO EXTERNAL ASSETS!)
    // =========================================================================

    private fun synthSwipe(): ShortArray {
        val len = (sampleRateSfx * 0.095).toInt()
        val out = ShortArray(len)
        val rng = Random(101)
        var lp = 0.0
        for (i in 0 until len) {
            val frac = i.toDouble() / len
            val env = sin(PI * frac).pow(1.3)
            val noise = rng.nextDouble() * 2.0 - 1.0
            lp = lp * 0.65 + noise * 0.35
            val tone = sin(2.0 * PI * (340.0 + frac * 520.0) * (i.toDouble() / sampleRateSfx))
            val sample = (lp * 0.55 + tone * 0.30) * env * 0.85
            out[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthJump(): ShortArray {
        val len = (sampleRateSfx * 0.19).toInt()
        val out = ShortArray(len)
        var phase = 0.0
        for (i in 0 until len) {
            val frac = i.toDouble() / len
            val freq = 220.0 + 620.0 * frac.pow(0.75)
            phase += 2.0 * PI * freq / sampleRateSfx
            val env = (1.0 - frac).pow(0.75) * (1.0 - exp(-i / 60.0))
            val wave = sin(phase) * 0.72 + sin(phase * 2.0) * 0.28
            out[i] = ((wave * env * 0.85).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthFastDrop(): ShortArray {
        val len = (sampleRateSfx * 0.17).toInt()
        val out = ShortArray(len)
        val rng = Random(202)
        var phase = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRateSfx
            val freq = 175.0 * exp(-t * 22.0) + 46.0
            phase += 2.0 * PI * freq / sampleRateSfx
            val env = exp(-t * 17.0)
            val dust = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 38.0) * 0.35
            val sample = (sin(phase) * 0.85 + dust) * env
            out[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthSlide(): ShortArray {
        val len = (sampleRateSfx * 0.24).toInt()
        val out = ShortArray(len)
        val rng = Random(303)
        var phase = 0.0
        var filt = 0.0
        for (i in 0 until len) {
            val frac = i.toDouble() / len
            val freq = 480.0 - 290.0 * frac
            phase += 2.0 * PI * freq / sampleRateSfx
            val env = sin(PI * frac).pow(0.8)
            val noise = rng.nextDouble() * 2.0 - 1.0
            filt = filt * 0.72 + noise * 0.28
            val sample = (filt * 0.60 + sin(phase) * 0.28) * env * 0.85
            out[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthCoin(): ShortArray {
        val len = (sampleRateSfx * 0.16).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRateSfx
            val freq = if (t < 0.055) 987.77 else 1318.51 // Classic B5 -> E6 sparkling coin!
            val env = exp(-t * 18.0) * (1.0 - exp(-t * 260.0))
            val wave = sin(2.0 * PI * freq * t) * 0.72 + sin(2.0 * PI * freq * 2.0 * t) * 0.22
            out[i] = ((wave * env * 0.88).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthDodgeBonus(): ShortArray {
        val len = (sampleRateSfx * 0.22).toInt()
        val out = ShortArray(len)
        val notes = doubleArrayOf(587.33, 880.0, 1174.66)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRateSfx
            val noteIdx = ((i * notes.size) / len).coerceIn(0, notes.lastIndex)
            val f = notes[noteIdx]
            val env = exp(-t * 9.5) * (1.0 - exp(-t * 180.0))
            val wave = sin(2.0 * PI * f * t) * 0.75 + sin(2.0 * PI * f * 1.5 * t) * 0.20
            out[i] = ((wave * env * 0.82).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthCrash(): ShortArray {
        val len = (sampleRateSfx * 0.34).toInt()
        val out = ShortArray(len)
        val rng = Random(404)
        var phase = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRateSfx
            val subFreq = 140.0 * exp(-t * 14.0) + 34.0
            phase += 2.0 * PI * subFreq / sampleRateSfx
            val boom = sin(phase) * exp(-t * 8.5) * 0.70
            val crunch = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 14.0) * 0.65
            val clang = sin(2.0 * PI * 310.0 * t) * exp(-t * 22.0) * 0.25
            val sample = (boom + crunch + clang).coerceIn(-1.0, 1.0)
            out[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthShieldBreak(): ShortArray {
        val len = (sampleRateSfx * 0.32).toInt()
        val out = ShortArray(len)
        val rng = Random(505)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRateSfx
            val env = exp(-t * 10.0)
            val shimmer = sin(2.0 * PI * (1850.0 - t * 2400.0).coerceAtLeast(420.0) * t) * 0.45 +
                sin(2.0 * PI * (2420.0 - t * 3100.0).coerceAtLeast(520.0) * t) * 0.30
            val sparkleNoise = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 18.0) * 0.35
            out[i] = (((shimmer + sparkleNoise) * env).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthPowerUp(): ShortArray {
        val len = (sampleRateSfx * 0.36).toInt()
        val out = ShortArray(len)
        val notes = doubleArrayOf(440.0, 554.37, 659.25, 880.0, 1108.73)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRateSfx
            val idx = ((i * notes.size) / len).coerceIn(0, notes.lastIndex)
            val f = notes[idx]
            val env = exp(-t * 5.0) * (1.0 - exp(-t * 150.0))
            val wave = sin(2.0 * PI * f * t) * 0.68 + sin(2.0 * PI * f * 2.0 * t) * 0.24
            out[i] = ((wave * env * 0.88).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthGateWarning(): ShortArray {
        val len = (sampleRateSfx * 0.26).toInt()
        val out = ShortArray(len)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRateSfx
            val f = if (t < 0.12) 660.0 else 880.0
            val localT = if (t < 0.12) t else (t - 0.12)
            val env = exp(-localT * 18.0) * (1.0 - exp(-localT * 200.0))
            val wave = sin(2.0 * PI * f * t) * 0.78 + sin(2.0 * PI * f * 2.0 * t) * 0.15
            out[i] = ((wave * env * 0.80).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthGateCorrect(): ShortArray {
        val len = (sampleRateSfx * 0.42).toInt()
        val out = ShortArray(len)
        val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.50) // C5-E5-G5-C6!
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRateSfx
            val idx = ((i * notes.size) / len).coerceIn(0, notes.lastIndex)
            val f = notes[idx]
            val env = exp(-t * 4.5) * (1.0 - exp(-t * 180.0))
            val chord = sin(2.0 * PI * f * t) * 0.65 +
                sin(2.0 * PI * (f * 1.5) * t) * 0.20 +
                sin(2.0 * PI * (f * 2.0) * t) * 0.12
            out[i] = ((chord * env * 0.90).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthGateWrong(): ShortArray {
        val len = (sampleRateSfx * 0.34).toInt()
        val out = ShortArray(len)
        var phase = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRateSfx
            val f = 220.0 - 95.0 * (t / 0.34)
            phase += 2.0 * PI * f / sampleRateSfx
            val env = exp(-t * 6.0)
            val buzz = (sin(phase) * 0.60 + sin(phase * 2.0) * 0.30 + sin(phase * 3.0) * 0.15)
            out[i] = ((buzz * env * 0.85).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthVictory(): ShortArray {
        val len = (sampleRateSfx * 0.65).toInt()
        val out = ShortArray(len)
        val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.50, 1318.51)
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRateSfx
            val idx = ((i * notes.size) / len).coerceIn(0, notes.lastIndex)
            val f = notes[idx]
            val env = exp(-t * 2.8) * (1.0 - exp(-t * 140.0))
            val wave = sin(2.0 * PI * f * t) * 0.60 +
                sin(2.0 * PI * (f * 1.25) * t) * 0.24 +
                sin(2.0 * PI * (f * 2.0) * t) * 0.14
            out[i] = ((wave * env * 0.92).coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun writeMonoWav(file: File, pcm: ShortArray, sampleRate: Int) {
        val dataSize = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(sampleRate * 2) // Byte rate
            putShort(2) // Block align
            putShort(16) // Bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        val pcmBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) pcmBytes.putShort(s)

        FileOutputStream(file).use { fos ->
            fos.write(header)
            fos.write(pcmBytes.array())
        }
    }
}
