// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import helium314.keyboard.keyboard.KeyboardTheme
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The picture themes and the background themes: what they are, how readable they are, how they are applied and recognised, and their credits. */
class ImageThemesTest {
    private val art = File("src/main/assets/themes/art")
    private val credits: List<Map<String, String>> = art.resolve("CREDITS.tsv").readLines().filter { it.isNotBlank() }.let { lines ->
        val header = lines.first().split("\t")
        lines.drop(1).map { line -> header.zip(line.split("\t")).toMap() }
    }

    private fun hex(rgb: String) = 0xFF000000.toInt() or rgb.removePrefix("#").toInt(16)

    // ---- what there is ----

    @Test fun thereIsOneThemeForEveryPaintingAndOneForEveryBackground() {
        assertEquals(17, ImageThemes.pictures.size)
        assertEquals(ThemeArt.all.map { ImageThemes.ART_PREFIX + it.id }, ImageThemes.pictures.map { it.id })
        assertEquals(BuiltinBackgrounds.all.map { ImageThemes.BACKGROUND_PREFIX + it.id }, ImageThemes.backgrounds.map { it.id })
        assertEquals(8 + 12, ImageThemes.backgrounds.size)
        assertEquals(ImageThemes.backgrounds + ImageThemes.pictures, ImageThemes.all)
        assertEquals(ImageThemes.all.size, ImageThemes.all.map { it.id }.toSet().size)
        assertTrue(ImageThemes.all.all { it in MindfulThemes.all })
    }

    @Test fun picturesArePremiumAndTheEightOldBackgroundsAreFree() {
        assertTrue(ImageThemes.pictures.all { it.category == ThemeCategory.PICTURE && it.tier == ThemeTier.PREMIUM })
        assertTrue(ImageThemes.backgrounds.all { it.category == ThemeCategory.BACKGROUND })
        assertEquals(
            listOf("dawn", "sea", "forest", "dusk", "night", "dots", "waves", "stripes"),
            BuiltinBackgrounds.all.take(BuiltinBackgrounds.FREE_COUNT).map { it.id },
        )
        ImageThemes.backgrounds.forEachIndexed { i, c ->
            assertEquals(if (i < BuiltinBackgrounds.FREE_COUNT) ThemeTier.FREE else ThemeTier.PREMIUM, c.tier, c.id)
        }
    }

    @Test fun theNewBackgroundsMixGradientsAndEveryPatternKind() {
        val added = BuiltinBackgrounds.all.drop(BuiltinBackgrounds.FREE_COUNT)
        assertEquals(12, added.size)
        assertEquals(BuiltinBackground.Kind.entries.toSet(), added.map { it.kind }.toSet())
        assertEquals(BuiltinBackgrounds.all.size, BuiltinBackgrounds.all.map { it.id }.toSet().size)
        added.forEach { assertTrue(it.colors.size >= 2, it.id) }
    }

    @Test fun everyBackgroundAndPaintingThemeIsBuiltInAndApplyingItWritesItsOwnBackground() {
        ImageThemes.all.forEach { c ->
            val theme = c.userTheme!!
            assertTrue(c.builtIn && !c.isUserMade, c.id)
            assertEquals(c.id, theme.id)
            assertTrue(theme.background.hasImage, c.id)
            assertNull(c.name, c.id) // named by a string resource, not by a stored name
            // the null path of AssetPlan means "a colour-only built-in theme" and would clear the picture
            val fresh = AssetPlan.forApplying(ThemeOwnership(), theme)
            assertEquals(SlotAction.WRITE, fresh.background, c.id)
            assertTrue(fresh.owned.background, c.id)
            assertEquals(SlotAction.WRITE, AssetPlan.forApplying(ThemeOwnership(background = true), theme).background, c.id)
            assertEquals(SlotAction.CLEAR, AssetPlan.forApplying(fresh.owned, null).background, c.id) // a plain colour theme afterwards takes it away
            assertEquals(SlotAction.KEEP, AssetPlan.forApplying(ThemeOwnership(), null).background, c.id)
        }
    }

    @Test fun aPaintingThemeUsesTheAssetOfItsPaintingAndABackgroundThemeItsBuiltinBackground() {
        ImageThemes.pictures.forEach {
            val bg = it.userTheme!!.background as ThemeBackground.Asset
            assertEquals(ImageThemes.ART_PREFIX + bg.id, it.id)
            assertEquals(ThemeArt.byId(bg.id)!!.average, bg.averageColor)
            assertEquals(bg.id, ImageThemes.artworkOf(it)!!.id)
        }
        ImageThemes.backgrounds.forEach {
            val bg = it.userTheme!!.background as ThemeBackground.Builtin
            assertEquals(ImageThemes.BACKGROUND_PREFIX + bg.id, it.id)
            assertNull(ImageThemes.artworkOf(it))
        }
        assertNull(ImageThemes.artworkOf(MindfulThemes.all.first()))
    }

    @Test fun aThemeOfTheUserIsStillTheirOwnAndEditable() {
        val own = UserThemes.choice(UserTheme("user_0000000a", "Của tôi", ThemeBackground.Asset("irises"), KeyboardTheme.STYLE_ROUNDED, true, 0xFFFFFFFF.toInt(), 0xFF37474F.toInt()))
        assertTrue(own.isUserMade)
        assertFalse(own.builtIn)
        assertEquals(ThemeTier.FREE, own.tier)
    }

    // ---- selection ----

    @Test fun theAppliedPaintingOrBackgroundThemeIsRecognisedAsTheSelectedOne() {
        ImageThemes.all.forEach {
            val c = ThemeSelection.changesFor(it)
            assertEquals(it.id, c.colors)
            assertEquals(it.id, c.colorsNight)
            assertNull(c.dayNight)
            assertEquals(it.style, c.style)
            assertEquals(it.borders, c.borders)
            assertNull(c.sound, it.id) // built-in themes leave the user's sound and effect alone
            assertNull(c.effect, it.id)
            assertEquals(it.id, ThemeSelection.selectedId(c.colors, c.colorsNight, false), it.id)
            assertEquals(it.id, ThemeSelection.selectedId(c.colors, c.colorsNight, true), it.id)
            assertEquals(it, MindfulThemes.byId(it.id))
            assertEquals(it, MindfulThemes.ownById(it.id)) // what the keyboard looks up to draw the colours
        }
    }

    @Test fun theKeyboardDrawsTheColoursOfTheTheme() {
        ImageThemes.all.forEach { assertEquals(it.palette, MindfulThemes.ownById(it.id)!!.palette, it.id) }
    }

    // ---- readability ----

    @Test fun labelsOnKeysOverEveryPaintingReachTheLabelContrast() {
        ImageThemes.pictures.forEach { choice ->
            val p = choice.palette
            val keysAverage = ImageThemes.artworkOf(choice)!!.keysAverage
            assertEquals(ImageThemes.PICTURE_KEY_ALPHA, p.keys ushr 24, choice.id)
            assertTrue(ImageThemes.PICTURE_KEY_ALPHA in 0x80 until 0xFF, "${choice.id}: slightly see-through")
            for ((what, key) in listOf("keys" to p.keys, "functional keys" to p.functionalKeys, "space bar" to p.spaceBar)) {
                val shown = ThemeTestColors.blend(key, keysAverage)
                assertTrue(ThemeTestColors.contrast(p.text, shown) >= 4.5, "${choice.id}: label on $what ${ThemeTestColors.contrast(p.text, shown)}")
                assertTrue(ThemeTestColors.contrast(ThemeTestColors.blend(p.hintText, shown), shown) >= 3.0, "${choice.id}: hint on $what")
            }
            assertTrue(ThemeTestColors.contrast(ThemeTestColors.blend(p.spaceBarText, ThemeTestColors.blend(p.spaceBar, keysAverage)), ThemeTestColors.blend(p.spaceBar, keysAverage)) >= 3.0, choice.id)
            assertNotEquals(p.keys, p.functionalKeys, choice.id)
        }
    }

    @Test fun lightPaintingsGetLightKeysAndDarkOnesDarkKeys() {
        ImageThemes.pictures.forEach { choice ->
            val light = ThemeTestColors.luminance(ImageThemes.artworkOf(choice)!!.keysAverage) >= 0.2
            val keyLuminance = ThemeTestColors.luminance(choice.palette.keys or 0xFF000000.toInt())
            assertEquals(light, keyLuminance > 0.5, choice.id)
            // light keys carry a dark label, dark keys a light one
            assertEquals(light, ThemeTestColors.luminance(choice.palette.text) < 0.5, choice.id)
        }
        assertTrue(ImageThemes.pictures.any { it.palette.keys and 0xFFFFFF == 0xFFFFFF } && ImageThemes.pictures.any { it.palette.keys and 0xFFFFFF == 0x2A2A2A })
    }

    @Test fun backgroundThemesHaveSolidReadableKeysAndTheStripTextReadsOnTheirBackground() {
        ImageThemes.backgrounds.forEach { choice ->
            val p = choice.palette
            assertEquals(0xFF, p.keys ushr 24, choice.id)
            assertEquals(emptyList(), ThemeTestColors.labelProblems(p).filter { it != ThemeTestColors.TEXT_ON_BACKGROUND }, choice.id)
            assertEquals(emptyList(), ThemeTestColors.hintProblems(p), choice.id)
        }
    }

    @Test fun theStripTextReadsOnTheAverageOfEveryPaintingAndBackground() {
        ImageThemes.all.forEach {
            assertTrue(ThemeTestColors.contrast(it.palette.suggestionText, it.palette.background) >= 4.5, it.id)
            assertTrue(ThemeTestColors.contrast(it.palette.accent, it.palette.background) >= 3.0, "${it.id}: accent")
        }
    }

    // ---- the picture of a painting ----

    @Test fun aPaintingCoversTheKeyboardFromItsMiddleWithoutStretching() {
        // 3:2 painting, keyboard shape 1.9: full width, the middle band of the height
        val r = ThemeArt.coverRect(1440, 960, 1080, 568)
        assertEquals(1440, r.width)
        assertEquals((960 - r.height) / 2, r.top)
        assertEquals(1.9f, r.width.toFloat() / r.height, 0.01f)
        // a taller target takes the full height and the middle of the width
        val tall = ThemeArt.coverRect(1440, 960, 100, 200)
        assertEquals(960, tall.height)
        assertEquals((1440 - tall.width) / 2, tall.left)
        assertEquals(0.5f, tall.width.toFloat() / tall.height, 0.01f)
        // the same shape keeps everything
        assertEquals(PixelRect(0, 0, 360, 240), ThemeArt.coverRect(360, 240, 150, 100))
    }

    @Test fun everyPaintingHasAFullPictureAndAMuchSmallerThumbnailForTiles() {
        ThemeArt.all.forEach {
            val full = File("src/main/assets/${ThemeArt.fullPath(it.id)}")
            val thumb = File("src/main/assets/${ThemeArt.thumbPath(it.id)}")
            assertTrue(full.isFile && thumb.isFile, it.id)
            assertTrue(thumb.length() in 1..60_000, "${it.id} thumbnail ${thumb.length()} bytes")
            assertTrue(thumb.length() * 2 < full.length(), it.id)
        }
        val total = art.listFiles { f -> f.name.endsWith(".webp") }!!.sumOf { it.length() }
        assertTrue(total <= 6_000_000, "the pictures weigh $total bytes")
    }

    // ---- credits ----

    @Test fun everyPictureThemeHasACreditRowAndEveryRowAPictureTheme() {
        val rows = credits.map { it.getValue("id") }
        assertEquals(rows.size, rows.toSet().size)
        assertEquals(rows.map { ImageThemes.ART_PREFIX + it }.sorted(), ImageThemes.pictures.map { it.id }.sorted())
        ImageThemes.pictures.forEach { theme ->
            assertTrue(credits.any { ImageThemes.ART_PREFIX + it.getValue("id") == theme.id }, "no credit for ${theme.id}")
        }
        credits.forEach { row ->
            assertTrue(ImageThemes.pictures.any { it.id == ImageThemes.ART_PREFIX + row.getValue("id") }, "no theme for ${row.getValue("id")}")
        }
    }

    @Test fun everyPaintingIsCcZeroAndHasItsSourceNamed() {
        assertTrue(credits.isNotEmpty())
        credits.forEach { row ->
            val id = row.getValue("id")
            assertEquals("CC0-1.0", row["licence"], id)
            listOf("title", "artist", "date", "museum").forEach { assertTrue(row[it].orEmpty().isNotBlank(), "$id has no $it") }
            assertTrue(row.getValue("object_url").startsWith("https://"), id)
        }
    }

    @Test fun theAverageColoursInTheCodeAreTheOnesInTheCreditsFile() {
        credits.forEach { row ->
            val id = row.getValue("id")
            val painting = ThemeArt.byId(id)!!
            assertEquals(hex(row.getValue("avg_rgb")), painting.average, "$id average")
            assertEquals(hex(row.getValue("avg_keys_rgb")), painting.keysAverage, "$id average under the keys")
        }
    }

    // ---- names ----

    @Test fun thePaintingsHaveTheirEnglishAndVietnameseNames() {
        val expected = mapOf(
            "great_wave" to ("Sóng lừng Kanagawa" to "The Great Wave"),
            "shower_bridge" to ("Mưa rào trên cầu Ōhashi" to "Sudden Shower over Ōhashi"),
            "water_lilies" to ("Hoa súng" to "Water Lilies"),
            "wheat_stacks" to ("Đụn lúa cuối hè" to "Wheat Stacks"),
            "cliff_walk" to ("Vách đá Pourville" to "Cliff Walk at Pourville"),
            "cypresses" to ("Đồng lúa và cây bách" to "Wheat Field with Cypresses"),
            "irises" to ("Hoa diên vĩ" to "Irises"),
            "bedroom" to ("Phòng ngủ ở Arles" to "The Bedroom"),
            "rainy_paris" to ("Phố Paris ngày mưa" to "Paris Street, Rainy Day"),
            "two_sisters" to ("Hai chị em" to "Two Sisters"),
            "sainte_victoire" to ("Núi Sainte-Victoire" to "Mont Sainte-Victoire"),
            "rocky_mountains" to ("Dãy núi Rocky" to "The Rocky Mountains"),
            "heart_of_andes" to ("Trái tim dãy Andes" to "Heart of the Andes"),
            "northeaster" to ("Sóng gió đông bắc" to "Northeaster"),
            "cherry_blossoms_print" to ("Chim én và hoa anh đào" to "Swallows and Cherry Blossoms"),
            "bamboo" to ("Suối trúc mưa xuân" to "Bamboo Stream in Spring Rain"),
            "seurat_jatte" to ("Chủ nhật trên đảo Grande Jatte" to "A Sunday on La Grande Jatte"),
        )
        assertEquals(expected.keys, ThemeArt.all.map { it.id }.toSet())
        val vi = File("src/main/res/values-vi/strings.xml").readText()
        val en = File("src/main/res/values/strings.xml").readText()
        fun text(s: String, id: String) = Regex("""<string name="theme_name_mk_art_$id">([^<]*)</string>""").find(s)!!.groupValues[1]
        expected.forEach { (id, names) ->
            assertEquals(names.first, text(vi, id), id)
            assertEquals(names.second, text(en, id), id)
        }
    }

    @Test fun everyBackgroundHasAThemeNameAndABackgroundNameInBothLanguages() {
        listOf("values", "values-vi").forEach { dir ->
            val strings = File("src/main/res/$dir/strings.xml").readText()
            BuiltinBackgrounds.all.forEach {
                assertTrue(Regex("""<string name="theme_name_mk_bg_${it.id}">[^<]+</string>""").containsMatchIn(strings), "$dir: theme name of ${it.id}")
                assertTrue(Regex("""<string name="bg_name_${it.id}">[^<]+</string>""").containsMatchIn(strings), "$dir: name of ${it.id}")
            }
            assertTrue(Regex("""<string name="theme_bg_art">[^<]+</string>""").containsMatchIn(strings), dir)
        }
        assertTrue(File("src/main/res/values-vi/strings.xml").readText().contains(">Tranh nổi tiếng<"))
    }

    // ---- the Google Drive sync ----

    @Test fun theSyncCodeKnowsNothingAboutThemesSoBuiltInOnesCannotBeUploadedAsTheUsersOwn() {
        // The sync package syncs the learned words only. If it ever starts reading theme data, built-in themes (which are
        // UserTheme objects in memory but never stored) must be left out by ThemeChoice.isUserMade; this test then has to be revisited.
        val files = File("src/main/java/helium314/keyboard/latin/sync").listFiles { f -> f.name.endsWith(".kt") }!!
        assertTrue(files.isNotEmpty())
        files.forEach { file ->
            val text = file.readText()
            listOf("UserTheme", "ThemeStore", "mk_user_themes", "ThemeChoice").forEach { assertFalse(text.contains(it), "${file.name} mentions $it") }
        }
        // and the stored list of the user's themes never holds a built-in one: built-in themes are not part of it
        assertTrue(UserThemes.decode(UserThemes.encode(emptyList())).isEmpty())
    }

    // ---- themes the user saved before the paintings existed ----

    private val json = Json { ignoreUnknownKeys = true }

    @Test fun themesSavedInTheOldFormatStillDecodeExactlyAsBefore() {
        val stored = """[
            {"id":"user_00000001","name":"Màu","background":{"type":"solid","color":-1},"style":"${KeyboardTheme.STYLE_ROUNDED}","borders":true,"keyColor":-1,"labelColor":-13421773},
            {"id":"user_00000002","name":"Nền","background":{"type":"builtin","id":"dawn"},"style":"${KeyboardTheme.STYLE_MATERIAL}","borders":false,"keyColor":-1,"labelColor":-16777216,"fontId":"lora","fontScale":1.2,"sound":null,"effect":null},
            {"id":"user_00000003","name":"Ảnh","background":{"type":"photo","source":"src_0a1b2c3d.jpg","turns":1,"crop":{"left":0.1,"top":0.2,"right":0.9,"bottom":0.7},"blur":8,"average":-12303292},"keyColor":-1,"labelColor":-13421773}
        ]"""
        val themes = UserThemes.decode(stored)
        assertEquals(listOf("user_00000001", "user_00000002", "user_00000003"), themes.map { it.id })
        assertEquals(ThemeBackground.Solid(-1), themes[0].background)
        assertEquals(KeyboardTheme.STYLE_ROUNDED, themes[0].style)
        assertEquals(ThemeBackground.Builtin("dawn"), themes[1].background)
        assertFalse(themes[1].borders)
        assertEquals("lora", themes[1].fontId)
        assertEquals(
            ThemeBackground.Photo("src_0a1b2c3d.jpg", 1, CropRect(0.1f, 0.2f, 0.9f, 0.7f), 8, -12303292),
            themes[2].background,
        )
        assertTrue(themes.all { !it.background.hasImage || it.background !is ThemeBackground.Asset })
        // written again, they still read the same
        assertEquals(themes, UserThemes.decode(UserThemes.encode(themes)))
    }

    @Test fun aPaintingBackgroundIsStoredByIdAndReadBack() {
        val theme = UserTheme("user_0000000b", "Tranh", ThemeBackground.Asset("water_lilies"), KeyboardTheme.STYLE_ROUNDED, true, 0xFFFFFFFF.toInt(), 0xFF37474F.toInt())
        val text = UserThemes.encode(listOf(theme))
        assertTrue(text.contains("\"type\":\"asset\"") && text.contains("water_lilies"), text)
        assertFalse(text.contains(".webp"), "only the id is stored, not a path or a copy")
        assertEquals(listOf(theme), UserThemes.decode(text))
        assertEquals(ThemeArt.byId("water_lilies")!!.average, theme.background.averageColor)
        assertTrue(theme.background.hasImage)
        // an unknown painting (from a newer version) still decodes and falls back to a plain average
        assertEquals(BuiltinBackgrounds.FALLBACK_COLOR, ThemeBackground.Asset("gone").averageColor)
        assertEquals(ThemeBackground.Asset("gone"), json.decodeFromString<ThemeBackground>("""{"type":"asset","id":"gone"}"""))
    }
}
