package dev.yggdrasil.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StockHomeTest {
    private val own = "dev.yggdrasil.launcher"
    private val bounds = "bounds=[0,0][1240,1080] userId=0 visible=true"
    private val stockActivity = "com.android.launcher3/com.android.launcher3.secondarydisplay.SecondaryDisplayLauncher"
    private val stock = "  taskId=26762: $stockActivity $bounds"
    private val ours = "  taskId=26833: dev.yggdrasil.launcher/dev.yggdrasil.app.HomeActivity $bounds"

    private fun stack(id: Int, display: Int, vararg tasks: String) =
        "RootTask id=$id bounds=[0,0][1240,1080] displayId=$display userId=0\n configuration={1.0 ?mcc?mnc}\n" +
            tasks.joinToString("\n") + "\n\n"

    @Test fun aStockHomeUnderOursIsFoundWithOurTaskNoted() {
        assertEquals(listOf(StockHome.Plan(26761, 4, true)), StockHome.plans(stack(26761, 4, stock, ours), own))
    }

    @Test fun aStockHomeOnItsOwnIsFoundWithoutOurTask() {
        assertEquals(listOf(StockHome.Plan(26761, 4, false)), StockHome.plans(stack(26761, 4, stock), own))
    }

    @Test fun nothingIsFoundWhenOnlyWeAreThere() {
        assertTrue(StockHome.plans(stack(26761, 4, ours), own).isEmpty())
    }

    @Test fun theMainScreensStacksAreNeverTouched() {
        val recents = "  taskId=3332: com.android.launcher3/com.android.quickstep.RecentsActivity bounds=x"
        assertTrue(StockHome.plans(stack(3331, 0, recents), own).isEmpty())
        assertTrue(StockHome.plans(stack(7, 0, stock), own).isEmpty())
    }

    @Test fun aStackWithAnotherAppInItIsLeftAlone() {
        val game = "  taskId=9: org.dolphinemu.dolphinemu/.ui.main.MainActivity bounds=x userId=0"
        assertTrue(StockHome.plans(stack(26761, 4, stock, game), own).isEmpty())
    }

    @Test fun severalStacksAreReadSeparately() {
        val showcase = "  taskId=26834: dev.yggdrasil.launcher/dev.yggdrasil.app.ShowcaseActivity bounds=x"
        val text = stack(26761, 4, stock, ours) + stack(26834, 0, showcase)
        assertEquals(listOf(StockHome.Plan(26761, 4, true)), StockHome.plans(text, own))
    }
}
