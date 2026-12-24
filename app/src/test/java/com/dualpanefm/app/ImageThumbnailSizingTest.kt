package com.dualpanefm.app

import com.dualpanefm.app.model.ImageThumbnailSizing
import org.junit.Assert.assertEquals
import org.junit.Test

class ImageThumbnailSizingTest {
    @Test
    fun smallImagesAreNotUpscaledBySampling() {
        assertEquals(1, ImageThumbnailSizing.sampleSize(100, 80, 120))
        assertEquals(1, ImageThumbnailSizing.sampleSize(0, 100, 120))
    }

    @Test
    fun largeLandscapeAndPortraitImagesAreSampled() {
        assertEquals(16, ImageThumbnailSizing.sampleSize(4000, 2000, 128))
        assertEquals(64, ImageThumbnailSizing.sampleSize(4000, 12000, 120))
    }

    @Test
    fun invalidTargetFallsBackToSafeMinimum() {
        assertEquals(
            ImageThumbnailSizing.sampleSize(100, 100, 1),
            ImageThumbnailSizing.sampleSize(100, 100, 0)
        )
    }

    @Test
    fun cacheKeyChangesWhenFileContentChanges() {
        val first = ImageThumbnailSizing.cacheKey("/a.jpg", 10L, 100L, 120)
        assertEquals(first, ImageThumbnailSizing.cacheKey("/a.jpg", 10L, 100L, 120))
        org.junit.Assert.assertNotEquals(first, ImageThumbnailSizing.cacheKey("/a.jpg", 11L, 100L, 120))
    }
}
