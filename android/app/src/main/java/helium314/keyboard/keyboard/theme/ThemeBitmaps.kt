// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import helium314.keyboard.latin.utils.DeviceProtectedUtils
import java.io.File
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Everything that draws, reads or writes the pictures of the themes. The pictures never leave the app's private storage. */
object ThemeBitmaps {
    /** The size a background is rendered at when it is saved. */
    const val WIDTH = 1080
    val HEIGHT = (WIDTH / ThemeCrop.ASPECT).roundToInt()
    /** The longest side of the copy of a photo that is kept for editing. */
    private const val MAX_SOURCE_SIDE = 2048
    private const val SOURCE_PREFIX = "src_"
    /** The blur is done on a picture this wide and scaled up again, which is fast and looks the same. */
    private const val BLUR_WIDTH = 360

    fun dir(context: Context): File = File(DeviceProtectedUtils.getFilesDir(context), "user_themes").also { it.mkdirs() }

    /** The finished background of a theme with a photo. */
    fun renderedFile(context: Context, themeId: String) = File(dir(context), "$themeId.jpg")

    fun sourceFile(context: Context, name: String) = File(dir(context), File(name).name)

    /** Draws one of our own backgrounds. */
    fun renderBuiltin(spec: BuiltinBackground, width: Int = WIDTH, height: Int = HEIGHT): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val w = width.toFloat()
        val h = height.toFloat()
        val base = spec.colors.first()
        val accent = spec.colors.last()
        when (spec.kind) {
            BuiltinBackground.Kind.GRADIENT -> {
                paint.shader = LinearGradient(0f, 0f, 0f, h, spec.colors.toIntArray(), null, Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, w, h, paint)
            }
            BuiltinBackground.Kind.DOTS -> {
                canvas.drawColor(base)
                paint.color = accent
                val step = w / 18f
                var row = 0
                var y = step / 2f
                while (y < h + step) {
                    var x = if (row % 2 == 0) step / 2f else step
                    while (x < w + step) {
                        canvas.drawCircle(x, y, step * 0.22f, paint)
                        x += step
                    }
                    y += step * 0.85f
                    row++
                }
            }
            BuiltinBackground.Kind.WAVES -> {
                canvas.drawColor(base)
                paint.color = accent
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = h / 60f
                val gap = h / 9f
                val amplitude = h / 28f
                var y = gap / 2f
                while (y < h + gap) {
                    val path = Path()
                    var x = 0f
                    path.moveTo(0f, y)
                    while (x <= w) {
                        path.lineTo(x, y + amplitude * sin(x / w * 4 * PI).toFloat())
                        x += 6f
                    }
                    canvas.drawPath(path, paint)
                    y += gap
                }
            }
            BuiltinBackground.Kind.STRIPES -> {
                canvas.drawColor(base)
                paint.color = accent
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = w / 70f
                val step = w / 16f
                var x = -h
                while (x < w + h) {
                    canvas.drawLine(x, h, x + h, 0f, paint)
                    x += step
                }
            }
        }
        return bitmap
    }

    /** Copies the photo at [uri] into the app's storage (turned upright, at most [MAX_SOURCE_SIDE] long) and returns its file name, or null if it cannot be read. */
    fun importPhoto(context: Context, uri: Uri, random: () -> Int): String? = try {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            null
        } else {
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_SOURCE_SIDE * 3 / 2) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            val upright = decoded?.let { turnUpright(it, exifRotation(context, uri)) }
            if (upright == null) {
                null
            } else {
                val name = SOURCE_PREFIX + "%08x".format(random()) + ".jpg"
                val scale = MAX_SOURCE_SIDE.toFloat() / max(upright.width, upright.height)
                val scaled = if (scale < 1f)
                    Bitmap.createScaledBitmap(upright, (upright.width * scale).roundToInt(), (upright.height * scale).roundToInt(), true)
                else upright
                sourceFile(context, name).outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                name
            }
        }
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    private fun exifRotation(context: Context, uri: Uri): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return 0
        return try {
            context.contentResolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        } catch (_: Exception) {
            0
        }
    }

    private fun turnUpright(bitmap: Bitmap, degrees: Int): Bitmap =
        if (degrees == 0) bitmap else Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)

    fun loadSource(context: Context, name: String): Bitmap? =
        try { BitmapFactory.decodeFile(sourceFile(context, name).absolutePath) } catch (_: Exception) { null }

    /** The photo turned by [turns] clockwise quarter turns. */
    fun turned(source: Bitmap, turns: Int): Bitmap {
        val t = ThemeCrop.normalizeTurns(turns)
        return if (t == 0) source else Bitmap.createBitmap(source, 0, 0, source.width, source.height, Matrix().apply { postRotate(t * 90f) }, true)
    }

    /** The finished background: [photo] turned, cropped to its frame, scaled to [width] x [height] and blurred. */
    fun renderPhoto(source: Bitmap, photo: ThemeBackground.Photo, width: Int = WIDTH, height: Int = HEIGHT): Bitmap {
        val turned = turned(source, photo.turns)
        val rect = ThemeCrop.toPixels(photo.crop, turned.width, turned.height)
        val cropped = Bitmap.createBitmap(turned, rect.left, rect.top, rect.width, rect.height)
        if (photo.blur <= 0) return Bitmap.createScaledBitmap(cropped, width, height, true)
        val smallWidth = minOf(BLUR_WIDTH, width)
        val smallHeight = (smallWidth.toFloat() * height / width).roundToInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(cropped, smallWidth, smallHeight, true).copy(Bitmap.Config.ARGB_8888, true)
        val pixels = IntArray(smallWidth * smallHeight)
        small.getPixels(pixels, 0, smallWidth, 0, 0, smallWidth, smallHeight)
        ThemeBlur.blur(pixels, smallWidth, smallHeight, photo.blur)
        small.setPixels(pixels, 0, smallWidth, 0, 0, smallWidth, smallHeight)
        return Bitmap.createScaledBitmap(small, width, height, true)
    }

    /** The average colour of a picture, as opaque ARGB. */
    fun averageColor(bitmap: Bitmap): Int {
        val one = Bitmap.createScaledBitmap(bitmap, 1, 1, true)
        return one.getPixel(0, 0) or 0xFF000000.toInt()
    }

    /** Writes the finished background of a photo theme to its file. */
    fun saveRendered(context: Context, themeId: String, bitmap: Bitmap) {
        renderedFile(context, themeId).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }

    /** The background picture of [theme] at the given size, or null for a plain colour. */
    fun backgroundFor(context: Context, theme: UserTheme, width: Int = WIDTH, height: Int = HEIGHT): Bitmap? = when (val bg = theme.background) {
        is ThemeBackground.Solid -> null
        is ThemeBackground.Builtin -> BuiltinBackgrounds.byId(bg.id)?.let { renderBuiltin(it, width, height) }
        is ThemeBackground.Asset -> loadArt(context, bg.id, width, height)
        is ThemeBackground.Photo -> try {
            val file = renderedFile(context, theme.id)
            if (!file.isFile) null else {
                val options = BitmapFactory.Options().apply { inSampleSize = max(1, WIDTH / max(width, 1)).let { Integer.highestOneBit(it) } }
                BitmapFactory.decodeFile(file.absolutePath, options)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * A bundled painting covering [width] x [height] (centre cropped, never stretched), or null if it cannot be read.
     * A tile-sized request reads the small thumbnail (at most [ThemeArt.THUMB_WIDTH] wide, at half or quarter size when
     * even less is wanted) in 16-bit colour, so a grid of paintings stays light; only a bigger request, which is
     * what applying a theme asks for, reads the full picture.
     */
    fun loadArt(context: Context, id: String, width: Int, height: Int): Bitmap? {
        if (ThemeArt.byId(id) == null) return null
        val small = width <= ThemeArt.THUMB_WIDTH
        val options = BitmapFactory.Options()
        if (small) {
            options.inPreferredConfig = Bitmap.Config.RGB_565
            options.inSampleSize = Integer.highestOneBit(max(1, ThemeArt.THUMB_WIDTH / max(width, 1)))
        } else {
            options.inSampleSize = Integer.highestOneBit(max(1, ThemeArt.FULL_WIDTH / max(width, 1))) // a preview needs less than the full picture
        }
        return try {
            val source = context.assets.open(if (small) ThemeArt.thumbPath(id) else ThemeArt.fullPath(id)).use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: return null
            val rect = ThemeArt.coverRect(source.width, source.height, width, height)
            val cropped = Bitmap.createBitmap(source, rect.left, rect.top, rect.width, rect.height)
            if (cropped.width == width && cropped.height == height) cropped
            else Bitmap.createScaledBitmap(cropped, width, height, true)
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    /** Removes the pictures of a theme: its finished background and the copy of the photo. */
    fun deleteFilesOf(context: Context, theme: UserTheme) {
        renderedFile(context, theme.id).delete()
        (theme.background as? ThemeBackground.Photo)?.let { sourceFile(context, it.source).delete() }
    }

    /** Removes the copies of photos that no saved theme uses (left over from a creator that was closed without saving), except [keep]. */
    fun deleteUnusedSources(context: Context, themes: List<UserTheme>, keep: Collection<String> = emptyList()) {
        val used = themes.mapNotNull { (it.background as? ThemeBackground.Photo)?.source }.toSet() + keep
        dir(context).listFiles { f -> f.name.startsWith(SOURCE_PREFIX) && f.name !in used }?.forEach { it.delete() }
    }
}
