package dev.yggdrasil.core.data

import dev.yggdrasil.core.data.emulator.CustomEmulators
import dev.yggdrasil.core.data.emulator.DataMode
import dev.yggdrasil.core.data.emulator.EmulatorProfile
import dev.yggdrasil.core.data.scan.SystemDef
import dev.yggdrasil.core.model.DraftKind
import dev.yggdrasil.core.model.EmulatorDraft
import dev.yggdrasil.core.model.PassStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The emulators an owner adds: saving them, turning them into launch profiles and the built-in core list. */
class CustomEmulatorsTest {
    private val bundled =
        File("../profiles/emulators").listFiles { f -> f.extension == "yaml" }.orEmpty().sortedBy { it.name }
            .flatMap { EmulatorProfile.parseAll(it.readText()) }

    private val app =
        EmulatorDraft(DraftKind.App, packageName = "com.example.emu", appName = "Example", systems = setOf("snes", "nes"))

    @Test
    fun anEmulatorAppIsOpenedWithTheGameAsALinkInTheChosenStyle() {
        for ((style, mode) in listOf(
            PassStyle.Content to DataMode.Content,
            PassStyle.File to DataMode.File,
            PassStyle.Path to DataMode.Path,
        )) {
            val c = CustomEmulators.from(app.copy(style = style), "custom-1")
            val profile = CustomEmulators.toProfile(c, bundled)!!
            assertEquals("Example", profile.name)
            assertTrue(profile.supports("snes") && profile.supports("nes") && !profile.supports("gb"))
            val spec = profile.buildLaunch("snes", "/r/Game.sfc")!!
            assertEquals("com.example.emu", spec.packageName)
            assertEquals("", spec.activity)
            assertEquals("android.intent.action.VIEW", spec.action)
            assertEquals(mode, spec.data)
        }
    }

    @Test
    fun aCoreRunsInRetroArchForTheChosenSystemsOnly() {
        val draft = EmulatorDraft(DraftKind.Core, coreFile = "snes9x_libretro_android.so", coreTitle = "Snes9x", systems = setOf("snes"))
        val profile = CustomEmulators.toProfile(CustomEmulators.from(draft, "custom-2"), bundled)!!
        assertEquals("RetroArch \u00b7 Snes9x", profile.name)
        assertEquals("com.retroarch.aarch64", profile.packageName)
        assertNull(profile.group)
        assertTrue(profile.buildLaunch("snes", "/r/Game.sfc")!!.extras.getValue("LIBRETRO").endsWith("/cores/snes9x_libretro_android.so"))
        assertNull(profile.buildLaunch("nes", "/r/Game.nes"))
        assertNull(CustomEmulators.toProfile(CustomEmulators.from(draft, "custom-2"), emptyList()))
    }

    @Test
    fun theListSurvivesBeingSavedAndReadBack() {
        val list =
            listOf(
                CustomEmulators.from(app.copy(style = PassStyle.Path, name = "My emu"), "custom-1"),
                CustomEmulators.from(
                    EmulatorDraft(DraftKind.Core, coreFile = "mesen_libretro_android.so", coreTitle = "Mesen", systems = setOf("nes")),
                    "custom-2",
                ),
            )
        assertEquals(list, CustomEmulators.decode(CustomEmulators.encode(list)))
        assertEquals("custom-3", CustomEmulators.nextId(list))
        assertEquals("custom-1", CustomEmulators.nextId(emptyList()))
    }

    @Test
    fun aDamagedFileNeverStopsTheLauncher() {
        assertTrue(CustomEmulators.decode("not json").isEmpty())
        assertTrue(CustomEmulators.decode("[{\"id\":\"custom-1\"}]").isEmpty())
        val one = CustomEmulators.encode(listOf(CustomEmulators.from(app, "custom-1")))
        val withJunk = one.dropLast(1) + ",{\"id\":\"x\"}]"
        assertEquals(1, CustomEmulators.decode(withJunk).size)
    }

    @Test
    fun theFormSaysWhatIsStillMissing() {
        assertEquals("Choose the emulator app first", EmulatorDraft().missing())
        assertEquals("Choose at least one system", EmulatorDraft(packageName = "p", appName = "A").missing())
        assertEquals("Choose a RetroArch core first", EmulatorDraft(DraftKind.Core, systems = setOf("snes")).missing())
        assertEquals("Give the emulator a name", EmulatorDraft(packageName = "p", systems = setOf("snes")).missing())
        assertNull(app.missing())
        assertEquals("Mine", app.copy(name = " Mine ").shownName)
    }

    @Test
    fun theBuiltInCoreListNamesRealSystemsAndUsualFileNames() {
        val cores = CustomEmulators.parseCores(File("../profiles/cores.json").readText())
        assertTrue(cores.size > 30)
        val systems =
            File("../profiles/systems").listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()).id }.toSet()
        for (c in cores) {
            assertTrue("${c.title} file", c.file.endsWith("_libretro_android.so"))
            assertTrue("${c.title} systems", c.systems.isNotEmpty() && systems.containsAll(c.systems))
        }
        assertEquals(cores.size, cores.map { it.file }.toSet().size)
        assertNotNull(cores.firstOrNull { it.title == "Snes9x" && "snes" in it.systems })
    }
}
