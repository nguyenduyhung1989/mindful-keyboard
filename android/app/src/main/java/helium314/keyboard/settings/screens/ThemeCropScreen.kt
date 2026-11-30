// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import helium314.keyboard.keyboard.theme.CropRect
import helium314.keyboard.keyboard.theme.ThemeBackground
import helium314.keyboard.keyboard.theme.ThemeBitmaps
import helium314.keyboard.keyboard.theme.ThemeBlur
import helium314.keyboard.keyboard.theme.ThemeCrop
import helium314.keyboard.latin.R
import helium314.keyboard.settings.SearchScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The screen that crops a photo for the keyboard background: a frame in the shape of the keyboard that is dragged (or pinched)
 * over the photo, a slider for the size of the frame, turn buttons and a blur slider. [initial] holds the photo's file name
 * and the earlier choices; [onDone] gets the finished choices (with the average colour still unknown).
 */
@Composable
fun ThemeCropScreen(initial: ThemeBackground.Photo, onDone: (ThemeBackground.Photo) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    var spec by rememberSaveable(stateSaver = photoSaver) { mutableStateOf(initial) }
    val source by produceState<Bitmap?>(null, initial.source) {
        value = withContext(Dispatchers.IO) { ThemeBitmaps.loadSource(context, initial.source) }
    }
    val bitmap = source
    val turned = remember(bitmap, spec.turns) { bitmap?.let { ThemeBitmaps.turned(it, spec.turns) } }

    SearchScreen<Unit>(
        onClickBack = onCancel,
        title = { Text(stringResource(R.string.theme_crop_title)) },
        filteredItems = { emptyList() },
        itemContent = { },
        compactTitle = true, // MindfulKey: these screens need all the room, so the title bar stays small
        icon = {
            IconButton(onClick = { onDone(spec) }, enabled = turned != null) {
                Icon(painterResource(R.drawable.ic_theme_check), stringResource(R.string.theme_crop_done))
            }
        },
        content = {
            Column(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.theme_crop_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (turned != null) {
                        CropArea(turned, spec.crop) { spec = spec.copy(crop = it) }
                    }
                }
                if (turned != null) {
                    val level = ThemeCrop.zoomLevel(spec.crop, turned.width, turned.height)
                    Text(stringResource(R.string.theme_crop_zoom), style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = level,
                        onValueChange = { spec = spec.copy(crop = ThemeCrop.withZoomLevel(spec.crop, it, turned.width, turned.height)) },
                        valueRange = ThemeCrop.MIN_ZOOM..1f,
                    )
                    Text(stringResource(R.string.theme_crop_blur), style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = spec.blur.toFloat(),
                        onValueChange = { spec = spec.copy(blur = it.toInt()) },
                        valueRange = 0f..ThemeBlur.MAX_RADIUS.toFloat(),
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        RotateButton(R.drawable.ic_rotate_left, R.string.theme_crop_rotate_left) { spec = rotated(spec, -1, turned.width, turned.height) }
                        RotateButton(R.drawable.ic_rotate_right, R.string.theme_crop_rotate_right) { spec = rotated(spec, 1, turned.width, turned.height) }
                        Box(Modifier.weight(1f))
                        ResultPreview(bitmap, spec, Modifier.height(64.dp).aspectRatio(ThemeCrop.ASPECT))
                    }
                }
            }
        }
    )
}

/** Turns the photo by [direction] quarter turns; the frame starts again as the biggest one that fits the turned photo. */
private fun rotated(spec: ThemeBackground.Photo, direction: Int, width: Int, height: Int): ThemeBackground.Photo {
    val turns = ThemeCrop.normalizeTurns(spec.turns + direction)
    val (w, h) = ThemeCrop.rotatedSize(width, height, direction) // the photo as it is now, turned once more
    return spec.copy(turns = turns, crop = ThemeCrop.fullFrame(w, h))
}

@Composable
private fun RotateButton(icon: Int, description: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(painterResource(icon), stringResource(description), Modifier.size(28.dp))
    }
}

/** What the keyboard will show: the cropped, blurred result at a small size, updated shortly after the last change. */
@Composable
private fun ResultPreview(source: Bitmap?, spec: ThemeBackground.Photo, modifier: Modifier) {
    val current by rememberUpdatedState(spec)
    val result by produceState<Bitmap?>(null, source, spec) {
        delay(150)
        value = if (source == null) null else withContext(Dispatchers.Default) { ThemeBitmaps.renderPhoto(source, current, 360, 190) }
    }
    val shown = result
    if (shown != null) {
        Image(shown.asImageBitmap(), null, modifier.clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
    }
}

/** The photo with a dimmed outside and the frame on top. Dragging moves the frame, pinching changes its size. */
@Composable
private fun CropArea(photo: Bitmap, frame: CropRect, onFrame: (CropRect) -> Unit) {
    val image = remember(photo) { photo.asImageBitmap() }
    val currentFrame by rememberUpdatedState(frame)
    val currentOnFrame by rememberUpdatedState(onFrame)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val maxW = with(density) { maxWidth.toPx() }
        val maxH = with(density) { maxHeight.toPx() }
        val scale = minOf(maxW / photo.width, maxH / photo.height)
        val drawW = photo.width * scale
        val drawH = photo.height * scale
        val handleColor = Color.White
        Canvas(
            Modifier
                .size(with(density) { drawW.toDp() }, with(density) { drawH.toDp() })
                .pointerInput(photo) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        var f = currentFrame
                        if (zoom != 1f) f = ThemeCrop.zoom(f, 1f / zoom, photo.width, photo.height)
                        f = ThemeCrop.move(f, pan.x / drawW, pan.y / drawH)
                        currentOnFrame(f)
                    }
                }
        ) {
            drawImage(image, IntOffset.Zero, IntSize(photo.width, photo.height), IntOffset.Zero, IntSize(size.width.toInt(), size.height.toInt()))
            val left = frame.left * size.width
            val top = frame.top * size.height
            val w = frame.width * size.width
            val h = frame.height * size.height
            // dim everything outside the frame
            val outside = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                addRect(androidx.compose.ui.geometry.Rect(left, top, left + w, top + h))
            }
            drawPath(outside, Color(0x99000000))
            drawFrame(left, top, w, h, handleColor)
        }
    }
}

private fun DrawScope.drawFrame(left: Float, top: Float, w: Float, h: Float, color: Color) {
    val stroke = 2.dp.toPx()
    drawRect(color, Offset(left, top), Size(w, h), style = Stroke(stroke))
    val thin = Stroke(1.dp.toPx())
    val faint = color.copy(alpha = 0.45f)
    for (i in 1..2) {
        drawLine(faint, Offset(left + w * i / 3f, top), Offset(left + w * i / 3f, top + h), thin.width)
        drawLine(faint, Offset(left, top + h * i / 3f), Offset(left + w, top + h * i / 3f), thin.width)
    }
    val corner = 10.dp.toPx()
    for ((cx, cy) in listOf(left to top, left + w to top, left to top + h, left + w to top + h)) {
        drawRoundRect(color, Offset(cx - corner / 2, cy - corner / 2), Size(corner, corner), CornerRadius(2.dp.toPx()))
    }
}
