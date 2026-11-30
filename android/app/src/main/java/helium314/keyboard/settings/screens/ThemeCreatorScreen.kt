// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings.screens

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.RadioButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import helium314.keyboard.keyboard.KeyboardTheme
import helium314.keyboard.keyboard.internal.TouchEffectPainter
import helium314.keyboard.keyboard.internal.TouchEffectPool
import helium314.keyboard.keyboard.internal.TouchEffects
import helium314.keyboard.keyboard.theme.Artwork
import helium314.keyboard.keyboard.theme.BuiltinBackground
import helium314.keyboard.keyboard.theme.BuiltinBackgrounds
import helium314.keyboard.keyboard.theme.ThemeArt
import helium314.keyboard.keyboard.theme.ThemeBackground
import helium314.keyboard.keyboard.theme.ThemeBitmaps
import helium314.keyboard.keyboard.theme.ThemeContrast
import helium314.keyboard.keyboard.theme.ThemeCrop
import helium314.keyboard.keyboard.theme.ThemeFonts
import helium314.keyboard.keyboard.theme.ThemePreviewDrawable
import helium314.keyboard.keyboard.theme.ThemeStore
import helium314.keyboard.keyboard.theme.UserTheme
import helium314.keyboard.keyboard.theme.UserThemes
import helium314.keyboard.latin.KeySoundPlayer
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.KeySounds
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.getStringResourceOrName
import helium314.keyboard.settings.SearchScreen
import helium314.keyboard.settings.dialogs.ColorPickerDialog
import helium314.keyboard.settings.dialogs.TextInputDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

private val themeJson = Json { ignoreUnknownKeys = true }

private val themeSaver = Saver<UserTheme, String>(
    save = { themeJson.encodeToString(UserTheme.serializer(), it) },
    restore = { themeJson.decodeFromString(UserTheme.serializer(), it) },
)

/** Saves the crop screen's choices over a turn of the screen. */
internal val photoSaver = Saver<ThemeBackground.Photo, String>(
    save = { themeJson.encodeToString(ThemeBackground.Photo.serializer(), it) },
    restore = { themeJson.decodeFromString(ThemeBackground.Photo.serializer(), it) },
)

private val photoOrNullSaver = Saver<ThemeBackground.Photo?, String>(
    save = { it?.let { photo -> themeJson.encodeToString(ThemeBackground.Photo.serializer(), photo) } ?: "" },
    restore = { if (it.isEmpty()) null else themeJson.decodeFromString(ThemeBackground.Photo.serializer(), it) },
)

private fun argb(rgb: Long) = (rgb or 0xFF000000L).toInt()

private val BACKGROUND_COLORS = listOf(
    0xE8EAED, 0xFFFFFF, 0xDCE8DA, 0xEBE0CB, 0xD6E6F3, 0xF6DDE7, 0xD3D8DA, 0x263238, 0x16202E, 0x2B2620, 0x121415, 0x000000,
).map { argb(it.toLong()) }
private val KEY_COLORS = listOf(
    0xFFFFFF, 0xF4F8F1, 0xFEF5F8, 0xF3F8FC, 0xFBF6EA, 0xCCCED5, 0x364248, 0x243246, 0x40382E, 0x23272A, 0x000000,
).map { argb(it.toLong()) }
private val LABEL_COLORS = listOf(
    0x37474F, 0x000000, 0xFFFFFF, 0x1F3A2B, 0x1B3550, 0x5A1F3A, 0xE6EDF7, 0xF2E8D5, 0xB5457A, 0x2F6FA8,
).map { argb(it.toLong()) }

/** The size of the preview picture of the background that is built on the creator screen. */
private const val PREVIEW_WIDTH = 540
private const val PREVIEW_HEIGHT = 284

/**
 * "Tạo chủ đề": a live preview of the keyboard on top, and tabs for the background, the keys and the font.
 * [editId] is the theme to change, or null to make a new one. The check mark saves the theme as one of the user's own.
 */
@Composable
fun ThemeCreatorScreen(editId: String?, onClickBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initial = remember {
        editId?.let { id -> ThemeStore.userThemes(context).firstOrNull { it.id == id } }
            ?: UserThemes.blank(ThemeStore.newThemeId(context), "")
    }
    var theme by rememberSaveable(stateSaver = themeSaver) { mutableStateOf(initial) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var cropping by rememberSaveable(stateSaver = photoOrNullSaver) { mutableStateOf<ThemeBackground.Photo?>(null) }
    var showName by rememberSaveable { mutableStateOf(false) }
    var saving by rememberSaveable { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val name = withContext(Dispatchers.IO) { ThemeBitmaps.importPhoto(context, uri) { ThemeStore.randomInt() } }
            if (name == null) {
                Toast.makeText(context, R.string.theme_photo_error, Toast.LENGTH_SHORT).show()
            } else {
                val size = withContext(Dispatchers.IO) { ThemeBitmaps.loadSource(context, name) }
                if (size != null)
                    cropping = ThemeBackground.Photo(name, 0, ThemeCrop.fullFrame(size.width, size.height), 0, theme.background.averageColor)
            }
        }
    }

    val photo = cropping
    if (photo != null) {
        ThemeCropScreen(
            initial = photo,
            onDone = { done ->
                scope.launch {
                    val average = withContext(Dispatchers.Default) {
                        ThemeBitmaps.loadSource(context, done.source)?.let {
                            ThemeBitmaps.averageColor(ThemeBitmaps.renderPhoto(it, done, 120, 64))
                        }
                    } ?: done.average
                    theme = theme.copy(background = done.copy(average = average))
                    cropping = null
                }
            },
            onCancel = { cropping = null },
        )
        return
    }

    val background by produceState<Bitmap?>(null, theme.background) {
        value = withContext(Dispatchers.Default) {
            when (val bg = theme.background) {
                is ThemeBackground.Solid -> null
                is ThemeBackground.Builtin -> BuiltinBackgrounds.byId(bg.id)?.let { ThemeBitmaps.renderBuiltin(it, PREVIEW_WIDTH, PREVIEW_HEIGHT) }
                is ThemeBackground.Asset -> ThemeBitmaps.loadArt(context, bg.id, PREVIEW_WIDTH, PREVIEW_HEIGHT) // MindfulKey: a bundled painting
                is ThemeBackground.Photo -> ThemeBitmaps.loadSource(context, bg.source)?.let { ThemeBitmaps.renderPhoto(it, bg, PREVIEW_WIDTH, PREVIEW_HEIGHT) }
            }
        }
    }
    val typeface = remember(theme.fontId) { ThemePreviewDrawable.typefaceOf(context, theme.fontId) }
    val drawable = remember(theme, background, typeface) {
        ThemePreviewDrawable(UserThemes.choice(theme), background, typeface, theme.fontScale)
    }
    val issues = UserThemes.contrastIssues(theme)

    SearchScreen<Unit>(
        onClickBack = onClickBack,
        title = { Text(stringResource(if (editId == null) R.string.theme_create else R.string.theme_edit_title)) },
        filteredItems = { emptyList() },
        itemContent = { },
        compactTitle = true, // MindfulKey: these screens need all the room, so the title bar stays small
        icon = {
            IconButton(onClick = { showName = true }, enabled = !saving) {
                Icon(painterResource(R.drawable.ic_theme_check), stringResource(R.string.theme_save_desc))
            }
        },
        content = {
            Column(Modifier.fillMaxSize()) {
                KeyboardPreview(drawable, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                if (issues.isNotEmpty()) {
                    Text(
                        stringResource(
                            if (ThemeContrast.Issue.LABEL_ON_KEY in issues) R.string.theme_contrast_keys else R.string.theme_contrast_background
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.errorContainer).padding(10.dp),
                    )
                }
                val tabs = listOf(R.string.theme_tab_background, R.string.theme_tab_keys, R.string.theme_tab_font, R.string.theme_tab_sound, R.string.theme_tab_effect)
                ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp, modifier = Modifier.padding(top = 8.dp)) {
                    tabs.forEachIndexed { i, title ->
                        Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(title)) })
                    }
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (tab) {
                        0 -> BackgroundTab(
                            theme = theme,
                            onTheme = { theme = it },
                            onPickPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            onCropAgain = { (theme.background as? ThemeBackground.Photo)?.let { cropping = it } },
                        )
                        1 -> KeysTab(theme) { theme = it }
                        2 -> FontTab(theme) { theme = it }
                        3 -> SoundTab(theme) { theme = it }
                        else -> EffectTab(theme) { theme = it }
                    }
                }
            }
        }
    )

    if (showName) {
        val defaultName = stringResource(R.string.theme_default_name)
        val existing = remember { ThemeStore.userThemes(context).map { it.name } }
        TextInputDialog(
            onDismissRequest = { showName = false },
            onConfirmed = { text ->
                showName = false
                saving = true
                val named = theme.copy(name = text.trim().ifBlank { theme.name.ifBlank { UserThemes.defaultName(defaultName, existing) } })
                scope.launch {
                    withContext(Dispatchers.IO) {
                        val rendered = (named.background as? ThemeBackground.Photo)?.let { photo ->
                            ThemeBitmaps.loadSource(context, photo.source)?.let { ThemeBitmaps.renderPhoto(it, photo) }
                        }
                        ThemeStore.saveUserTheme(context, named, rendered)
                    }
                    Toast.makeText(context, R.string.theme_saved, Toast.LENGTH_SHORT).show()
                    onClickBack()
                }
            },
            title = { Text(stringResource(R.string.theme_name_dialog_title)) },
            confirmButtonText = stringResource(R.string.save),
            initialText = theme.name.ifBlank { UserThemes.defaultName(defaultName, existing) },
            textInputLabel = { Text(stringResource(R.string.theme_name_field)) },
        )
    }
}

@Composable
private fun KeyboardPreview(drawable: ThemePreviewDrawable, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.theme_preview_desc)
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.widthIn(max = 380.dp).fillMaxWidth().aspectRatio(ThemeCrop.ASPECT)
                .clip(RoundedCornerShape(10.dp)).semantics { contentDescription = description }
        ) {
            drawIntoCanvas {
                drawable.setBounds(0, 0, size.width.toInt(), size.height.toInt())
                drawable.draw(it.nativeCanvas)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) = Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

// ---- Nền ----

@Composable
private fun BackgroundTab(theme: UserTheme, onTheme: (UserTheme) -> Unit, onPickPhoto: () -> Unit, onCropAgain: () -> Unit) {
    SectionTitle(stringResource(R.string.theme_bg_photo))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onPickPhoto, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.theme_pick_photo)) }
        if (theme.background is ThemeBackground.Photo) {
            OutlinedButton(onClick = onCropAgain, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.theme_photo_edit)) }
        }
        Text(
            stringResource(R.string.theme_photo_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    SectionTitle(stringResource(R.string.theme_bg_builtin))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BuiltinBackgrounds.all.forEach { spec ->
            BuiltinTile(spec, selected = (theme.background as? ThemeBackground.Builtin)?.id == spec.id) {
                onTheme(theme.copy(background = ThemeBackground.Builtin(spec.id)))
            }
        }
    }
    SectionTitle(stringResource(R.string.theme_bg_art)) // MindfulKey: the bundled paintings, stored by id only
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(ThemeArt.all, key = { it.id }) { art ->
            ArtTile(art, selected = (theme.background as? ThemeBackground.Asset)?.id == art.id) {
                onTheme(theme.copy(background = ThemeBackground.Asset(art.id)))
            }
        }
    }
    SectionTitle(stringResource(R.string.theme_bg_color))
    ColorChoice(
        colors = BACKGROUND_COLORS,
        selected = (theme.background as? ThemeBackground.Solid)?.color,
        onPick = { onTheme(theme.copy(background = ThemeBackground.Solid(it))) },
    )
}

@Composable
private fun BuiltinTile(spec: BuiltinBackground, selected: Boolean, onClick: () -> Unit) {
    val bitmap = remember(spec.id) { ThemeBitmaps.renderBuiltin(spec, 190, 100) }
    val name = stringResource(spec.nameRes)
    Column(Modifier.widthIn(max = 96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val shape = RoundedCornerShape(8.dp)
        Image(
            bitmap.asImageBitmap(), name,
            Modifier.size(96.dp, 52.dp).clip(shape).clickable(onClick = onClick)
                .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape),
            contentScale = ContentScale.Crop,
        )
        Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1, textAlign = TextAlign.Center)
    }
}

/** A painting to pick as the background; it shows the small thumbnail only. */
@Composable
private fun ArtTile(art: Artwork, selected: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val bitmap = remember(art.id) { ThemeBitmaps.loadArt(context, art.id, 190, 100) }
    val name = stringResource(art.nameRes)
    Column(Modifier.widthIn(max = 96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val shape = RoundedCornerShape(8.dp)
        val frame = Modifier.size(96.dp, 52.dp).clip(shape).clickable(onClick = onClick)
            .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
        if (bitmap != null) Image(bitmap.asImageBitmap(), name, frame, contentScale = ContentScale.Crop)
        else Box(frame.background(MaterialTheme.colorScheme.surfaceVariant))
        Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

// ---- Phím ----

@Composable
private fun KeysTab(theme: UserTheme, onTheme: (UserTheme) -> Unit) {
    val context = LocalContext.current
    SectionTitle(stringResource(R.string.theme_key_style))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KeyboardTheme.STYLES.forEach { style ->
            FilterChip(
                selected = theme.style == style,
                onClick = { onTheme(theme.copy(style = style)) },
                label = { Text(style.getStringResourceOrName("style_name_", context)) },
            )
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.theme_key_borders), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = theme.borders, onCheckedChange = { onTheme(theme.copy(borders = it)) })
    }
    SectionTitle(stringResource(R.string.theme_key_color))
    ColorChoice(KEY_COLORS, theme.keyColor) { onTheme(theme.copy(keyColor = it)) }
    SectionTitle(stringResource(R.string.theme_label_color))
    ColorChoice(LABEL_COLORS, theme.labelColor) { onTheme(theme.copy(labelColor = it)) }
}

/** A row of colour dots and one more dot that opens the colour picker. */
@Composable
private fun ColorChoice(colors: List<Int>, selected: Int?, onPick: (Int) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    val opaque = selected?.let { it or 0xFF000000.toInt() }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        colors.forEach { color ->
            val chosen = opaque == color
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(Color(color))
                    .border(if (chosen) 3.dp else 1.dp, if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                    .clickable { onPick(color) }
            )
        }
        val custom = opaque != null && opaque !in colors
        val other = stringResource(R.string.theme_color_other)
        Box(
            Modifier.size(40.dp).clip(CircleShape)
                .background(if (custom) Color(opaque!!) else MaterialTheme.colorScheme.surfaceVariant)
                .border(BorderStroke(if (custom) 3.dp else 1.dp, if (custom) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline), CircleShape)
                .clickable { showPicker = true }
                .semantics { contentDescription = other },
            contentAlignment = Alignment.Center,
        ) {
            if (!custom) Text("+", style = MaterialTheme.typography.titleMedium)
        }
    }
    if (showPicker) {
        ColorPickerDialog(
            onDismissRequest = { showPicker = false },
            initialColor = opaque ?: colors.first(),
            title = stringResource(R.string.theme_color_pick_title),
            showDefault = false,
            onDefault = { },
            onConfirmed = { showPicker = false; onPick(it or 0xFF000000.toInt()) },
        )
    }
}

// ---- Kiểu chữ ----

@Composable
private fun FontTab(theme: UserTheme, onTheme: (UserTheme) -> Unit) {
    val context = LocalContext.current
    ThemeFonts.all.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { font ->
                val selected = theme.fontId == font.id
                val typeface = remember(font.id) { ThemePreviewDrawable.typefaceOf(context, font.id) }
                val shape = RoundedCornerShape(10.dp)
                val name = font.name ?: stringResource(R.string.theme_font_system)
                Column(
                    Modifier.weight(1f).clip(shape).clickable { onTheme(theme.copy(fontId = font.id)) }
                        .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
                        .height(84.dp).semantics { contentDescription = name },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("Aa", fontSize = 30.sp, fontFamily = typeface?.let { FontFamily(it) } ?: FontFamily.Default)
                    Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }
            repeat(3 - row.size) { Box(Modifier.weight(1f)) }
        }
    }
    Text(stringResource(R.string.theme_font_size) + ": ${(theme.fontScale * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
    Slider(
        value = theme.fontScale,
        onValueChange = { onTheme(theme.copy(fontScale = UserThemes.clampScale(it))) },
        valueRange = UserThemes.MIN_FONT_SCALE..UserThemes.MAX_FONT_SCALE,
    )
}

// ---- Âm thanh ----

/** One line of a list of choices: a radio button and the name. */
@Composable
private fun ChoiceRow(name: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.RadioButton, onClick = onClick).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(horizontal = 12.dp))
        Text(name, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SoundTab(theme: UserTheme, onTheme: (UserTheme) -> Unit) {
    val context = LocalContext.current
    Text(stringResource(R.string.theme_sound_hint), style = MaterialTheme.typography.bodySmall)
    ChoiceRow(stringResource(R.string.theme_keep_mine), theme.sound == null) { onTheme(theme.copy(sound = null)) }
    KeySounds.all.forEach { sound ->
        ChoiceRow(stringResource(sound.nameRes), theme.sound == sound.id) {
            onTheme(theme.copy(sound = sound.id))
            KeySoundPlayer.preview(context, sound.id, context.prefs().getFloat(Settings.PREF_KEYPRESS_SOUND_VOLUME, Defaults.PREF_KEYPRESS_SOUND_VOLUME))
        }
    }
}

// ---- Hiệu ứng ----

@Composable
private fun EffectTab(theme: UserTheme, onTheme: (UserTheme) -> Unit) {
    Text(stringResource(R.string.theme_effect_hint), style = MaterialTheme.typography.bodySmall)
    EffectDemo(theme.effect ?: LocalContext.current.prefs().getString(Settings.PREF_TOUCH_EFFECT, Defaults.PREF_TOUCH_EFFECT), theme.labelColor)
    ChoiceRow(stringResource(R.string.theme_keep_mine), theme.effect == null) { onTheme(theme.copy(effect = null)) }
    TouchEffects.all.forEach { effect ->
        ChoiceRow(stringResource(effect.nameRes), theme.effect == effect.id) { onTheme(theme.copy(effect = effect.id)) }
    }
}

/** A box to try the chosen effect in: it is drawn where the finger touches, with the same code as on the keyboard. */
@Composable
private fun EffectDemo(effect: String?, labelColor: Int) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val pool = remember { TouchEffectPool() }
    val painter = remember(density) { TouchEffectPainter(density) }
    painter.color = labelColor
    var taps by remember { mutableIntStateOf(0) }
    var frame by remember { mutableLongStateOf(0L) }
    val active = TouchEffects.effective(effect, TouchEffects.animatorScale(context))
    LaunchedEffect(taps) {
        while (pool.isBusy(android.os.SystemClock.uptimeMillis())) withFrameMillis { frame = it }
        frame++
    }
    Box(
        Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .pointerInput(active) {
                detectTapGestures(onPress = { at ->
                    pool.spawn(active, at.x, at.y, 44f * density, android.os.SystemClock.uptimeMillis())
                    taps++
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.theme_effect_try), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Canvas(Modifier.fillMaxSize()) {
            if (frame == Long.MIN_VALUE) return@Canvas // reading the frame makes the canvas redraw on every frame while an effect runs
            drawIntoCanvas { painter.draw(it.nativeCanvas, pool, android.os.SystemClock.uptimeMillis()) }
        }
    }
}
