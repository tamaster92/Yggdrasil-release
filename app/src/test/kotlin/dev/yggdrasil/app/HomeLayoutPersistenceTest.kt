package dev.yggdrasil.app

import androidx.test.core.app.ApplicationProvider
import dev.yggdrasil.core.data.PrefsContentPersistence
import dev.yggdrasil.core.data.SavedContent
import dev.yggdrasil.core.model.HomeGrid
import dev.yggdrasil.core.model.HomeItem
import dev.yggdrasil.core.model.HomeItemKind
import dev.yggdrasil.core.model.HotbarSlot
import dev.yggdrasil.core.model.WidgetSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeLayoutPersistenceTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun aSavedLayoutAndHotbarComeBackAsTheyWere() {
        val app = HomeGrid.tileItem(HomeItemKind.App, "com.example.app").copy(col = 7, row = 2)
        val layout = HomeGrid.defaultLayout(listOf("all", "snes", "gba")) + app
        val hotbar = listOf(HotbarSlot(HomeItemKind.Shortcut, "library"), HotbarSlot(HomeItemKind.System, "snes"))
        PrefsContentPersistence(context).save(SavedContent(homeLayout = layout, hotbar = hotbar))
        val back = PrefsContentPersistence(context).load()
        assertEquals(layout, back.homeLayout)
        assertEquals(hotbar, back.hotbar)
    }

    @Test
    fun anEmptyHotbarSlotAndFolderTilesComeBack() {
        val hotbar = listOf(HotbarSlot(HomeItemKind.Folder, "backlog"), HotbarSlot(HomeItemKind.Empty, ""))
        val folder = HomeGrid.tileItem(HomeItemKind.Folder, "backlog").copy(col = 5, row = 3)
        val layout = HomeGrid.defaultLayout(listOf("snes", "gba")) + folder
        PrefsContentPersistence(context).save(SavedContent(homeLayout = layout, hotbar = hotbar))
        val back = PrefsContentPersistence(context).load()
        assertEquals(hotbar, back.hotbar)
        assertEquals(layout, back.homeLayout)
    }

    @Test
    fun aNewFolderIsAnEmptyCollectionWithAFreshId() {
        val repo = dev.yggdrasil.core.data.FakeContentRepository()
        val first = repo.createCollection("Backlog")
        val second = repo.createCollection("Backlog")
        assertTrue(first != second)
        assertEquals(emptyList<String>(), repo.state.value.collections.first { it.id == second }.gameIds)
    }

    @Test
    fun theToolsAppsComeBackInOrderAndRepeatsAreDropped() {
        val persistence = PrefsContentPersistence(context)
        val repo = dev.yggdrasil.core.data.FakeContentRepository(persistence)
        repo.setToolApps(listOf("com.b", "com.a", "com.b"))
        assertEquals(listOf("com.b", "com.a"), repo.state.value.toolApps)
        assertEquals(listOf("com.b", "com.a"), persistence.load().toolApps)
        assertEquals(
            listOf("com.b", "com.a"),
            dev.yggdrasil.core.data.FakeContentRepository(PrefsContentPersistence(context)).state.value.toolApps,
        )
    }

    @Test
    fun theHomeZoomStepComesBack() {
        PrefsContentPersistence(context).save(SavedContent(homeZoom = 4))
        assertEquals(4, PrefsContentPersistence(context).load().homeZoom)
        assertNull(PrefsContentPersistence(context).load().hotbar)
    }

    @Test
    fun theViewAndFilterEachPlatformLastUsedComeBack() {
        val prefs = mapOf("view:switch" to 2, "filter:switch" to 1)
        PrefsContentPersistence(context).save(SavedContent(platformPrefs = prefs))
        assertEquals(prefs, PrefsContentPersistence(context).load().platformPrefs)
        assertNull(PrefsContentPersistence(context).load().hotbar)
    }

    @Test
    fun aLayoutSavedBeforePagesIsPackedAndTheOldOneIsKept() {
        val old =
            listOf(HomeItem("widget:continue:1", HomeItemKind.Widget, "continue", WidgetSize.Tall, 0, 0), HomeGrid.systemItem("snes", 1, 0))
        context.getSharedPreferences("content", android.content.Context.MODE_PRIVATE).edit()
            .putString(
                "saved",
                """{"homeLayout":[{"id":"widget:continue:1","kind":"Widget","ref":"continue","size":"Tall","col":0,"row":0},
                |{"id":"system:snes","kind":"System","ref":"snes","size":"Small","col":1,"row":0}]}
                """.trimMargin(),
            ).commit()
        val loaded = PrefsContentPersistence(context).load().homeLayout!!
        assertEquals(old.map { it.id }, loaded.map { it.id })
        assertEquals(WidgetSize.Big, loaded.first().size)
        assertNotNull(context.getSharedPreferences("content", android.content.Context.MODE_PRIVATE).getString("homeLayoutV1Backup", null))
        assertNull(PrefsContentPersistence(context).load().hotbar)
    }
}
