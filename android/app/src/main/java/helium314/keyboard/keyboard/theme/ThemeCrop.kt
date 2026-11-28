// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import kotlinx.serialization.Serializable
import kotlin.math.abs

/** The crop frame as fractions (0..1) of the already rotated photo. */
@Serializable
data class CropRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) / 2f
    val centerY get() = (top + bottom) / 2f
}

/** The frame in whole pixels of the rotated photo. */
data class PixelRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
}

/**
 * The maths behind the crop screen, free of any Android class. The frame keeps the shape of the keyboard
 * ([ASPECT], width divided by height), so what the user frames is exactly what the keyboard shows.
 */
object ThemeCrop {
    /** Width divided by height of the area a background covers (a typical keyboard with its suggestion strip). */
    const val ASPECT = 1.9f
    /** The smallest the frame may get, as a part of the biggest frame that fits. */
    const val MIN_ZOOM = 0.25f

    fun normalizeTurns(turns: Int) = ((turns % 4) + 4) % 4

    /** Size in pixels of the photo after [quarterTurns] turns of 90 degrees (every odd turn swaps width and height). */
    fun rotatedSize(width: Int, height: Int, quarterTurns: Int): Pair<Int, Int> =
        if (normalizeTurns(quarterTurns) % 2 == 0) width to height else height to width

    /** The biggest frame with the keyboard's shape that fits the photo, in the middle. */
    fun fullFrame(imageWidth: Int, imageHeight: Int, aspect: Float = ASPECT): CropRect {
        val imageAspect = imageWidth.toFloat() / imageHeight
        val w: Float
        val h: Float
        if (imageAspect >= aspect) { // the photo is wider than the frame: full height
            h = 1f
            w = aspect / imageAspect
        } else {
            w = 1f
            h = imageAspect / aspect
        }
        return CropRect((1f - w) / 2f, (1f - h) / 2f, (1f + w) / 2f, (1f + h) / 2f)
    }

    /** Moves the frame by a fraction of the photo, keeping it inside the photo. */
    fun move(frame: CropRect, dx: Float, dy: Float): CropRect {
        val x = (frame.left + dx).coerceIn(0f, 1f - frame.width)
        val y = (frame.top + dy).coerceIn(0f, 1f - frame.height)
        return CropRect(x, y, x + frame.width, y + frame.height)
    }

    /**
     * Scales the frame around its centre by [factor] (above 1 is bigger). The size stays between the smallest
     * ([MIN_ZOOM]) and the biggest frame that fits, and the frame is moved back inside the photo if it sticks out.
     */
    fun zoom(frame: CropRect, factor: Float, imageWidth: Int, imageHeight: Int, aspect: Float = ASPECT): CropRect {
        val max = fullFrame(imageWidth, imageHeight, aspect)
        val newWidth = (frame.width * factor).coerceIn(max.width * MIN_ZOOM, max.width)
        val newHeight = newWidth * imageWidth / (aspect * imageHeight) // keeps the shape in pixels
        val x = (frame.centerX - newWidth / 2f).coerceIn(0f, 1f - newWidth)
        val y = (frame.centerY - newHeight / 2f).coerceIn(0f, 1f - newHeight)
        return CropRect(x, y, x + newWidth, y + newHeight)
    }

    /** The zoom of [frame] between [MIN_ZOOM] (smallest) and 1 (biggest), for a slider. */
    fun zoomLevel(frame: CropRect, imageWidth: Int, imageHeight: Int, aspect: Float = ASPECT): Float {
        val max = fullFrame(imageWidth, imageHeight, aspect)
        return (frame.width / max.width).coerceIn(MIN_ZOOM, 1f)
    }

    /** The frame for a zoom level (see [zoomLevel]), around the centre of [frame]. */
    fun withZoomLevel(frame: CropRect, level: Float, imageWidth: Int, imageHeight: Int, aspect: Float = ASPECT): CropRect {
        val current = zoomLevel(frame, imageWidth, imageHeight, aspect)
        return zoom(frame, level.coerceIn(MIN_ZOOM, 1f) / current, imageWidth, imageHeight, aspect)
    }

    fun toPixels(frame: CropRect, imageWidth: Int, imageHeight: Int): PixelRect {
        val left = (frame.left * imageWidth).toInt().coerceIn(0, imageWidth - 1)
        val top = (frame.top * imageHeight).toInt().coerceIn(0, imageHeight - 1)
        val right = (frame.right * imageWidth).toInt().coerceIn(left + 1, imageWidth)
        val bottom = (frame.bottom * imageHeight).toInt().coerceIn(top + 1, imageHeight)
        return PixelRect(left, top, right, bottom)
    }

    /** True if [frame] lies in the photo and has the shape of the keyboard (with some room for rounding). */
    fun isValid(frame: CropRect, imageWidth: Int, imageHeight: Int, aspect: Float = ASPECT): Boolean {
        if (frame.left < -0.0001f || frame.top < -0.0001f || frame.right > 1.0001f || frame.bottom > 1.0001f) return false
        if (frame.width <= 0f || frame.height <= 0f) return false
        val shape = frame.width * imageWidth / (frame.height * imageHeight)
        return abs(shape - aspect) / aspect < 0.02f
    }
}
