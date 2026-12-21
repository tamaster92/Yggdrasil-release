package dev.yggdrasil.core.design

import dev.yggdrasil.core.model.WidgetCatalogue
import dev.yggdrasil.core.model.WidgetNode
import dev.yggdrasil.core.model.WidgetSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetFileTest {
    private val clock =
        """
        {"name":"Clock card","detail":"Time and battery","sizes":["2x1","2x2"],
         "root":{"type":"column","padding":10,"gap":4,"background":"surface","align":"center",
          "children":[
            {"type":"text","text":"{time}","style":"display","size":40,"color":"accent"},
            {"type":"row","gap":6,"children":[
              {"type":"icon","name":"battery","size":20},
              {"type":"text","text":"{battery} {battery.state}","style":"label","weight":1}]},
            {"type":"progress","value":"battery.percent","max":100,"height":8}]}}
        """.trimIndent()

    private fun ok(text: String, file: String = "card") = WidgetParser.parse("neon", file, text) as WidgetParse.Ok

    @Test
    fun aGoodWidgetParsesIntoATreeWithItsNeeds() {
        val w = ok(clock).widget
        assertEquals("tw.neon.card", w.ref)
        assertEquals("Clock card", w.title)
        assertEquals(listOf(WidgetSize.Wide, WidgetSize.Big), w.sizes)
        assertEquals(setOf(WidgetCatalogue.CLOCK, WidgetCatalogue.BATTERY), w.needs)
        val root = w.root as WidgetNode.Stack
        assertTrue(!root.horizontal)
        assertEquals(3, root.children.size)
        assertEquals("center", root.align)
        assertEquals("surface", root.background)
        assertEquals(40, (root.children[0] as WidgetNode.Label).size)
        assertEquals(1f, ((root.children[1] as WidgetNode.Stack).children[1] as WidgetNode.Label).weight, 0f)
        assertEquals(0, ok(clock).notes.size)
    }

    @Test
    fun refsAreSafeForRoutes() {
        assertEquals("tw.mytheme.bigclock", WidgetParser.refFor("My-Theme", "Big_Clock!"))
        assertTrue(!WidgetParser.refFor("a-b", "c-d").contains('-') && !WidgetParser.refFor("a:b", "c").contains(':'))
    }

    @Test
    fun badFilesAreRefusedWithAReason() {
        assertTrue(WidgetParser.parse("t", "x", "{ nope") is WidgetParse.Bad)
        assertTrue(WidgetParser.parse("t", "x", """{"name":"No root"}""") is WidgetParse.Bad)
        assertTrue(WidgetParser.parse("t", "x", """{"root":{"type":"hologram"}}""") is WidgetParse.Bad)
        assertTrue(WidgetParser.parse("t", "x", "[1,2]") is WidgetParse.Bad)
    }

    @Test
    fun unknownThingsAreNotedAndSkipped() {
        val r =
            ok(
                """{"root":{"type":"row","children":[
                {"type":"text","text":"{nothing.here}"},
                {"type":"icon","name":"unicorn"},
                {"type":"text","text":"hi","style":"giant","color":"purple","maxLines":9},
                {"type":"progress","value":"last.title"}]}}""",
            )
        val root = r.widget.root as WidgetNode.Stack
        assertEquals(3, root.children.size)
        val label = root.children[1] as WidgetNode.Label
        assertEquals("body", label.style)
        assertEquals("text", label.color)
        assertEquals(1, label.maxLines)
        assertTrue(r.notes.any { "nothing.here" in it })
        assertTrue(r.notes.any { "unicorn" in it })
        assertTrue(r.notes.any { "giant" in it })
        assertTrue(r.notes.any { "purple" in it })
        assertTrue(r.notes.any { "last.title" in it })
    }

    @Test
    fun hexColoursAndDefaultsWork() {
        val r = ok("""{"root":{"type":"text","text":"x","color":"#FF2D95"}}""")
        assertEquals("#FF2D95", (r.widget.root as WidgetNode.Label).color)
        assertEquals(listOf(WidgetSize.Wide), r.widget.sizes)
        assertEquals("card", r.widget.title)
    }

    @Test
    fun hugeOrDeepTreesAreCut() {
        var deep = """{"type":"text","text":"leaf"}"""
        repeat(10) { deep = """{"type":"column","children":[$deep]}""" }
        val d = ok("""{"root":$deep}""")
        assertTrue(d.notes.any { "deeper" in it })
        val many = (1..100).joinToString(",") { """{"type":"text","text":"$it"}""" }
        val m = ok("""{"root":{"type":"row","children":[$many]}}""")
        assertEquals(WidgetParser.MAX_NODES - 1, (m.widget.root as WidgetNode.Stack).children.size)
        assertTrue(m.notes.any { "more than" in it })
    }

    @Test
    fun loaderKeepsGoodWidgetsAndReportsBadOnes() {
        val themes = listOf("neon" to """{"name":"Neon"}""")
        val files =
            mapOf("neon" to listOf("card" to clock, "broken" to "{ x", "gone" to null, "odd" to """{"root":{"type":"icon","name":"x"}}"""))
        val c = ThemeLoader.load(themes, emptyList(), files)
        assertEquals(listOf("Neon"), c.widgets.map { it.first })
        assertEquals("tw.neon.card", c.widgets.single().second.ref)
        assertTrue(c.problems.any { it.message.contains("broken.json skipped") })
        assertTrue(c.problems.any { it.message.contains("gone.json could not be read") })
        assertTrue(c.problems.any { it.message.contains("odd.json skipped") })
    }

    @Test
    fun widgetsOfAThemeThatFailedToLoadAreIgnored() {
        val c = ThemeLoader.load(emptyList(), listOf("bad" to "{ no"), mapOf("bad" to listOf("card" to clock)))
        assertTrue(c.widgets.isEmpty())
    }
}
