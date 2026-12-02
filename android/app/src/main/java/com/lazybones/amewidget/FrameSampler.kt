package com.lazybones.amewidget

/**
 * Decides which GIF frames a home screen widget shows. The widget flips between
 * its frames at one fixed speed, so a GIF with uneven frame timing is resampled
 * onto that steady tick, and long holds are shortened.
 */
object FrameSampler {
    const val TICK_MS = 120
    private const val MAX_HOLD_MS = 480

    /**
     * Returns, for each tick of the widget's loop, the index of the GIF frame to show.
     * At most [maxTicks] ticks, using at most [maxUnique] different frames (to limit memory).
     */
    fun plan(delaysMs: List<Int>, maxTicks: Int, maxUnique: Int): List<Int> {
        if (delaysMs.isEmpty()) return emptyList()
        val delays = delaysMs.map { it.coerceIn(1, MAX_HOLD_MS) }
        val total = delays.sum()
        val ticks = ((total + TICK_MS / 2) / TICK_MS).coerceIn(1, maxTicks)
        val perTick = total.toDouble() / ticks

        val frames = IntArray(ticks)
        var frame = 0
        var frameEnd = delays[0].toDouble()
        for (t in 0 until ticks) {
            val time = (t + 0.5) * perTick
            while (time >= frameEnd && frame < delays.size - 1) {
                frame++
                frameEnd += delays[frame]
            }
            frames[t] = frame
        }

        val distinct = frames.toSortedSet().toList()
        if (distinct.size <= maxUnique) return frames.toList()
        val kept = (0 until maxUnique).map { distinct[it * distinct.size / maxUnique] }
        return frames.map { f -> kept.lastOrNull { it <= f } ?: kept.first() }
    }
}
