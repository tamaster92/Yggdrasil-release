package dev.yggdrasil.app

import androidx.test.core.app.ApplicationProvider
import dev.yggdrasil.core.input.Shortcut
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ShortcutStoreTest {
    private val store = ShortcutStore(ApplicationProvider.getApplicationContext())
    private val save = Shortcut(setOf(109, 103), 135)
    private val load = Shortcut(setOf(109, 102), 137)

    @Test
    fun startsEmpty() {
        assertEquals(emptyList<Shortcut>(), store.shortcuts.value)
    }

    @Test
    fun addedShortcutsSurviveAReload() {
        assertTrue(store.add(save))
        assertTrue(store.add(load))
        val again = ShortcutStore(ApplicationProvider.getApplicationContext())
        assertEquals(listOf(save, load), again.shortcuts.value)
    }

    @Test
    fun aSingleButtonIsRefused() {
        assertFalse(store.add(Shortcut(setOf(109), 135)))
        assertEquals(emptyList<Shortcut>(), store.shortcuts.value)
    }

    @Test
    fun theSameButtonsReplaceTheOldKey() {
        store.add(save)
        store.add(save.copy(key = 140))
        assertEquals(listOf(save.copy(key = 140)), store.shortcuts.value)
    }

    @Test
    fun changeKeyAndRemoveWorkByPosition() {
        store.add(save)
        store.add(load)
        store.changeKey(1, 141)
        assertEquals(141, store.shortcuts.value[1].key)
        store.remove(0)
        assertEquals(listOf(load.copy(key = 141)), store.shortcuts.value)
        store.remove(5)
        store.changeKey(5, 1)
        assertEquals(1, store.shortcuts.value.size)
    }

    @Test
    fun garbageDecodesToNothing() {
        assertEquals(emptyList<Shortcut>(), ShortcutStore.decode("not json"))
        assertEquals(emptyList<Shortcut>(), ShortcutStore.decode(null))
        assertEquals(emptyList<Shortcut>(), ShortcutStore.decode("""[{"buttons":[109],"key":135}]"""))
    }
}
