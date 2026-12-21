package dev.yggdrasil.app

import androidx.test.core.app.ApplicationProvider
import dev.yggdrasil.core.data.FakeContentRepository
import dev.yggdrasil.core.data.PrefsContentPersistence
import dev.yggdrasil.core.model.HomeGrid
import dev.yggdrasil.core.model.Setting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ResetSettingsTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun value(repo: FakeContentRepository, category: String, row: String) =
        repo.state.value.settings.first { it.id == category }.rows.first { it.id == row }.value

    @Test
    fun resettingPutsEverySettingBackAndKeepsTheHomeLayout() {
        val repo = FakeContentRepository(PrefsContentPersistence(context))
        val fresh = value(repo, "library", "l3")
        val row: Setting = repo.state.value.settings.first { it.id == "library" }.rows.first { it.id == "l3" }
        repo.updateSetting("library", row.copy(value = "Most played"))
        val layout = HomeGrid.defaultLayout(listOf("all", "snes"))
        repo.setHomeLayout(layout)
        assertNotEquals(fresh, value(repo, "library", "l3"))

        repo.resetSettings()

        assertEquals(fresh, value(repo, "library", "l3"))
        assertEquals(layout, repo.state.value.homeLayout)
        // The reset is saved too, so it survives a restart.
        assertEquals(fresh, value(FakeContentRepository(PrefsContentPersistence(context)), "library", "l3"))
    }
}
