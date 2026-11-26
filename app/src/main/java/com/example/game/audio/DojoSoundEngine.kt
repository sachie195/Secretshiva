package com.example.game.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Self-contained procedural arcade sound effects & dojo ambient loop synthesizer.
 * Generates crisp 16-bit PCM WAV buffers into app cache once and plays them via
 * low-latency Android SoundPool and looping MediaPlayer.
 */
class DojoSoundEngine(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var soundPool: SoundPool? = null
    private var musicPlayer: MediaPlayer? = null

    @Volatile
    private var soundEnabled: Boolean = true

    @Volatile
    private var musicEnabled: Boolean = true

    @Volatile
    private var isResumed: Boolean = true

    @Volatile
    private var initialized: Boolean = false

    private var sfxSwoosh = 0
    private var sfxSlice = 0
    private var sfxCombo = 0
    private var sfxBombFuse = 0
    private var sfxBombExplode = 0
    private var sfxMiss = 0
    private var sfxPowerup = 0
    private var sfxGameOver = 0

    fun initialize(initialSoundEnabled: Boolean, initialMusicEnabled: Boolean) {
        soundEnabled = initialSoundEnabled
        musicEnabled = initialMusicEnabled
        if (initialized) return
        initialized = true

        scope.launch {
            runCatching {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()

                val pool = SoundPool.Builder()
                    .setMaxStreams(10)
                    .setAudioAttributes(attrs)
                    .build()

                val cacheDir = File(appContext.cacheDir, "dojo_sfx_v1").apply { mkdirs() }

                sfxSwoosh = pool.load(ensureWav(cacheDir, "swoosh.wav") { generateSwooshPcm() }.absolutePath, 1)
                sfxSlice = pool.load(ensureWav(cacheDir, "slice.wav") { generateSlicePcm() }.absolutePath, 1)
                sfxCombo = pool.load(ensureWav(cacheDir, "combo.wav") { generateComboPcm() }.absolutePath, 1)
                sfxBombFuse = pool.load(ensureWav(cacheDir, "fuse.wav") { generateFusePcm() }.absolutePath, 1)
                sfxBombExplode = pool.load(ensureWav(cacheDir, "explode.wav") { generateExplosionPcm() }.absolutePath, 1)
                sfxMiss = pool.load(ensureWav(cacheDir, "miss.wav") { generateMissPcm() }.absolutePath, 1)
                sfxPowerup = pool.load(ensureWav(cacheDir, "powerup.wav") { generatePowerupPcm() }.absolutePath, 1)
                sfxGameOver = pool.load(ensureWav(cacheDir, "gameover.wav") { generateGongPcm() }.absolutePath, 1)

                soundPool = pool

                val bgmFile = ensureWav(cacheDir, "dojo_bgm.wav") { generateDojoMusicPcm() }
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setDataSource(bgmFile.absolutePath)
                    isLooping = true
                    setVolume(0.24f, 0.24f)
                    prepare()
                }
                musicPlayer = player
                updateMusicPlayback()
            }
        }
    }

    fun setSoundEnabled(enabled: Boolean) {
        soundEnabled = enabled
    }

    fun setMusicEnabled(enabled: Boolean) {
        musicEnabled = enabled
        updateMusicPlayback()
    }

    fun onHostResume() {
        isResumed = true
        updateMusicPlayback()
    }

    fun onHostPause() {
        isResumed = false
        updateMusicPlayback()
    }

    private fun updateMusicPlayback() {
        val player = musicPlayer ?: return
        runCatching {
            if (musicEnabled && isResumed) {
                if (!player.isPlaying) player.start()
            } else {
                if (player.isPlaying) player.pause()
            }
        }
    }

    fun playSwoosh() {
        play(sfxSwoosh, volume = 0.45f, rate = 0.92f + Random.nextFloat() * 0.24f)
    }

    fun playSlice(pitchBoost: Float = 0f) {
        val rate = (0.94f + Random.nextFloat() * 0.16f + pitchBoost).coerceIn(0.75f, 1.5f)
        play(sfxSlice, volume = 0.85f, rate = rate)
    }

    fun playCombo(comboSize: Int) {
        val rate = (1.0f + (comboSize - 3).coerceAtLeast(0) * 0.08f).coerceAtMost(1.45f)
        play(sfxCombo, volume = 0.95f, rate = rate)
    }

    fun playBombFuse() {
        play(sfxBombFuse, volume = 0.38f, rate = 1.0f)
    }

    fun playBombExplode() {
        play(sfxBombExplode, volume = 1.0f, rate = 1.0f)
    }

    fun playMiss() {
        play(sfxMiss, volume = 0.72f, rate = 1.0f)
    }

    fun playPowerup() {
        play(sfxPowerup, volume = 0.9f, rate = 1.0f)
    }

    fun playGameOver() {
        play(sfxGameOver, volume = 0.85f, rate = 1.0f)
    }

    private fun play(soundId: Int, volume: Float, rate: Float) {
        if (!soundEnabled || soundId == 0) return
        runCatching {
            soundPool?.play(soundId, volume, volume, 1, 0, rate)
        }
    }

    fun release() {
        scope.cancel()
        runCatching { musicPlayer?.release() }
        runCatching { soundPool?.release() }
        musicPlayer = null
        soundPool = null
    }

    private fun ensureWav(dir: File, name: String, generator: () -> ShortArray): File {
        val file = File(dir, name)
        if (!file.exists() || file.length() < 44L) {
            val samples = generator()
            val wavBytes = encodeWav(samples, SAMPLE_RATE)
            FileOutputStream(file).use { it.write(wavBytes) }
        }
        return file
    }

    // --- Procedural PCM Sound Generators (22050 Hz Mono 16-bit) ---

    private fun generateSwooshPcm(): ShortArray {
        val duration = 0.16
        val count = (SAMPLE_RATE * duration).toInt()
        val out = ShortArray(count)
        val rng = Random(42)
        var lp = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val env = sin(PI * t) * exp(-1.6 * t)
            val noise = rng.nextDouble() * 2.0 - 1.0
            val cutoff = 0.08 + 0.35 * sin(PI * t)
            lp += cutoff * (noise - lp)
            val whistle = sin(2.0 * PI * (680.0 - 380.0 * t) * i / SAMPLE_RATE) * 0.22
            out[i] = ((lp * 0.85 + whistle) * env * 22000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun generateSlicePcm(): ShortArray {
        val duration = 0.19
        val count = (SAMPLE_RATE * duration).toInt()
        val out = ShortArray(count)
        val rng = Random(108)
        var hpPrev = 0.0
        for (i in 0 until count) {
            val tSec = i.toDouble() / SAMPLE_RATE
            val tNorm = i.toDouble() / count
            val noise = rng.nextDouble() * 2.0 - 1.0
            val crunch = (noise - hpPrev * 0.7) * exp(-28.0 * tSec)
            hpPrev = noise
            // Wet juicy frequency drop + bubble pop
            val wetFreq = 520.0 * exp(-6.5 * tSec) + 140.0
            val wet = sin(2.0 * PI * wetFreq * tSec) * exp(-14.0 * tSec)
            val splash = noise * sin(PI * tNorm) * exp(-9.0 * tSec) * 0.45
            val mixed = (crunch * 0.55 + wet * 0.75 + splash)
            out[i] = (mixed * 26000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun generateComboPcm(): ShortArray {
        val duration = 0.48
        val count = (SAMPLE_RATE * duration).toInt()
        val out = ShortArray(count)
        // Japanese pentatonic ascending koto flourish: D5, E5, G5, A5, D6
        val freqs = doubleArrayOf(587.33, 659.25, 783.99, 880.0, 1174.66)
        for (i in 0 until count) {
            val tSec = i.toDouble() / SAMPLE_RATE
            var sum = 0.0
            for (n in freqs.indices) {
                val onset = n * 0.045
                if (tSec >= onset) {
                    val dt = tSec - onset
                    val env = exp(-8.5 * dt)
                    val tone = sin(2.0 * PI * freqs[n] * dt) + 0.3 * sin(4.0 * PI * freqs[n] * dt)
                    sum += tone * env * 0.34
                }
            }
            out[i] = (sum * 24000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun generateFusePcm(): ShortArray {
        val duration = 0.25
        val count = (SAMPLE_RATE * duration).toInt()
        val out = ShortArray(count)
        val rng = Random(303)
        for (i in 0 until count) {
            val tNorm = i.toDouble() / count
            val env = sin(PI * tNorm)
            val crackle = if (rng.nextFloat() > 0.78f) (rng.nextDouble() * 2.0 - 1.0) else (rng.nextDouble() * 0.35 - 0.175)
            out[i] = (crackle * env * 14000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun generateExplosionPcm(): ShortArray {
        val duration = 0.75
        val count = (SAMPLE_RATE * duration).toInt()
        val out = ShortArray(count)
        val rng = Random(999)
        var lp = 0.0
        for (i in 0 until count) {
            val tSec = i.toDouble() / SAMPLE_RATE
            val noise = rng.nextDouble() * 2.0 - 1.0
            lp += 0.14 * (noise - lp)
            val boomFreq = 115.0 * exp(-5.0 * tSec) + 34.0
            val subBoom = sin(2.0 * PI * boomFreq * tSec) * exp(-3.4 * tSec)
            val blast = lp * exp(-4.8 * tSec) * 1.15
            val mixed = (subBoom * 0.85 + blast * 0.85)
            out[i] = (mixed * 29000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun generateMissPcm(): ShortArray {
        val duration = 0.26
        val count = (SAMPLE_RATE * duration).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val tSec = i.toDouble() / SAMPLE_RATE
            val freq = 190.0 * exp(-5.2 * tSec) + 75.0
            val env = exp(-10.0 * tSec)
            val thud = sin(2.0 * PI * freq * tSec) + 0.25 * sin(3.0 * PI * freq * tSec)
            out[i] = (thud * env * 25000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun generatePowerupPcm(): ShortArray {
        val duration = 0.52
        val count = (SAMPLE_RATE * duration).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val tSec = i.toDouble() / SAMPLE_RATE
            val tNorm = i.toDouble() / count
            val freq = 420.0 + 760.0 * tNorm
            val shimmer = sin(2.0 * PI * freq * tSec) * 0.6 + sin(2.0 * PI * (freq * 1.5) * tSec) * 0.35
            val env = sin(PI * tNorm) * exp(-1.5 * tNorm)
            out[i] = (shimmer * env * 23000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun generateGongPcm(): ShortArray {
        val duration = 1.1
        val count = (SAMPLE_RATE * duration).toInt()
        val out = ShortArray(count)
        val partials = doubleArrayOf(146.83, 220.0, 293.66, 370.0, 493.88)
        for (i in 0 until count) {
            val tSec = i.toDouble() / SAMPLE_RATE
            var sum = 0.0
            for (k in partials.indices) {
                val decay = exp(-(2.2 + k * 0.8) * tSec)
                sum += sin(2.0 * PI * partials[k] * tSec) * decay * (1.0 / (k + 1.0))
            }
            out[i] = (sum * 19000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun generateDojoMusicPcm(): ShortArray {
        // 8-second seamless pentatonic taiko + plucked shamisen loop (120 BPM = 16 beats)
        val beatSec = 0.5
        val totalBeats = 16
        val duration = beatSec * totalBeats
        val count = (SAMPLE_RATE * duration).toInt()
        val out = ShortArray(count)

        // D minor pentatonic scale (D4, F4, G4, A4, C5, D5)
        val melody = doubleArrayOf(
            293.66, 0.0, 349.23, 392.00,
            440.00, 0.0, 392.00, 349.23,
            293.66, 349.23, 440.00, 523.25,
            587.33, 0.0, 440.00, 392.00
        )

        for (i in 0 until count) {
            val tSec = i.toDouble() / SAMPLE_RATE
            val beatPos = tSec / beatSec
            val beatIdx = beatPos.toInt().coerceIn(0, totalBeats - 1)
            val beatFrac = beatPos - beatIdx
            val localT = beatFrac * beatSec

            var sample = 0.0

            // Deep taiko pulse on beats 0, 4, 8, 12 and lighter rim hit on off-beats
            if (beatIdx % 4 == 0) {
                val drumFreq = 98.0 * exp(-9.0 * localT) + 52.0
                sample += sin(2.0 * PI * drumFreq * localT) * exp(-11.0 * localT) * 0.45
            } else if (beatIdx % 2 == 1) {
                val woodFreq = 620.0
                sample += sin(2.0 * PI * woodFreq * localT) * exp(-38.0 * localT) * 0.16
            }

            // Plucked pentatonic koto/shamisen melody
            val noteFreq = melody[beatIdx]
            if (noteFreq > 0.0) {
                val pluckEnv = exp(-6.5 * localT)
                val pluck = sin(2.0 * PI * noteFreq * localT) * 0.7 +
                    sin(4.0 * PI * noteFreq * localT) * 0.25 +
                    sin(6.0 * PI * noteFreq * localT) * 0.12
                sample += pluck * pluckEnv * 0.28
            }

            // Soft low bamboo drone (D3)
            sample += sin(2.0 * PI * 146.83 * tSec) * 0.09

            // Smooth crossfade margins at loop start/end
            val loopFade = when {
                i < 440 -> i / 440.0
                i > count - 440 -> (count - i) / 440.0
                else -> 1.0
            }

            out[i] = (sample * loopFade * 22000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun encodeWav(samples: ShortArray, sampleRate: Int): ByteArray {
        val dataSize = samples.size * 2
        val byteRate = sampleRate * 2
        val baos = ByteArrayOutputStream(44 + dataSize)

        fun writeString(s: String) {
            baos.write(s.toByteArray(Charsets.US_ASCII))
        }

        fun writeIntLE(v: Int) {
            baos.write(v and 0xFF)
            baos.write((v shr 8) and 0xFF)
            baos.write((v shr 16) and 0xFF)
            baos.write((v shr 24) and 0xFF)
        }

        fun writeShortLE(v: Int) {
            baos.write(v and 0xFF)
            baos.write((v shr 8) and 0xFF)
        }

        writeString("RIFF")
        writeIntLE(36 + dataSize)
        writeString("WAVE")
        writeString("fmt ")
        writeIntLE(16) // PCM chunk size
        writeShortLE(1) // PCM format
        writeShortLE(1) // Mono
        writeIntLE(sampleRate)
        writeIntLE(byteRate)
        writeShortLE(2) // Block align
        writeShortLE(16) // Bits per sample
        writeString("data")
        writeIntLE(dataSize)

        for (s in samples) {
            val v = s.toInt()
            baos.write(v and 0xFF)
            baos.write((v shr 8) and 0xFF)
        }
        return baos.toByteArray()
    }

    companion object {
        private const val SAMPLE_RATE = 22050
    }
}
