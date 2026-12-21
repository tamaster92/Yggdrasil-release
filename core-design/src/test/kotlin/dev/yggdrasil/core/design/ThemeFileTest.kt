package dev.yggdrasil.core.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeFileTest {
    private fun ok(json: String, folder: String = "mine") = ThemeParser.parse(folder, json) as ThemeParse.Ok

    @Test
    fun emptyObjectInheritsEverythingFromYggdrasil() {
        val theme = ok("{}").def
        assertEquals(YggdrasilTheme.colors, theme.colors)
        assertEquals(YggdrasilTheme.shapes, theme.shapes)
        assertEquals(YggdrasilTheme.motion, theme.motion)
        assertEquals("mine", theme.name)
        assertEquals("mine", theme.id)
    }

    @Test
    fun readsNameColoursShapeAndMotion() {
        val parsed =
            ok(
                """{"name":"Neon","author":"Sam","colors":{"accent":"#FF00AA","ground":"#000000"},
                "shape":{"cornerRadius":6,"focusRingWidth":2},"motion":{"focusScale":1.12,"focusMillis":120}}""",
                "Neon-Folder",
            )
        val t = parsed.def
        assertEquals("Neon", t.name)
        assertEquals("neon-folder", t.id)
        assertEquals("Sam", t.author)
        assertEquals(Color(0xFFFF00AA), t.colors.accent)
        assertEquals(Color(0xFF000000), t.colors.ground)
        assertEquals(6.dp, t.shapes.cornerRadius)
        assertEquals(2.dp, t.shapes.focusRingWidth)
        assertEquals(1.12f, t.motion.focusScale, 0.001f)
        assertEquals(120, t.motion.focusMillis)
        assertEquals(YggdrasilTheme.motion.heroCrossfadeMillis, t.motion.heroCrossfadeMillis)
        assertTrue(parsed.notes.isEmpty())
    }

    @Test
    fun acceptsEightDigitColours() {
        assertEquals(Color(0x80112233), ThemeParser.parseColor("#80112233"))
        assertNull(ThemeParser.parseColor("red"))
        assertNull(ThemeParser.parseColor("#12345"))
        assertNull(ThemeParser.parseColor("#GGGGGG"))
        assertNotNull(ThemeParser.parseColor("E8B65C"))
    }

    @Test
    fun wrongValuesAreIgnoredWithANote() {
        val parsed = ok("""{"colors":{"accent":"gold","wibble":"#FFFFFF"},"shape":{"cornerRadius":400},"motion":{"focusScale":"big"}}""")
        assertEquals(YggdrasilTheme.colors.accent, parsed.def.colors.accent)
        assertEquals(YggdrasilTheme.shapes.cornerRadius, parsed.def.shapes.cornerRadius)
        assertEquals(YggdrasilTheme.motion.focusScale, parsed.def.motion.focusScale, 0f)
        assertEquals(4, parsed.notes.size)
    }

    @Test
    fun brokenJsonIsRefusedNotThrown() {
        assertTrue(ThemeParser.parse("x", "{ not json") is ThemeParse.Bad)
        assertTrue(ThemeParser.parse("x", "") is ThemeParse.Bad)
        assertTrue(ThemeParser.parse("x", "[1,2]") is ThemeParse.Bad)
    }

    @Test
    fun unreadableTextIsRefused() {
        val bad = ThemeParser.parse("x", """{"colors":{"text":"#111111","ground":"#101010"}}""")
        assertTrue(bad is ThemeParse.Bad)
        assertTrue((bad as ThemeParse.Bad).reason.contains("too close"))
        val noAccent = ThemeParser.parse("x", """{"colors":{"accent":"#0B0C10"}}""")
        assertTrue(noAccent is ThemeParse.Bad)
    }

    @Test
    fun theBuiltInLightThemeLoads() {
        val light = """{"name":"Console Light","colors":{"ground":"#EFF1F5","surface":"#FFFFFF","text":"#14161C","accent":"#E8B65C"}}"""
        assertTrue(ThemeParser.parse("console-light", light) is ThemeParse.Ok)
    }

    @Test
    fun yggdrasilItselfIsReadable() {
        assertTrue(ThemeParser.contrast(YggdrasilTheme.colors.text, YggdrasilTheme.colors.ground) > 10)
    }

    @Test
    fun loaderKeepsGoodThemesAndReportsBadOnes() {
        val builtIn = listOf("yggdrasil" to """{"name":"Yggdrasil"}""", "amber-crt" to """{"name":"Amber CRT"}""")
        val user =
            listOf(
                "cool" to """{"name":"Cool"}""",
                "broken" to "{",
                "empty-folder" to null,
                "noisy" to """{"name":"Noisy","colors":{"accent":"nope"}}""",
            )
        val catalogue = ThemeLoader.load(builtIn, user)
        assertEquals(listOf("Yggdrasil", "Amber CRT", "Cool", "Noisy"), catalogue.themes.map { it.name })
        assertEquals(listOf("broken", "empty-folder", "noisy"), catalogue.problems.map { it.folder })
    }

    @Test
    fun aValidUserThemeCanReplaceABuiltInAndABrokenOneCannot() {
        val builtIn = listOf("yggdrasil" to """{"name":"Yggdrasil","colors":{"accent":"#E8B65C"}}""")
        val replaced = ThemeLoader.load(builtIn, listOf("yggdrasil" to """{"name":"Yggdrasil","colors":{"accent":"#00FF00"}}"""))
        assertEquals(Color(0xFF00FF00), replaced.themes.single().colors.accent)
        val kept = ThemeLoader.load(builtIn, listOf("yggdrasil" to "{ nope"))
        assertEquals(Color(0xFFE8B65C), kept.themes.single().colors.accent)
        assertEquals(1, kept.problems.size)
    }

    @Test
    fun nothingLoadedStillGivesTheDefaultTheme() {
        val catalogue = ThemeLoader.load(emptyList(), listOf("broken" to "{"))
        assertEquals("Yggdrasil", catalogue.themes.single().name)
        assertEquals("Yggdrasil", catalogue.byName("anything").name)
    }

    @Test
    fun resolverAppliesAccentAndCornerOverridesOnTheChosenTheme() {
        val catalogue =
            ThemeLoader.load(
                emptyList(),
                listOf("neon" to """{"name":"Neon","colors":{"accent":"#FF00AA"},"shape":{"cornerRadius":6}}"""),
            )
        val plain = dev.yggdrasil.core.model.ThemeSettings(preset = "Neon")
        assertEquals(Color(0xFFFF00AA), ThemeResolver.colors(plain, catalogue).accent)
        assertEquals(6.dp, ThemeResolver.shapes(plain, catalogue).cornerRadius)
        val over = plain.copy(accent = "Teal", corners = "Round")
        assertEquals(Color(0xFF4FD1C5), ThemeResolver.colors(over, catalogue).accent)
        assertEquals(26.dp, ThemeResolver.shapes(over, catalogue).cornerRadius)
        assertEquals("Neon", catalogue.byName("Missing theme").name)
        val withDefault = ThemeLoader.load(listOf("yggdrasil" to """{"name":"Yggdrasil"}"""), listOf("neon" to """{"name":"Neon"}"""))
        assertEquals("Yggdrasil", withDefault.byName("Missing theme").name)
    }
}

class ThemeEditorTest {
    private val catalogue = ThemeLoader.load(listOf("yggdrasil" to """{"name":"Yggdrasil"}"""), emptyList())

    @Test
    fun untouchedSettingsGiveTheThemeAsItIs() {
        val settings = dev.yggdrasil.core.model.ThemeSettings()
        assertTrue(settings.untouched)
        val r = ThemeResolver.resolve(settings, catalogue)
        assertEquals(YggdrasilTheme.colors, r.colors)
        assertEquals(YggdrasilTheme.shapes, r.shapes)
        assertEquals(YggdrasilTheme.motion, r.motion)
        assertEquals("Bebas Neue", r.titleFont)
        assertEquals(1f, r.textScale, 0f)
    }

    @Test
    fun eachOverrideChangesOnlyItsOwnToken() {
        val s =
            dev.yggdrasil.core.model.ThemeSettings(
                accent = "Blue",
                background = "Plum",
                corners = "Round",
                titleFont = "Serif",
                textSize = "Large",
                tileStyle = "Outline",
                motion = "Off",
            )
        assertTrue(!s.untouched)
        val r = ThemeResolver.resolve(s, catalogue)
        assertEquals(Color(0xFF60A5FA), r.colors.accent)
        assertEquals(Color(0xFF120B18), r.colors.ground)
        assertEquals(26.dp, r.shapes.cornerRadius)
        assertTrue(r.shapes.outlineTiles)
        assertEquals(0, r.motion.focusMillis)
        assertEquals(1f, r.motion.focusScale, 0f)
        assertEquals("Serif", r.titleFont)
        assertEquals(1.15f, r.textScale, 0f)
    }

    @Test
    fun backgroundsKeepTextReadableEvenOnALightTheme() {
        val light =
            ThemeLoader.load(
                listOf("l" to """{"name":"L","colors":{"ground":"#EFF1F5","surface":"#FFFFFF","text":"#14161C"}}"""),
                emptyList(),
            )
        listOf("Midnight", "Ink", "Plum", "Forest").forEach {
            val c = ThemeResolver.resolve(dev.yggdrasil.core.model.ThemeSettings(preset = "L", background = it), light).colors
            assertTrue("$it text contrast", ThemeParser.contrast(c.text, c.ground) > 8)
        }
    }

    @Test
    fun labelsMatchWhatTheValuesAre() {
        assertEquals("Sharp", ThemeResolver.cornerLabel(6.dp))
        assertEquals("Soft", ThemeResolver.cornerLabel(14.dp))
        assertEquals("Round", ThemeResolver.cornerLabel(30.dp))
        assertEquals("Full", ThemeResolver.motionLabel(YggdrasilTheme.motion))
        assertEquals("Normal", ThemeResolver.textSizeLabel(1f))
        assertEquals("Midnight", ThemeResolver.backgroundLabel(Color(0xFF0B0C10)))
        assertEquals("Theme", ThemeResolver.backgroundLabel(Color(0xFF123456)))
    }

    @Test
    fun bakedThemesWriteAndReadBackTheSame() {
        val s =
            dev.yggdrasil.core.model.ThemeSettings(
                accent = "Teal",
                background = "Forest",
                corners = "Sharp",
                titleFont = "Mono",
                textSize = "Small",
                tileStyle = "Outline",
                motion = "Subtle",
            )
        val baked = ThemeResolver.bake(s, catalogue, "My Forest!", "Me")
        assertEquals("my-forest", baked.id)
        val back = (ThemeParser.parse("my-forest", ThemeWriter.toJson(baked)) as ThemeParse.Ok).def
        assertEquals(baked.copy(id = "my-forest"), back)
    }

    @Test
    fun fontsTextScaleAndTileStyleAreReadFromFiles() {
        val ok = ThemeParser.parse("x", """{"fonts":{"title":"serif"},"textScale":1.2,"shape":{"tileStyle":"Outline"}}""") as ThemeParse.Ok
        assertEquals("Serif", ok.def.titleFont)
        assertEquals(1.2f, ok.def.textScale, 0f)
        assertTrue(ok.def.shapes.outlineTiles)
        val bad = ThemeParser.parse("x", """{"fonts":{"title":"Comic"},"textScale":9,"shape":{"tileStyle":"glass"}}""") as ThemeParse.Ok
        assertEquals("Bebas Neue", bad.def.titleFont)
        assertEquals(1f, bad.def.textScale, 0f)
        assertEquals(3, bad.notes.size)
    }
}
