package com.dualpanefm.app.model

object ImageThumbnailSizing {
    /** Largest power-of-two sample that keeps the decoded longest edge at or above target. */
    fun sampleSize(width: Int, height: Int, targetEdgePx: Int): Int {
        if (width <= 0 || height <= 0) return 1
        val target = targetEdgePx.coerceAtLeast(1)
        val longest = maxOf(width, height)
        var sample = 1
        while (sample <= longest / 2 && longest / (sample * 2) >= target) {
            sample *= 2
        }
        return sample
    }

    fun cacheKey(path: String, lastModified: Long, sizeBytes: Long, targetEdgePx: Int): String =
        "$path|$lastModified|$sizeBytes|${targetEdgePx.coerceAtLeast(1)}"
}
