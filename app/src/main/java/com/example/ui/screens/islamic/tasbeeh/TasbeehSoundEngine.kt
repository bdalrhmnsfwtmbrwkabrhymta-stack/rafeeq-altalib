package com.example.ui.screens.islamic.tasbeeh

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-latency acoustic synthesizer backed by Android SoundPool.
 * Generates realistic material-specific bead clicks (stone, kuka wood, amber resin,
 * pearl, metallic silver/gold, glass crystal) plus harmonic transition and 100th Light chords.
 */
class TasbeehSoundEngine(context: Context) {

    private val soundPool: SoundPool
    private val sampleIds = HashMap<String, Int>()

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        soundPool = SoundPool.Builder()
            .setMaxStreams(8)
            .setAudioAttributes(attrs)
            .build()

        val dir = File(context.cacheDir, "tasbeeh_acoustic_v3").apply { mkdirs() }
        runCatching {
            loadOrGenerate(dir, "stone") { synthesizeBeadClick(1120.0, 2380.0, 3950.0, 125.0, 0.048, doubleKnockMs = 13.0) }
            loadOrGenerate(dir, "wood") { synthesizeBeadClick(640.0, 1340.0, 2240.0, 95.0, 0.055, doubleKnockMs = 15.0) }
            loadOrGenerate(dir, "resin") { synthesizeBeadClick(1360.0, 2720.0, 4400.0, 138.0, 0.044, doubleKnockMs = 12.0) }
            loadOrGenerate(dir, "pearl") { synthesizeBeadClick(1620.0, 3260.0, 5100.0, 150.0, 0.042, doubleKnockMs = 11.0) }
            loadOrGenerate(dir, "metal") { synthesizeMetallicClink(2180.0, 4390.0, 6520.0, 42.0, 0.14) }
            loadOrGenerate(dir, "crystal") { synthesizeMetallicClink(2760.0, 5510.0, 8220.0, 34.0, 0.18) }
            loadOrGenerate(dir, "shift") { synthesizeShimmerChime(doubleArrayOf(523.25, 659.25, 783.99, 1046.5), 0.42) }
            loadOrGenerate(dir, "phase") { synthesizeShimmerChime(doubleArrayOf(440.0, 554.37, 659.25, 880.0, 1108.73), 0.65) }
            loadOrGenerate(dir, "light100") { synthesizeHeavenlyLightChord() }
        }
    }

    private fun loadOrGenerate(dir: File, key: String, generator: () -> ShortArray) {
        val wavFile = File(dir, "$key.wav")
        if (!wavFile.exists() || wavFile.length() < 64L) {
            val pcm = generator()
            writeWavFile(wavFile, pcm, SAMPLE_RATE)
        }
        val id = soundPool.load(wavFile.absolutePath, 1)
        if (id != 0) {
            sampleIds[key] = id
        }
    }

    fun playBeadClick(profile: BeadSoundProfile) {
        val key = when (profile) {
            BeadSoundProfile.STONE -> "stone"
            BeadSoundProfile.WOOD -> "wood"
            BeadSoundProfile.RESIN -> "resin"
            BeadSoundProfile.PEARL -> "pearl"
            BeadSoundProfile.METAL -> "metal"
            BeadSoundProfile.CRYSTAL -> "crystal"
        }
        val id = sampleIds[key] ?: return
        val pitch = 0.96f + Random.nextFloat() * 0.08f
        runCatching { soundPool.play(id, 0.90f, 0.90f, 1, 0, pitch) }
    }

    fun playMaterialShift() {
        val id = sampleIds["shift"] ?: return
        runCatching { soundPool.play(id, 0.58f, 0.58f, 2, 0, 1.0f) }
    }

    fun playPhaseMilestone() {
        val id = sampleIds["phase"] ?: return
        runCatching { soundPool.play(id, 0.72f, 0.72f, 2, 0, 1.0f) }
    }

    fun playHundredthLight() {
        val id = sampleIds["light100"] ?: return
        runCatching { soundPool.play(id, 0.85f, 0.85f, 3, 0, 1.0f) }
    }

    fun release() {
        runCatching { soundPool.release() }
    }

    companion object {
        private const val SAMPLE_RATE = 22050

        private fun synthesizeBeadClick(
            f1: Double,
            f2: Double,
            f3: Double,
            decay: Double,
            durationSec: Double,
            doubleKnockMs: Double
        ): ShortArray {
            val total = (SAMPLE_RATE * durationSec).toInt()
            val out = ShortArray(total)
            val secondStart = (SAMPLE_RATE * (doubleKnockMs / 1000.0)).toInt()
            val rng = Random(42)

            for (i in 0 until total) {
                val t = i.toDouble() / SAMPLE_RATE
                // Primary bead knock
                val env1 = exp(-t * decay)
                val attack1 = (1.0 - exp(-t * 2800.0))
                val clickNoise = (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 900.0) * 0.25
                var sample = attack1 * env1 * (
                    sin(2.0 * PI * f1 * t) * 0.52 +
                        sin(2.0 * PI * f2 * t) * 0.32 +
                        sin(2.0 * PI * f3 * t) * 0.16
                    ) + clickNoise

                // Subtle secondary settling clack against neighboring bead
                if (i >= secondStart) {
                    val t2 = (i - secondStart).toDouble() / SAMPLE_RATE
                    val env2 = exp(-t2 * (decay * 1.25)) * 0.42
                    sample += env2 * (
                        sin(2.0 * PI * (f1 * 1.07) * t2) * 0.55 +
                            sin(2.0 * PI * (f2 * 1.04) * t2) * 0.35
                        )
                }

                out[i] = (sample * 19000.0)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            return out
        }

        private fun synthesizeMetallicClink(
            f1: Double,
            f2: Double,
            f3: Double,
            decay: Double,
            durationSec: Double
        ): ShortArray {
            val total = (SAMPLE_RATE * durationSec).toInt()
            val out = ShortArray(total)
            val secondStart = (SAMPLE_RATE * 0.014).toInt()

            for (i in 0 until total) {
                val t = i.toDouble() / SAMPLE_RATE
                val envFast = exp(-t * 140.0)
                val envRing = exp(-t * decay)
                val attack = 1.0 - exp(-t * 3200.0)
                var sample = attack * (
                    envFast * sin(2.0 * PI * (f1 * 0.65) * t) * 0.30 +
                        envRing * (
                        sin(2.0 * PI * f1 * t) * 0.45 +
                            sin(2.0 * PI * f2 * t) * 0.28 +
                            sin(2.0 * PI * f3 * t) * 0.14
                        )
                    )

                if (i >= secondStart) {
                    val t2 = (i - secondStart).toDouble() / SAMPLE_RATE
                    sample += exp(-t2 * (decay * 1.3)) * 0.25 * sin(2.0 * PI * (f1 * 1.12) * t2)
                }

                out[i] = (sample * 16500.0)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            return out
        }

        private fun synthesizeShimmerChime(freqs: DoubleArray, durationSec: Double): ShortArray {
            val total = (SAMPLE_RATE * durationSec).toInt()
            val out = ShortArray(total)
            val staggerSec = 0.042

            for (i in 0 until total) {
                val t = i.toDouble() / SAMPLE_RATE
                var sum = 0.0
                for (n in freqs.indices) {
                    val start = n * staggerSec
                    if (t >= start) {
                        val lt = t - start
                        val attack = 1.0 - exp(-lt * 160.0)
                        val env = exp(-lt * 7.5)
                        val f = freqs[n]
                        sum += attack * env * (sin(2.0 * PI * f * lt) * 0.7 + sin(2.0 * PI * f * 2.0 * lt) * 0.2)
                    }
                }
                val normalized = sum / freqs.size
                out[i] = (normalized * 21000.0)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            return out
        }

        private fun synthesizeHeavenlyLightChord(): ShortArray {
            val durationSec = 1.65
            val total = (SAMPLE_RATE * durationSec).toInt()
            val out = ShortArray(total)
            // Warm radiant D-major 9th harp arpeggio + airy bell shimmer
            val notes = doubleArrayOf(293.66, 440.0, 554.37, 659.25, 739.99, 880.0, 1174.66)
            val staggerSec = 0.055

            for (i in 0 until total) {
                val t = i.toDouble() / SAMPLE_RATE
                var sum = 0.0
                for (n in notes.indices) {
                    val start = n * staggerSec
                    if (t >= start) {
                        val lt = t - start
                        val attack = 1.0 - exp(-lt * 55.0)
                        val env = exp(-lt * 2.15)
                        val f = notes[n]
                        sum += attack * env * (
                            sin(2.0 * PI * f * lt) * 0.65 +
                                sin(2.0 * PI * f * 2.0 * lt) * 0.22 +
                                sin(2.0 * PI * f * 3.0 * lt) * 0.08
                            )
                    }
                }
                // Gentle tail fade
                val tailFade = if (t > durationSec - 0.15) {
                    ((durationSec - t) / 0.15).coerceIn(0.0, 1.0)
                } else {
                    1.0
                }
                val normalized = (sum / notes.size) * tailFade
                out[i] = (normalized * 24000.0)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            return out
        }

        private fun writeWavFile(file: File, pcm: ShortArray, sampleRate: Int) {
            val dataSize = pcm.size * 2
            val byteRate = sampleRate * 2
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(36 + dataSize)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16) // PCM chunk size
                putShort(1) // PCM format
                putShort(1) // Mono
                putInt(sampleRate)
                putInt(byteRate)
                putShort(2) // Block align
                putShort(16) // Bits per sample
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(dataSize)
            }
            val dataBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
            for (s in pcm) {
                dataBytes.putShort(s)
            }
            FileOutputStream(file).use { fos ->
                fos.write(header.array())
                fos.write(dataBytes.array())
            }
        }
    }
}
