package dev.yggdrasil.core.data

import dev.yggdrasil.core.data.emulator.EmulatorProfile
import dev.yggdrasil.core.data.scan.SystemDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The platforms added on top of RetroArch, and how its cores are offered as choices. */
class RetroArchCoresTest {
    private val profileDir = File("../profiles/emulators")
    private val systemDir = File("../profiles/systems")

    private fun profiles() =
        profileDir.listFiles { f -> f.extension == "yaml" }.orEmpty().sortedBy {
            it.name
        }.flatMap { EmulatorProfile.parseAll(it.readText()) }

    private fun byId(id: String) = profiles().first { it.id == id }

    @Test
    fun arcadeRunsOnRetroArchWithTheFbneoOrMame2003PlusCore() {
        val fb = byId("retroarch-fbneo")
        val mame = byId("retroarch-mame2003plus")
        assertEquals("com.retroarch.aarch64", fb.packageName)
        assertEquals(fb.packageName, mame.packageName)
        assertTrue(fb.buildLaunch("arcade", "/r/sf2.zip")!!.extras.getValue("LIBRETRO").endsWith("fbneo_libretro_android.so"))
        assertTrue(mame.buildLaunch("arcade", "/r/pacman.zip")!!.extras.getValue("LIBRETRO").endsWith("mame2003_plus_libretro_android.so"))
        assertNull(fb.buildLaunch("snes", "/r/x.sfc"))
        val arcade =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "arcade" }
        assertEquals("retroarch-mame2003plus", arcade.defaultEmulator)
        assertEquals(setOf("zip", "7z", "chd"), arcade.extensions.toSet())
        assertTrue("mame" in arcade.folderAliases && "fbneo" in arcade.folderAliases)
    }

    @Test
    fun theTurboGrafxRunsOnRetroArchWithTheBeetlePceFastOrBeetlePceCore() {
        val fast = byId("retroarch-pcefast")
        val full = byId("retroarch-pce")
        assertEquals("com.retroarch.aarch64", fast.packageName)
        assertEquals(fast.packageName, full.packageName)
        assertTrue(fast.buildLaunch("tg16", "/r/Game.pce")!!.extras.getValue("LIBRETRO").endsWith("mednafen_pce_fast_libretro_android.so"))
        assertTrue(full.buildLaunch("tg16", "/r/Game.pce")!!.extras.getValue("LIBRETRO").endsWith("mednafen_pce_libretro_android.so"))
        assertNull(fast.buildLaunch("snes", "/r/x.sfc"))
        val tg =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "tg16" }
        assertEquals("retroarch-pcefast", tg.defaultEmulator)
        assertTrue(setOf("pce", "cue", "chd").all { it in tg.extensions })
        assertTrue("turbografx" in tg.folderAliases && "pcengine" in tg.folderAliases)
    }

    @Test
    fun theGameGearRunsOnRetroArchWithGenesisPlusGxOrGearsystem() {
        val ra = byId("retroarch")
        val gear = byId("retroarch-gearsystem")
        assertTrue(ra.supports("gamegear"))
        assertEquals(ra.packageName, gear.packageName)
        assertTrue(ra.buildLaunch("gamegear", "/r/Game.gg")!!.extras.getValue("LIBRETRO").endsWith("genesis_plus_gx_libretro_android.so"))
        assertTrue(gear.buildLaunch("gamegear", "/r/Game.gg")!!.extras.getValue("LIBRETRO").endsWith("gearsystem_libretro_android.so"))
        assertNull(gear.buildLaunch("snes", "/r/x.sfc"))
        val gg =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "gamegear" }
        assertEquals("retroarch", gg.defaultEmulator)
        assertTrue("gg" in gg.extensions && "zip" in gg.extensions)
        assertTrue("gamegear" in gg.folderAliases && "gg" in gg.folderAliases)
    }

    @Test
    fun theSega32xRunsOnRetroArchWithThePicoDriveCore() {
        val ra = byId("retroarch")
        assertTrue(ra.supports("sega32x"))
        assertTrue(ra.buildLaunch("sega32x", "/r/Game.32x")!!.extras.getValue("LIBRETRO").endsWith("picodrive_libretro_android.so"))
        val x32 =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "sega32x" }
        assertEquals("retroarch", x32.defaultEmulator)
        assertTrue("32x" in x32.extensions && "zip" in x32.extensions)
        assertTrue("sega32x" in x32.folderAliases && "32x" in x32.folderAliases)
    }

    @Test
    fun retroArchIsOneFileWithTheOtherCoresListedAsChoicesUnderIt() {
        val all = profiles()
        val ra = all.first { it.id == "retroarch" }
        assertNull(ra.group)
        assertEquals(1, all.count { it.packageName == "com.retroarch.aarch64" && it.group == null })
        val choices = all.filter { it.group == "retroarch" }
        assertEquals(
            setOf(
                "retroarch-mame2003plus",
                "retroarch-fbneo",
                "retroarch-pcefast",
                "retroarch-pce",
                "retroarch-gearsystem",
                "retroarch-sameboy",
                "retroarch-fceumm",
                "retroarch-nestopia",
                "retroarch-bsnes",
                "retroarch-blastem",
                "retroarch-picodrive",
                "retroarch-gearboy",
                "retroarch-gpsp",
                "retroarch-vbam",
                "retroarch-mupen64plusnext",
                "retroarch-pcsxrearmed",
                "retroarch-psxhw",
                "retroarch-yabasanshiro",
                "retroarch-stella2014",
                "retroarch-handy",
                "retroarch-supergrafx",
                "retroarch-melonds",
                "retroarch-ppsspp",
                "retroarch-flycast",
            ),
            choices.map { it.id }.toSet(),
        )
        assertEquals("RetroArch \u00b7 FBNeo", choices.first { it.id == "retroarch-fbneo" }.name)
        assertEquals(setOf("arcade"), choices.first { it.id == "retroarch-fbneo" }.systems)
        assertFalse(ra.supports("arcade") || ra.supports("tg16"))
        assertTrue(ra.supports("gamegear") && all.first { it.id == "retroarch-gearsystem" }.supports("gamegear"))
        assertTrue(all.filter { it.group != null }.all { it.packageName == ra.packageName && it.activity == ra.activity })
    }

    @Test
    fun theNeoGeoPocketAndItsColourModelRunOnRetroArchWithTheBeetleNeoGeoPocketCore() {
        val ra = byId("retroarch")
        listOf("ngp" to "Game.ngp", "ngpc" to "Game.ngc").forEach { (system, file) ->
            assertTrue(ra.supports(system))
            assertTrue(ra.buildLaunch(system, "/r/$file")!!.extras.getValue("LIBRETRO").endsWith("mednafen_ngp_libretro_android.so"))
        }
        val defs =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }
        val ngp = defs.first { it.id == "ngp" }
        val ngpc = defs.first { it.id == "ngpc" }
        assertEquals("retroarch", ngp.defaultEmulator)
        assertEquals("retroarch", ngpc.defaultEmulator)
        assertTrue("ngp" in ngp.extensions && "zip" in ngp.extensions)
        assertTrue("ngc" in ngpc.extensions && "ngpc" in ngpc.extensions && "zip" in ngpc.extensions)
        assertTrue("ngp" in ngp.folderAliases && "ngpc" in ngpc.folderAliases)
    }

    @Test
    fun theWonderSwanAndItsColourModelRunOnRetroArchWithTheBeetleWonderSwanCore() {
        val ra = byId("retroarch")
        listOf("wonderswan" to "Game.ws", "wonderswancolor" to "Game.wsc").forEach { (system, file) ->
            assertTrue(ra.supports(system))
            assertTrue(ra.buildLaunch(system, "/r/$file")!!.extras.getValue("LIBRETRO").endsWith("mednafen_wswan_libretro_android.so"))
        }
        val defs =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }
        val ws = defs.first { it.id == "wonderswan" }
        val wsc = defs.first { it.id == "wonderswancolor" }
        assertEquals("retroarch", ws.defaultEmulator)
        assertEquals("retroarch", wsc.defaultEmulator)
        assertTrue("ws" in ws.extensions && "zip" in ws.extensions)
        assertTrue("wsc" in wsc.extensions && "zip" in wsc.extensions)
        assertTrue("wonderswan" in ws.folderAliases && "ws" in ws.folderAliases)
        assertTrue("wonderswancolor" in wsc.folderAliases && "wsc" in wsc.folderAliases)
    }

    @Test
    fun theAtari7800RunsOnRetroArchWithTheProSystemCore() {
        val ra = byId("retroarch")
        assertTrue(ra.supports("atari7800"))
        assertTrue(ra.buildLaunch("atari7800", "/r/Game.a78")!!.extras.getValue("LIBRETRO").endsWith("prosystem_libretro_android.so"))
        val defs =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }
        val a78 = defs.first { it.id == "atari7800" }
        assertEquals("retroarch", a78.defaultEmulator)
        assertTrue("a78" in a78.extensions && "zip" in a78.extensions)
        assertTrue("atari7800" in a78.folderAliases && "7800" in a78.folderAliases)
        // The 2600 keeps the plain "atari" folder name, so the two never claim the same folder.
        assertFalse("atari" in a78.folderAliases)
    }

    @Test
    fun theAtariLynxRunsOnRetroArchWithTheBeetleLynxCore() {
        val ra = byId("retroarch")
        assertTrue(ra.supports("lynx"))
        assertTrue(ra.buildLaunch("lynx", "/r/Game.lnx")!!.extras.getValue("LIBRETRO").endsWith("mednafen_lynx_libretro_android.so"))
        val defs =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }
        val lynx = defs.first { it.id == "lynx" }
        assertEquals("retroarch", lynx.defaultEmulator)
        assertTrue("lnx" in lynx.extensions && "zip" in lynx.extensions)
        assertTrue("lynx" in lynx.folderAliases && "atarilynx" in lynx.folderAliases)
    }

    @Test
    fun theVirtualBoyRunsOnRetroArchWithTheBeetleVbCore() {
        val ra = byId("retroarch")
        assertTrue(ra.supports("virtualboy"))
        assertTrue(ra.buildLaunch("virtualboy", "/r/Game.vb")!!.extras.getValue("LIBRETRO").endsWith("mednafen_vb_libretro_android.so"))
        val defs =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }
        val vb = defs.first { it.id == "virtualboy" }
        assertEquals("retroarch", vb.defaultEmulator)
        assertTrue("vb" in vb.extensions && "zip" in vb.extensions)
        assertTrue("virtualboy" in vb.folderAliases && "vb" in vb.folderAliases)
    }

    @Test
    fun theNeoGeoRunsOnRetroArchWithTheFbneoCoreAndOwnsTheNeogeoFolder() {
        val ra = byId("retroarch")
        assertTrue(ra.supports("neogeo"))
        assertTrue(ra.buildLaunch("neogeo", "/r/mslug.zip")!!.extras.getValue("LIBRETRO").endsWith("fbneo_libretro_android.so"))
        val defs =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }
        val neo = defs.first { it.id == "neogeo" }
        assertEquals("retroarch", neo.defaultEmulator)
        assertTrue("zip" in neo.extensions)
        assertTrue("neogeo" in neo.folderAliases && "aes" in neo.folderAliases)
        // Arcade used to claim the neogeo folder; it must not any more.
        assertFalse("neogeo" in defs.first { it.id == "arcade" }.folderAliases)
    }

    @Test
    fun sameBoyIsASecondCoreForTheGameBoyAndTheGameBoyColor() {
        val sameboy = byId("retroarch-sameboy")
        assertEquals("RetroArch \u00b7 SameBoy", sameboy.name)
        assertTrue(sameboy.supports("gb") && sameboy.supports("gbc"))
        assertTrue(sameboy.buildLaunch("gb", "/r/Game.gb")!!.extras.getValue("LIBRETRO").endsWith("sameboy_libretro_android.so"))
        // The plain RetroArch entry keeps Gambatte for both.
        assertTrue(
            byId("retroarch").buildLaunch("gbc", "/r/Game.gbc")!!.extras.getValue("LIBRETRO").endsWith("gambatte_libretro_android.so"),
        )
    }
}
