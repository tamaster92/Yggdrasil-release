package dev.yggdrasil.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolCatalogTest {
    private val all = ToolCatalog.all

    @Test fun idsAreUnique() {
        assertEquals(all.size, all.map { it.id }.toSet().size)
    }

    @Test fun downloadsComeFromTheProjectsOwnReleaseFiles() {
        val hosts = listOf("https://github.com/", "https://pokedaisy.com/dl/")
        all.filter { it.url != null }.forEach {
            assertTrue(it.id, hosts.any { host -> it.url.orEmpty().startsWith(host) })
            assertTrue(it.id, it.sizeMb > 0)
        }
    }

    @Test fun aPlayStoreAppNeedsItsPackageName() {
        all.filter { it.url == null }.forEach { assertTrue(it.id, it.packages.isNotEmpty()) }
    }

    @Test fun groupsStayTogetherInTheOrderShown() {
        val order = all.map { it.group }.distinct()
        assertEquals(listOf(ToolCatalog.DEVICE, ToolCatalog.HELPERS, ToolCatalog.FUN, ToolCatalog.GAMES), order)
        assertEquals(order.size, all.map { it.group }.zipWithNext().count { (a, b) -> a != b } + 1)
    }
}
