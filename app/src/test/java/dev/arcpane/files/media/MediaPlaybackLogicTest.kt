package dev.arcpane.files.media

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaPlaybackLogicTest {
    @Test
    fun formatsDurationsCorrectly() {
        assertEquals("00:00", MediaPlaybackLogic.formatDuration(0L))
        assertEquals("00:00", MediaPlaybackLogic.formatDuration(-5000L))
        assertEquals("01:05", MediaPlaybackLogic.formatDuration(65_000L))
        assertEquals("59:59", MediaPlaybackLogic.formatDuration(3_599_000L))
        assertEquals("1:02:03", MediaPlaybackLogic.formatDuration(3_723_000L))
    }

    @Test
    fun formatsSpeedsCleanly() {
        assertEquals("1.0x", MediaPlaybackLogic.formatSpeed(1.0f))
        assertEquals("1.25x", MediaPlaybackLogic.formatSpeed(1.25f))
        assertEquals("1.5x", MediaPlaybackLogic.formatSpeed(1.5f))
        assertEquals("2.0x", MediaPlaybackLogic.formatSpeed(MediaPlaybackLogic.DEFAULT_LONG_PRESS_BOOST_SPEED))
        assertEquals("0.75x", MediaPlaybackLogic.formatSpeed(0.75f))
        assertEquals("3.0x", MediaPlaybackLogic.formatSpeed(3.0f))
    }

    @Test
    fun wrapsAndClampsPlaylistIndices() {
        assertEquals(0, MediaPlaybackLogic.nextIndex(0, 0))
        assertEquals(1, MediaPlaybackLogic.nextIndex(0, 3))
        assertEquals(0, MediaPlaybackLogic.nextIndex(2, 3, wrap = true))
        assertEquals(2, MediaPlaybackLogic.nextIndex(2, 3, wrap = false))

        assertEquals(2, MediaPlaybackLogic.prevIndex(0, 3, wrap = true))
        assertEquals(0, MediaPlaybackLogic.prevIndex(0, 3, wrap = false))
        assertEquals(1, MediaPlaybackLogic.prevIndex(2, 3))
    }

    @Test
    fun picksNextAudioIndexAcrossRepeatModes() {
        assertEquals(1, MediaPlaybackLogic.pickNextAudioIndex(1, 4, AudioRepeatMode.REPEAT_ONE))
        assertEquals(0, MediaPlaybackLogic.pickNextAudioIndex(3, 4, AudioRepeatMode.LIST))
        val shuffled = MediaPlaybackLogic.pickNextAudioIndex(1, 4, AudioRepeatMode.SHUFFLE, randomSeed = 5)
        assertEquals(true, shuffled in 0..3 && shuffled != 1)
        assertEquals(0, MediaPlaybackLogic.pickNextAudioIndex(0, 1, AudioRepeatMode.SHUFFLE, randomSeed = 9))
    }

    @Test
    fun computesVideoRenderSizeForFitFillAndStretch() {
        // 16:9 video in 1080x1920 portrait screen
        val fit = MediaPlaybackLogic.computeVideoRenderSize(1080, 1920, 1920, 1080, 1f, VideoAspectMode.FIT)
        assertEquals(RenderSize(1080, 608), fit)

        val fill = MediaPlaybackLogic.computeVideoRenderSize(1080, 1920, 1920, 1080, 1f, VideoAspectMode.FILL)
        assertEquals(RenderSize(3413, 1920), fill)

        val stretch = MediaPlaybackLogic.computeVideoRenderSize(1080, 1920, 1920, 1080, 1f, VideoAspectMode.STRETCH)
        assertEquals(RenderSize(1080, 1920), stretch)

        // Unknown video dimensions fallback to container
        val unknown = MediaPlaybackLogic.computeVideoRenderSize(800, 600, 0, 0, 1f, VideoAspectMode.FIT)
        assertEquals(RenderSize(800, 600), unknown)
    }
}
