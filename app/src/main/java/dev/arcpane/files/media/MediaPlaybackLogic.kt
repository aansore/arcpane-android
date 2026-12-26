package dev.arcpane.files.media

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class VideoAspectMode {
    FIT,
    FILL,
    STRETCH
}

enum class AudioRepeatMode {
    LIST,
    REPEAT_ONE,
    SHUFFLE
}

data class RenderSize(
    val widthPx: Int,
    val heightPx: Int
)

object MediaPlaybackLogic {
    const val DEFAULT_LONG_PRESS_BOOST_SPEED = 2.0f
    const val SEEK_STEP_MS = 10_000L

    val SPEED_PRESETS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f)
    val LONG_PRESS_BOOST_PRESETS = listOf(1.5f, 2.0f, 2.5f, 3.0f)
    val AUDIO_SPEED_PRESETS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

    fun formatDuration(durationMs: Long): String {
        val safeSec = (durationMs.coerceAtLeast(0L) / 1000L)
        val hours = safeSec / 3600L
        val minutes = (safeSec % 3600L) / 60L
        val seconds = safeSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatSpeed(speed: Float): String {
        val rounded = (speed * 100f).roundToInt() / 100f
        return if (abs(rounded - rounded.roundToInt()) < 0.001f) {
            "${rounded.roundToInt()}.0x"
        } else if (abs(rounded * 10f - (rounded * 10f).roundToInt()) < 0.001f) {
            String.format(Locale.US, "%.1fx", rounded)
        } else {
            String.format(Locale.US, "%.2fx", rounded)
        }
    }

    fun nextIndex(currentIndex: Int, size: Int, wrap: Boolean = true): Int {
        if (size <= 0) return 0
        val next = currentIndex + 1
        return when {
            next < size -> next
            wrap -> 0
            else -> size - 1
        }
    }

    fun prevIndex(currentIndex: Int, size: Int, wrap: Boolean = true): Int {
        if (size <= 0) return 0
        val prev = currentIndex - 1
        return when {
            prev >= 0 -> prev
            wrap -> size - 1
            else -> 0
        }
    }

    fun pickNextAudioIndex(
        currentIndex: Int,
        size: Int,
        repeatMode: AudioRepeatMode,
        randomSeed: Int = 0
    ): Int {
        if (size <= 1) return 0
        return when (repeatMode) {
            AudioRepeatMode.REPEAT_ONE -> currentIndex.coerceIn(0, size - 1)
            AudioRepeatMode.LIST -> nextIndex(currentIndex, size, wrap = true)
            AudioRepeatMode.SHUFFLE -> {
                val step = (abs(randomSeed) % (size - 1)) + 1
                (currentIndex.coerceIn(0, size - 1) + step) % size
            }
        }
    }

    fun computeVideoRenderSize(
        containerWidth: Int,
        containerHeight: Int,
        videoWidth: Int,
        videoHeight: Int,
        pixelWidthHeightRatio: Float = 1f,
        mode: VideoAspectMode
    ): RenderSize {
        val cw = containerWidth.coerceAtLeast(1)
        val ch = containerHeight.coerceAtLeast(1)
        if (mode == VideoAspectMode.STRETCH || videoWidth <= 0 || videoHeight <= 0) {
            return RenderSize(cw, ch)
        }
        val ratio = pixelWidthHeightRatio.takeIf { it.isFinite() && it > 0f } ?: 1f
        val effectiveVideoAspect = (videoWidth.toFloat() * ratio) / videoHeight.toFloat()
        val containerAspect = cw.toFloat() / ch.toFloat()

        return when (mode) {
            VideoAspectMode.FIT -> {
                if (effectiveVideoAspect > containerAspect) {
                    val h = max(1, (cw.toFloat() / effectiveVideoAspect).roundToInt())
                    RenderSize(cw, h)
                } else {
                    val w = max(1, (ch.toFloat() * effectiveVideoAspect).roundToInt())
                    RenderSize(w, ch)
                }
            }
            VideoAspectMode.FILL -> {
                if (effectiveVideoAspect > containerAspect) {
                    val w = max(1, (ch.toFloat() * effectiveVideoAspect).roundToInt())
                    RenderSize(w, ch)
                } else {
                    val h = max(1, (cw.toFloat() / effectiveVideoAspect).roundToInt())
                    RenderSize(cw, h)
                }
            }
            VideoAspectMode.STRETCH -> RenderSize(cw, ch)
        }
    }
}
