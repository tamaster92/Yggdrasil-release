package dev.yggdrasil.core.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.yggdrasil.core.model.ThemeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeBasicsTest {
    private fun ok(json: String) = ThemeParser.parse("mine", json) as ThemeParse.Ok

    @Test
    fun hsvRoundTripsPrimaryColours() {
        listOf(Color(0xFFE8B65C), Color(0xFF3366FF), Color(0xFF000000), Color(0xFFFFFFFF)).forEach {
            val back = ColourMath.fromHsv(ColourMath.toHsv(it))
            assertEquals(it.red, back.red, 0.01f)
            assertEquals(it.green, back.green, 0.01f)
            assertEquals(it.blue, back.blue, 0.01f)
        }
        assertEquals(120f, ColourMath.toHsv(Color(0xFF00FF00)).hue, 0.01f)
        assertEquals("#E8B65C", ColourMath.hex(Color(0xFFE8B65C)))
    }

    @Test
    fun newColourRolesFallBackAndCanBePinned() {
        val plain = YggdrasilTheme.colors
        assertEquals(plain.surfaceRaised, plain.tile)
        assertEquals(plain.surface, plain.popup)
        assertEquals(plain.accent, plain.focus)
        assertEquals(YggColors.DEFAULT_BACKDROP, plain.backdrop)
        val pinned = ok("""{"colors":{"tile":"#112233","focus":"#FF0000","backdrop":"#000000"}}""").def.colors
        assertEquals(Color(0xFF112233), pinned.tile)
        assertEquals(Color(0xFFFF0000), pinned.focus)
        assertEquals(Color(0xFF000000), pinned.backdrop)
    }

    @Test
    fun shapeValuesParseAndRoundTrip() {
        val def = ok("""{"shape":{"focusStyle":"glow","borderWidth":3,"shadow":8,"tileGap":1.5,"iconShape":"round"}}""").def
        assertEquals(FocusStyle.Glow, def.shapes.focusStyle)
        assertEquals(3.dp, def.shapes.borderWidth)
        assertEquals(8.dp, def.shapes.shadow)
        assertEquals(1.5f, def.shapes.tileGap, 0.001f)
        assertEquals(IconShape.Round, def.shapes.iconShape)
        val again = ok(ThemeWriter.toJson(def)).def
        assertEquals(def.shapes, again.shapes)
    }

    @Test
    fun badShapeValuesAreNotedAndIgnored() {
        val parsed = ok("""{"shape":{"focusStyle":"sparkle","tileGap":9}}""")
        assertEquals(FocusStyle.Ring, parsed.def.shapes.focusStyle)
        assertEquals(1f, parsed.def.shapes.tileGap, 0.001f)
        assertTrue(parsed.notes.any { "focusStyle" in it })
    }

    @Test
    fun editorSettingsOverrideTheTheme() {
        val resolved =
            ThemeResolver.resolve(
                ThemeSettings(
                    focusStyle = "Underline",
                    tileGap = "Roomy",
                    shadow = "Deep",
                    colours = mapOf("popup" to "#102030", "zzz" to "#FFFFFF"),
                ),
            )
        assertEquals(FocusStyle.Underline, resolved.shapes.focusStyle)
        assertEquals(1.5f, resolved.shapes.tileGap, 0.001f)
        assertEquals(14.dp, resolved.shapes.shadow)
        assertEquals(Color(0xFF102030), resolved.colors.popup)
    }

    @Test
    fun newTitleFontsAreAccepted() {
        listOf("Pixel", "Orbitron", "Oswald", "Playfair", "Silkscreen", "Terminal", "Bungee", "Audiowide").forEach {
            val parsed = ok("""{"fonts":{"title":"$it"}}""")
            assertTrue(parsed.notes.none { n -> "fonts" in n })
        }
    }
}
