package com.stillune.app.immersion

import kotlin.math.*

data class FlowBands(val low: Float = 0f, val mid: Float = 0f, val high: Float = 0f)

// Approximate visual bands from the same session waveform, without another FFT or decoder.
internal fun flowBands(samples: ByteArray, rate: Int): FlowBands {
    if (rate <= 0 || samples.isEmpty()) return FlowBands()
    val slow = 1f - exp(-2f * PI.toFloat() * 180f / rate)
    val fast = 1f - exp(-2f * PI.toFloat() * 3200f / rate)
    var bass = 0f
    var body = 0f
    var low = 0f
    var mid = 0f
    var high = 0f
    for (sample in samples) {
        val x = ((sample.toInt() and 255) - 128) / 128f
        bass += slow * (x - bass)
        body += fast * (x - body)
        low += bass * bass
        mid += (body - bass) * (body - bass)
        high += (x - body) * (x - body)
    }
    fun level(power: Float) = (sqrt(power / samples.size) * 4f).coerceAtMost(1f)
    return FlowBands(level(low), level(mid), level(high))
}

internal class FlowMotion {
    private var time = 0f
    private var speed = 0f
    private var bands = FlowBands()
    private val trail = ArrayDeque<MosaicWave>()
    val active get() = speed > 0f || trail.isNotEmpty() || bands != FlowBands()

    fun touch(x: Float, y: Float) {
        val last = trail.lastOrNull()
        if (last != null && last.age < .045f) return
        if (trail.size >= MOSAIC_WAVE_LIMIT) trail.removeFirst()
        trail.addLast(MosaicWave(x, y, 0f, 1f))
    }

    fun advance(dt: Float, playing: Boolean, tilt: Tilt, level: Float, target: FlowBands): MosaicFrame {
        fun follow(a: Float, b: Float): Float {
            val value = a + (b - a) * (1f - exp(-dt * 6f))
            return if (value < .001f) 0f else value
        }
        speed = follow(speed, if (playing) 1f else 0f)
        time += dt * speed * (.35f + level * .45f)
        bands = FlowBands(follow(bands.low, target.low), follow(bands.mid, target.mid), follow(bands.high, target.high))
        for (index in trail.indices) trail[index] = trail[index].copy(age = trail[index].age + dt)
        while (trail.isNotEmpty() && trail.first().age >= 1.2f) trail.removeFirst()
        return MosaicFrame(time, energy = level, lightX = tilt.x, lightY = tilt.y, waves = trail.toList(), bands = bands)
    }
}
