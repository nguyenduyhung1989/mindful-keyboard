// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The crop frame: biggest frame, moving, zooming, pixel conversion and turning, plus the blur. */
class ThemeCropTest {
    private fun shape(frame: CropRect, w: Int, h: Int) = frame.width * w / (frame.height * h)

    private fun assertShape(frame: CropRect, w: Int, h: Int) {
        assertTrue(abs(shape(frame, w, h) - ThemeCrop.ASPECT) < 0.01f, "shape ${shape(frame, w, h)}")
    }

    @Test fun fullFrameFillsTheHeightOfAWidePhotoAndTheWidthOfATallPhoto() {
        val wide = ThemeCrop.fullFrame(4000, 1000)
        assertEquals(0f, wide.top, 0.0001f)
        assertEquals(1f, wide.bottom, 0.0001f)
        assertTrue(wide.width < 1f)
        assertShape(wide, 4000, 1000)

        val tall = ThemeCrop.fullFrame(1000, 4000)
        assertEquals(0f, tall.left, 0.0001f)
        assertEquals(1f, tall.right, 0.0001f)
        assertTrue(tall.height < 0.5f)
        assertShape(tall, 1000, 4000)
    }

    @Test fun theFullFrameIsInTheMiddle() {
        val f = ThemeCrop.fullFrame(3000, 2000)
        assertEquals(0.5f, f.centerX, 0.0001f)
        assertEquals(0.5f, f.centerY, 0.0001f)
        assertTrue(ThemeCrop.isValid(f, 3000, 2000))
    }

    @Test fun movingKeepsTheFrameInsideThePhoto() {
        val f = ThemeCrop.fullFrame(3000, 3000)
        val up = ThemeCrop.move(f, -5f, -5f)
        assertEquals(0f, up.left, 0.0001f)
        assertEquals(0f, up.top, 0.0001f)
        val down = ThemeCrop.move(f, 5f, 5f)
        assertEquals(1f, down.right, 0.0001f)
        assertEquals(1f, down.bottom, 0.0001f)
        assertEquals(f.width, down.width, 0.0001f)
        assertEquals(f.height, down.height, 0.0001f)
        val small = ThemeCrop.move(f, 0f, 0.1f)
        assertEquals(f.top + 0.1f, small.top, 0.0001f)
    }

    @Test fun zoomingKeepsTheShapeTheCentreAndTheLimits() {
        val w = 3000
        val h = 2000
        val f = ThemeCrop.fullFrame(w, h)
        val smaller = ThemeCrop.zoom(f, 0.5f, w, h)
        assertEquals(f.width * 0.5f, smaller.width, 0.001f)
        assertShape(smaller, w, h)
        assertEquals(f.centerX, smaller.centerX, 0.001f)
        assertEquals(f.centerY, smaller.centerY, 0.001f)

        val tiny = ThemeCrop.zoom(f, 0.0001f, w, h)
        assertEquals(f.width * ThemeCrop.MIN_ZOOM, tiny.width, 0.001f)
        val huge = ThemeCrop.zoom(smaller, 100f, w, h)
        assertEquals(f.width, huge.width, 0.001f)
        assertTrue(ThemeCrop.isValid(huge, w, h))
    }

    @Test fun zoomingNextToTheEdgePushesTheFrameBackInside() {
        val w = 3000
        val h = 3000
        val f = ThemeCrop.move(ThemeCrop.zoom(ThemeCrop.fullFrame(w, h), 0.4f, w, h), 5f, 5f) // in the bottom right corner
        val bigger = ThemeCrop.zoom(f, 2f, w, h)
        assertTrue(bigger.right <= 1.0001f && bigger.bottom <= 1.0001f && bigger.left >= -0.0001f && bigger.top >= -0.0001f)
        assertShape(bigger, w, h)
    }

    @Test fun theZoomLevelRunsFromTheMinimumToOneAndRoundTrips() {
        val w = 2400
        val h = 1800
        val full = ThemeCrop.fullFrame(w, h)
        assertEquals(1f, ThemeCrop.zoomLevel(full, w, h), 0.0001f)
        val half = ThemeCrop.withZoomLevel(full, 0.5f, w, h)
        assertEquals(0.5f, ThemeCrop.zoomLevel(half, w, h), 0.001f)
        assertEquals(ThemeCrop.MIN_ZOOM, ThemeCrop.zoomLevel(ThemeCrop.withZoomLevel(full, 0f, w, h), w, h), 0.001f)
    }

    @Test fun pixelsAreWholeNumbersInsideThePhoto() {
        val r = ThemeCrop.toPixels(CropRect(0.25f, 0.1f, 0.75f, 0.6f), 1000, 800)
        assertEquals(PixelRect(250, 80, 750, 480), r)
        assertEquals(500, r.width)
        assertEquals(400, r.height)
        val edge = ThemeCrop.toPixels(CropRect(-0.2f, -0.2f, 1.4f, 1.4f), 1000, 800)
        assertEquals(PixelRect(0, 0, 1000, 800), edge)
        val empty = ThemeCrop.toPixels(CropRect(0.5f, 0.5f, 0.5f, 0.5f), 1000, 800)
        assertTrue(empty.width >= 1 && empty.height >= 1)
    }

    @Test fun turningSwapsTheSizeOnOddTurnsAndWrapsAround() {
        assertEquals(400 to 300, ThemeCrop.rotatedSize(400, 300, 0))
        assertEquals(300 to 400, ThemeCrop.rotatedSize(400, 300, 1))
        assertEquals(400 to 300, ThemeCrop.rotatedSize(400, 300, 2))
        assertEquals(300 to 400, ThemeCrop.rotatedSize(400, 300, 3))
        assertEquals(300 to 400, ThemeCrop.rotatedSize(400, 300, -1))
        assertEquals(3, ThemeCrop.normalizeTurns(-1))
        assertEquals(0, ThemeCrop.normalizeTurns(8))
    }

    @Test fun aFrameThatDoesNotMatchTheKeyboardShapeOrLeavesThePhotoIsNotValid() {
        assertFalse(ThemeCrop.isValid(CropRect(0f, 0f, 1f, 1f), 1000, 1000))
        assertFalse(ThemeCrop.isValid(CropRect(-0.1f, 0f, 0.9f, 0.5f), 1900, 1000))
        assertTrue(ThemeCrop.isValid(CropRect(0f, 0f, 1f, 1f), 1900, 1000))
    }

    // ---- blur ----

    @Test fun noBlurChangesNothing() {
        val pixels = IntArray(16) { 0xFF000000.toInt() or (it * 16) }
        val copy = pixels.copyOf()
        ThemeBlur.blur(pixels, 4, 4, 0)
        assertTrue(copy.contentEquals(pixels))
    }

    @Test fun blurKeepsAFlatPictureFlat() {
        val flat = IntArray(30 * 20) { 0xFF336699.toInt() }
        ThemeBlur.blur(flat, 30, 20, 7)
        assertTrue(flat.all { it == 0xFF336699.toInt() })
    }

    @Test fun blurSoftensAnEdgeAndKeepsTheBrightnessAboutTheSame() {
        val w = 40
        val h = 10
        val black = 0xFF000000.toInt()
        val white = 0xFFFFFFFF.toInt()
        val pixels = IntArray(w * h) { if (it % w < w / 2) black else white }
        val before = pixels.sumOf { it and 0xFF }
        ThemeBlur.blur(pixels, w, h, 4)
        val row = IntArray(w) { pixels[it] and 0xFF }
        assertTrue(row[w / 2 - 1] in 1..254 && row[w / 2] in 1..254, "the edge is soft: ${row[w / 2 - 1]} ${row[w / 2]}")
        assertTrue(row.toList().zipWithNext().all { (a, b) -> b >= a }, "no ringing")
        assertTrue(abs(pixels.sumOf { it and 0xFF } - before) < before * 0.02)
        assertEquals(0xFF, pixels[0] ushr 24)
    }

    @Test fun moreBlurSoftensMore() {
        fun middleGap(radius: Int): Int {
            val w = 60
            val px = IntArray(w * 4) { if (it % w < w / 2) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
            ThemeBlur.blur(px, w, 4, radius)
            return (px[w / 2 + 3] and 0xFF) - (px[w / 2 - 4] and 0xFF)
        }
        assertTrue(middleGap(2) > middleGap(10))
    }
}
