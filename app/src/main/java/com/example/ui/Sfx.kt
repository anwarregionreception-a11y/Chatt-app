package com.example.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Small built-in sounds made from tones, so no sound files are needed. */
object Sfx {
    private const val RATE = 22050

    private fun play(samples: ShortArray) {
        Thread {
            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep(samples.size * 1000L / RATE + 150)
                track.release()
            } catch (_: Throwable) {
            }
        }.start()
    }

    private class Mix(seconds: Double) {
        val data = FloatArray((seconds * RATE).toInt())
        fun tone(freq: Double, start: Double, dur: Double, vol: Double = 0.4, slideTo: Double = freq, square: Boolean = false) {
            val s0 = (start * RATE).toInt()
            val n = (dur * RATE).toInt()
            var phase = 0.0
            for (i in 0 until n) {
                val idx = s0 + i
                if (idx >= data.size) break
                val t = i.toDouble() / n
                val f = freq + (slideTo - freq) * t
                phase += 2 * PI * f / RATE
                var v = sin(phase)
                if (square) v = if (v > 0) 0.6 else -0.6
                data[idx] += (v * vol * (1 - t) * (1 - t)).toFloat()
            }
        }
        fun noise(start: Double, dur: Double, vol: Double) {
            val s0 = (start * RATE).toInt()
            val n = (dur * RATE).toInt()
            for (i in 0 until n) {
                val idx = s0 + i
                if (idx >= data.size) break
                val t = i.toDouble() / n
                data[idx] += ((Random.nextFloat() * 2 - 1) * vol * (1 - t)).toFloat()
            }
        }
        fun out() = ShortArray(data.size) { (data[it].coerceIn(-1f, 1f) * 32000).toInt().toShort() }
    }

    fun win() {
        val m = Mix(1.0)
        listOf(523.0, 659.0, 784.0, 1047.0).forEachIndexed { i, f -> m.tone(f, i * 0.12, 0.3, 0.35) }
        play(m.out())
    }

    fun lose() {
        val m = Mix(0.9)
        m.tone(330.0, 0.0, 0.3, 0.35, 250.0)
        m.tone(260.0, 0.3, 0.5, 0.35, 120.0)
        play(m.out())
    }

    /** A crowd clapping: many short noise bursts. */
    fun clap() {
        val m = Mix(2.4)
        var t = 0.0
        while (t < 2.0) {
            m.noise(t, 0.035, 0.5)
            t += 0.05 + Random.nextDouble() * 0.07
        }
        var t2 = 0.1
        while (t2 < 2.0) {
            m.noise(t2, 0.03, 0.35)
            t2 += 0.06 + Random.nextDouble() * 0.09
        }
        play(m.out())
    }

    fun click() {
        val m = Mix(0.12)
        m.tone(900.0, 0.0, 0.08, 0.3, 600.0)
        play(m.out())
    }

    fun swish() {
        val m = Mix(0.4)
        m.noise(0.0, 0.3, 0.25)
        m.tone(700.0, 0.0, 0.25, 0.15, 1200.0)
        play(m.out())
    }

    fun thud() {
        val m = Mix(0.3)
        m.tone(120.0, 0.0, 0.2, 0.5, 60.0, true)
        play(m.out())
    }

    fun grab() {
        val m = Mix(0.4)
        m.tone(300.0, 0.0, 0.15, 0.3, 500.0, true)
        m.tone(500.0, 0.15, 0.15, 0.3, 300.0, true)
        play(m.out())
    }

    // ---- Ludo sounds

    /** Dice shaken in a cup: a quick rattle of little clicks. */
    fun ludoRoll() {
        val m = Mix(0.7)
        var t = 0.0
        while (t < 0.55) {
            m.noise(t, 0.02, 0.45)
            m.tone(1400.0 + Random.nextDouble() * 900.0, t, 0.03, 0.18)
            t += 0.045 + Random.nextDouble() * 0.04
        }
        m.tone(260.0, 0.58, 0.1, 0.3, 140.0, true)
        play(m.out())
    }

    /** One step of a token: a short wooden tick. */
    fun ludoStep() {
        val m = Mix(0.1)
        m.tone(760.0, 0.0, 0.06, 0.35, 420.0, true)
        m.noise(0.0, 0.015, 0.2)
        play(m.out())
    }

    /** A token is sent back to its yard. */
    fun ludoKill() {
        val m = Mix(0.6)
        m.tone(620.0, 0.0, 0.2, 0.4, 180.0, true)
        m.tone(300.0, 0.18, 0.3, 0.4, 90.0, true)
        m.noise(0.0, 0.05, 0.3)
        play(m.out())
    }

    /** A token reaches home: a short bright run. */
    fun ludoHome() {
        val m = Mix(0.8)
        listOf(659.0, 784.0, 988.0, 1319.0).forEachIndexed { i, f -> m.tone(f, i * 0.09, 0.25, 0.32) }
        play(m.out())
    }

    /** It is my turn: two soft notes. */
    fun ludoTurn() {
        val m = Mix(0.7)
        m.tone(880.0, 0.0, 0.22, 0.35)
        m.tone(1175.0, 0.16, 0.4, 0.35)
        play(m.out())
    }
}
