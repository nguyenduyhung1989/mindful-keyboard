// SPDX-License-Identifier: GPL-3.0-only

package helium314.keyboard.keyboard.theme

import helium314.keyboard.keyboard.KeyboardTheme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The themes of the user: storing them, their colours for the keyboard, what applying them writes, the fonts and the contrast warning. */
class UserThemesTest {
    private val photo = ThemeBackground.Photo(
        source = "src_0a1b2c3d.jpg", turns = 1, crop = CropRect(0.1f, 0.2f, 0.9f, 0.7f), blur = 8, average = 0xFF445566.toInt(),
    )

    private fun theme(
        id: String = "user_00000001",
        name: String = "Của tôi",
        background: ThemeBackground = ThemeBackground.Solid(0xFFE8EAED.toInt()),
        keyColor: Int = 0xFFFFFFFF.toInt(),
        labelColor: Int = 0xFF37474F.toInt(),
        fontId: String = ThemeFonts.SYSTEM,
        scale: Float = 1f,
        borders: Boolean = true,
    ) = UserTheme(id, name, background, KeyboardTheme.STYLE_ROUNDED, borders, keyColor, labelColor, fontId, scale)

    // ---- storing ----

    @Test fun everyKindOfBackgroundSurvivesSavingAndReading() {
        val themes = listOf(
            theme("user_00000001", "Màu", ThemeBackground.Solid(0xFF112233.toInt())),
            theme("user_00000002", "Nền có sẵn", ThemeBackground.Builtin("dawn"), fontId = "lora", scale = 1.2f),
            theme("user_00000003", "Ảnh \"đẹp\"", photo, borders = false),
        )
        assertEquals(themes, UserThemes.decode(UserThemes.encode(themes)))
    }

    @Test fun unreadableOrMissingStorageGivesNoThemes() {
        assertEquals(emptyList(), UserThemes.decode(null))
        assertEquals(emptyList(), UserThemes.decode(""))
        assertEquals(emptyList(), UserThemes.decode("not json"))
        assertEquals(emptyList(), UserThemes.decode("[{\"id\": 5}]"))
    }

    @Test fun storedThemesFromANewerVersionWithMoreFieldsStillLoad() {
        val stored = UserThemes.encode(listOf(theme())).replace("\"borders\"", "\"future\":1,\"borders\"")
        assertEquals(listOf(theme()), UserThemes.decode(stored))
    }

    @Test fun savingAddsTheNewestFirstAndEditingReplacesInPlace() {
        val a = theme("user_00000001", "A")
        val b = theme("user_00000002", "B")
        val list = UserThemes.upsert(UserThemes.upsert(emptyList(), a), b)
        assertEquals(listOf("user_00000002", "user_00000001"), list.map { it.id })
        val edited = UserThemes.upsert(list, a.copy(name = "A đổi tên", keyColor = 0xFF000000.toInt()))
        assertEquals(listOf("user_00000002", "user_00000001"), edited.map { it.id })
        assertEquals("A đổi tên", edited[1].name)
        assertEquals(2, edited.size)
    }

    @Test fun deletingRemovesOnlyThatTheme() {
        val list = listOf(theme("user_00000001"), theme("user_00000002"))
        assertEquals(listOf("user_00000002"), UserThemes.remove(list, "user_00000001").map { it.id })
        assertEquals(list, UserThemes.remove(list, "user_ffffffff"))
    }

    @Test fun newIdsLookRightAndNeverRepeat() {
        val used = setOf("user_0000002a")
        val numbers = ArrayDeque(listOf(42, 43))
        val id = UserThemes.newId(used) { numbers.removeFirst() }
        assertEquals("user_0000002b", id)
        assertTrue(Regex("user_[0-9a-f]{8}").matches(UserThemes.newId(emptySet()) { -1 }))
        assertTrue(UserThemes.isUserId(id))
        assertFalse(UserThemes.isUserId("mk_green"))
        assertNull(MindfulThemes.byId(id))
    }

    @Test fun defaultNamesCountUpAndSkipUsedOnes() {
        assertEquals("Chủ đề 1", UserThemes.defaultName("Chủ đề", emptyList()))
        assertEquals("Chủ đề 3", UserThemes.defaultName("Chủ đề", listOf("Chủ đề 2", "X")))
        assertEquals("Chủ đề 3", UserThemes.defaultName("Chủ đề", listOf("Chủ đề 2", "Chủ đề 1")))
    }

    // ---- what the keyboard shows ----

    @Test fun theKeyboardColoursComeFromTheThemeAndAreOpaqueWhereTheyMustBe() {
        val t = theme(background = ThemeBackground.Solid(0xFFDCE8DA.toInt()), keyColor = 0xFFF4F8F1.toInt(), labelColor = 0xFF1F3A2B.toInt())
        val p = UserThemes.palette(t)
        assertEquals(0xFFF4F8F1.toInt(), p.keys)
        assertEquals(0xFFF4F8F1.toInt(), p.spaceBar)
        assertEquals(0xFF1F3A2B.toInt(), p.text)
        assertEquals(0xFFDCE8DA.toInt(), p.background)
        assertEquals(0xB3, p.hintText ushr 24)
        assertEquals(0x1F3A2B, p.hintText and 0xFFFFFF)
        assertNotEquals(p.keys, p.functionalKeys)
        assertEquals(0xFF, p.functionalKeys ushr 24)
    }

    @Test fun aBackgroundPictureStandsForItselfWithItsAverageColour() {
        val p = UserThemes.palette(theme(background = photo))
        assertEquals(0xFF445566.toInt(), p.background)
        val builtin = BuiltinBackgrounds.byId("night")!!
        assertEquals(builtin.averageColor, UserThemes.palette(theme(background = ThemeBackground.Builtin("night"))).background)
        assertEquals(BuiltinBackgrounds.FALLBACK_COLOR, ThemeBackground.Builtin("gone").averageColor)
    }

    @Test fun theChoiceForTheListsCarriesTheNameThemeStyleAndBorders() {
        val t = theme(name = "Biển chiều", borders = false)
        val c = UserThemes.choice(t)
        assertEquals(t.id, c.id)
        assertEquals("Biển chiều", c.name)
        assertEquals(t, c.userTheme)
        assertEquals(KeyboardTheme.STYLE_ROUNDED, c.style)
        assertEquals(false, c.borders)
        assertEquals(UserThemes.palette(t), c.palette)
        assertNull(c.nightPalette)
    }

    @Test fun applyingAUserThemeWritesItsIdAsTheColourThemeForDayAndNight() {
        val c = UserThemes.choice(theme())
        val changes = ThemeSelection.changesFor(c)
        assertEquals("user_00000001", changes.colors)
        assertEquals("user_00000001", changes.colorsNight)
        assertNull(changes.dayNight)
        assertEquals(KeyboardTheme.STYLE_ROUNDED, changes.style)
    }

    @Test fun aUserThemeIsFoundAgainOnlyWhenItStillExists() {
        val users = setOf("user_00000001")
        assertEquals("user_00000001", ThemeSelection.selectedId("user_00000001", "user_00000001", false) { it in users })
        assertNull(ThemeSelection.selectedId("user_00000001", "user_00000001", false))
        assertNull(ThemeSelection.selectedId("user_00000009", "user_00000009", false) { it in users })
        assertEquals("mk_green", ThemeSelection.selectedId("mk_green", "mk_green", false) { it in users })
    }

    @Test fun userThemesComeFirstInTheListAndStarsStillMoveThemUp() {
        val users = listOf(theme("user_00000002"), theme("user_00000001")).map(UserThemes::choice)
        val all = users + MindfulThemes.all
        val sorted = ThemeSelection.sorted(all, listOf(MindfulThemes.own[2].id, "user_00000001"))
        assertEquals(listOf("user_00000001", MindfulThemes.own[2].id, "user_00000002"), sorted.take(3).map { it.id })
    }

    // ---- font size ----

    @Test fun theFontSizeStaysInTheSliderRange() {
        assertEquals(UserThemes.MIN_FONT_SCALE, UserThemes.clampScale(0.1f))
        assertEquals(UserThemes.MAX_FONT_SCALE, UserThemes.clampScale(9f))
        assertEquals(1f, UserThemes.clampScale(1f))
    }

    // ---- what applying leaves behind ----

    @Test fun ownershipIsStoredAsAShortList() {
        val all = ThemeOwnership(background = true, font = true, scale = true)
        assertEquals(all, ThemeOwnership.decode(all.encode()))
        assertEquals(ThemeOwnership(), ThemeOwnership.decode(null))
        assertEquals(ThemeOwnership(), ThemeOwnership.decode(""))
        assertEquals(ThemeOwnership(font = true), ThemeOwnership.decode(ThemeOwnership(font = true).encode()))
    }

    @Test fun aBuiltInThemeAfterAUserThemeTakesAwayOnlyWhatTheUserThemeWrote() {
        val plan = AssetPlan.forApplying(ThemeOwnership(background = true, font = true, scale = true), null)
        assertEquals(SlotAction.CLEAR, plan.background)
        assertEquals(SlotAction.CLEAR, plan.font)
        assertEquals(1f, plan.scale)
        assertEquals(ThemeOwnership(), plan.owned)
    }

    @Test fun aBuiltInThemeLeavesTheBackgroundAndFontTheUserSetUpAlone() {
        val plan = AssetPlan.forApplying(ThemeOwnership(), null)
        assertEquals(SlotAction.KEEP, plan.background)
        assertEquals(SlotAction.KEEP, plan.font)
        assertNull(plan.scale)
    }

    @Test fun aPhotoThemeWritesItsBackgroundAndAPlainColourThemeRemovesTheImage() {
        val withPhoto = AssetPlan.forApplying(ThemeOwnership(), theme(background = photo))
        assertEquals(SlotAction.WRITE, withPhoto.background)
        assertTrue(withPhoto.owned.background)
        val plain = AssetPlan.forApplying(withPhoto.owned, theme())
        assertEquals(SlotAction.CLEAR, plain.background)
        assertFalse(plain.owned.background)
    }

    @Test fun aThemeWithTheSystemFontKeepsTheFontTheUserLoadedButReplacesOneOfAnEarlierTheme() {
        val system = theme()
        assertEquals(SlotAction.KEEP, AssetPlan.forApplying(ThemeOwnership(), system).font)
        assertEquals(SlotAction.CLEAR, AssetPlan.forApplying(ThemeOwnership(font = true), system).font)
        val lora = AssetPlan.forApplying(ThemeOwnership(font = true), theme(fontId = "lora"))
        assertEquals(SlotAction.WRITE, lora.font)
        assertTrue(lora.owned.font)
    }

    @Test fun theFontSizeIsOnlyWrittenWhenItIsNotTheNormalSizeOrAnEarlierThemeChangedIt() {
        assertNull(AssetPlan.forApplying(ThemeOwnership(), theme(scale = 1f)).scale)
        assertEquals(1.2f, AssetPlan.forApplying(ThemeOwnership(), theme(scale = 1.2f)).scale)
        assertEquals(1f, AssetPlan.forApplying(ThemeOwnership(scale = true), theme(scale = 1f)).scale)
        assertTrue(AssetPlan.forApplying(ThemeOwnership(), theme(scale = 1.2f)).owned.scale)
        assertEquals(UserThemes.MAX_FONT_SCALE, AssetPlan.forApplying(ThemeOwnership(), theme(scale = 5f)).scale)
    }

    // ---- fonts ----

    @Test fun thereAreAtMostSixFontsAndTheSystemFontIsTheFirstAndTheDefault() {
        assertTrue(ThemeFonts.all.size in 2..7)
        assertEquals(ThemeFonts.SYSTEM, ThemeFonts.all.first().id)
        assertEquals(ThemeFonts.SYSTEM, theme().fontId)
        assertEquals(ThemeFonts.SYSTEM, ThemeFonts.byId("no_such_font").id)
        assertEquals(ThemeFonts.all.size, ThemeFonts.all.map { it.id }.toSet().size)
    }

    @Test fun everyBundledFontIsASmallFileWithItsLicenceAndCreditInTheReadme() {
        val readme = File("../README.md").readText()
        val bundled = ThemeFonts.all.filter { it.resId != 0 }
        assertTrue(bundled.isNotEmpty())
        bundled.forEach { font ->
            val file = File("src/main/res/font/mkfont_${font.id}.ttf")
            assertTrue(file.isFile, "${file.path} is missing")
            assertTrue(file.length() in 20_000..400_000, "${file.name} is ${file.length()} bytes")
            assertTrue(readme.contains(font.name!!), "README has no credit for ${font.name}")
            assertTrue(File("../fonts-licenses/OFL-${font.id.replace('_', '-')}.txt").isFile, "licence text of ${font.name}")
        }
        assertTrue(readme.contains("SIL Open Font License"))
    }

    @Test fun everyBundledFontHasAllVietnameseLettersWithDiacritics() {
        val needed = ThemeFonts.VIETNAMESE_SAMPLE.filter { !it.isWhitespace() }.map { it.code }.toSet()
        ThemeFonts.all.filter { it.resId != 0 }.forEach { font ->
            val cmap = TtfCmap.codePoints(File("src/main/res/font/mkfont_${font.id}.ttf").readBytes())
            val missing = needed - cmap
            assertTrue(missing.isEmpty(), "${font.name} lacks ${missing.map { it.toChar() }}")
        }
    }

    // ---- readability ----

    @Test fun blackOnWhiteIsTheBestAndTheSameColourTheWorst() {
        assertEquals(21.0, ThemeContrast.ratio(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
        assertEquals(1.0, ThemeContrast.ratio(0xFF336699.toInt(), 0xFF336699.toInt()), 0.0001)
        assertEquals(ThemeContrast.ratio(0xFF123456.toInt(), 0xFFEEEEEE.toInt()), ThemeContrast.ratio(0xFFEEEEEE.toInt(), 0xFF123456.toInt()), 0.0001)
    }

    @Test fun theLimitIsFourPointFive() {
        assertEquals(4.5, ThemeContrast.MIN_RATIO)
        // #767676 on white is the well-known grey that just passes, #777777 just fails
        assertTrue(ThemeContrast.isReadable(0xFF767676.toInt(), 0xFFFFFFFF.toInt()))
        assertFalse(ThemeContrast.isReadable(0xFF787878.toInt(), 0xFFFFFFFF.toInt()))
    }

    @Test fun withBordersTheLabelIsCheckedAgainstTheKeyAndWithoutBordersAgainstTheBackground() {
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        val lightGrey = 0xFFDDDDDD.toInt()
        assertEquals(listOf(ThemeContrast.Issue.LABEL_ON_KEY), ThemeContrast.issues(white, lightGrey, black, borders = true))
        assertEquals(emptyList(), ThemeContrast.issues(white, black, lightGrey, borders = true))
        assertEquals(listOf(ThemeContrast.Issue.LABEL_ON_BACKGROUND), ThemeContrast.issues(white, black, lightGrey, borders = false))
        assertEquals(emptyList(), ThemeContrast.issues(white, lightGrey, black, borders = false))
    }

    @Test fun theDefaultColoursAreReadableAndABadPickIsWarnedAbout() {
        assertEquals(emptyList(), UserThemes.contrastIssues(UserThemes.blank("user_00000001", "x")))
        val bad = theme(keyColor = 0xFFFFFFFF.toInt(), labelColor = 0xFFEEEEEE.toInt())
        assertEquals(listOf(ThemeContrast.Issue.LABEL_ON_KEY), UserThemes.contrastIssues(bad))
        val onPhoto = theme(background = photo, labelColor = 0xFF445566.toInt(), borders = false)
        assertEquals(listOf(ThemeContrast.Issue.LABEL_ON_BACKGROUND), UserThemes.contrastIssues(onPhoto))
    }

    @Test fun ourOwnBackgroundsAllHaveANameAndTwoOrMoreColours() {
        assertEquals(BuiltinBackgrounds.FREE_COUNT + 12, BuiltinBackgrounds.all.size) // the eight first ones and twelve for the premium background themes
        assertEquals(BuiltinBackgrounds.all.size, BuiltinBackgrounds.all.map { it.id }.toSet().size)
        BuiltinBackgrounds.all.forEach {
            assertTrue(it.colors.size >= 2, it.id)
            assertTrue(it.colors.all { c -> c ushr 24 == 0xFF }, it.id)
            assertEquals(it, BuiltinBackgrounds.byId(it.id))
        }
    }
}

/** Reads the characters a TrueType font has (cmap formats 4 and 12) so the tests can check Vietnamese support without Android. */
internal object TtfCmap {
    private fun u16(b: ByteArray, o: Int) = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)
    private fun u32(b: ByteArray, o: Int) = (u16(b, o).toLong() shl 16) or u16(b, o + 2).toLong()

    fun codePoints(font: ByteArray): Set<Int> {
        val tables = u16(font, 4)
        var cmap = -1
        for (i in 0 until tables) {
            val rec = 12 + 16 * i
            if (String(font, rec, 4, Charsets.ISO_8859_1) == "cmap") cmap = u32(font, rec + 8).toInt()
        }
        require(cmap >= 0) { "no cmap table" }
        val result = mutableSetOf<Int>()
        for (i in 0 until u16(font, cmap + 2)) {
            val sub = cmap + u32(font, cmap + 4 + 8 * i + 4).toInt()
            when (u16(font, sub)) {
                4 -> {
                    val segs = u16(font, sub + 6) / 2
                    val ends = sub + 14
                    val starts = ends + 2 * segs + 2
                    for (s in 0 until segs) {
                        val end = u16(font, ends + 2 * s)
                        val start = u16(font, starts + 2 * s)
                        if (start == 0xFFFF) continue
                        for (c in start..end) result.add(c)
                    }
                }
                12 -> {
                    val groups = u32(font, sub + 12).toInt()
                    for (g in 0 until groups) {
                        val start = u32(font, sub + 16 + 12 * g).toInt()
                        val end = u32(font, sub + 20 + 12 * g).toInt()
                        for (c in start..end) result.add(c)
                    }
                }
            }
        }
        return result
    }
}
