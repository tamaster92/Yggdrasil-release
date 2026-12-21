package dev.yggdrasil.core.data

import dev.yggdrasil.core.data.emulator.DataMode
import dev.yggdrasil.core.data.emulator.EmulatorProfile
import dev.yggdrasil.core.data.scan.SystemDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The extra emulators added after the first set: each opens its game its own way and is only ever a second choice. */
class MoreEmulatorProfilesTest {
    // Gradle runs unit tests from the module folder, so the shipped files are one level up.
    private val profileDir = File("../profiles/emulators")
    private val systemDir = File("../profiles/systems")

    private fun byId(id: String) =
        profileDir.listFiles { f -> f.extension == "yaml" }.orEmpty().sortedBy {
            it.name
        }.flatMap { EmulatorProfile.parseAll(it.readText()) }.first { it.id == id }

    @Test
    fun aps3eOpensThePs3GameFromAFileLinkAndIsOnlyASecondChoice() {
        val spec = byId("aps3e").buildLaunch("ps3", "/r/My Game.iso")!!
        assertEquals("aenu.aps3e", spec.packageName)
        assertEquals("aenu.aps3e.EmulatorActivity", spec.activity)
        assertEquals(DataMode.None, spec.data)
        assertEquals("file:///r/My%20Game.iso", spec.extras["iso_uri"])
        assertNotNull(byId("aps3e").sourceUrl)
        val ps3 = SystemDef.parse(java.io.File(systemDir, "ps3.json").readText())
        assertEquals("armsx3", ps3.defaultEmulator)
    }

    @Test
    fun armsx1OpensThePs1GameFromAContentLinkThroughArmsx2sActivityAndIsOnlyASecondChoice() {
        val spec = byId("armsx1").buildLaunch("ps1", "/r/Game.cue")!!
        assertEquals("com.nanodata.armsx", spec.packageName)
        assertEquals("com.armsx2.Main", spec.activity)
        assertEquals("android.intent.action.VIEW", spec.action)
        assertEquals(DataMode.Content, spec.data)
        assertNotNull(byId("armsx1").sourceUrl)
        assertNotEquals(byId("armsx2").packageName, byId("armsx1").packageName)
        val ps1 = SystemDef.parse(java.io.File(systemDir, "ps1.json").readText())
        assertEquals("duckstation", ps1.defaultEmulator)
    }

    @Test
    fun citraMmjOpensThe3dsGameFromAPathExtraAndKeepsItsOwnPackage() {
        val spec = byId("citra-mmj").buildLaunch("3ds", "/r/Game.3ds")!!
        assertEquals("org.citra.emu", spec.packageName)
        assertEquals("org.citra.emu.ui.EmulationActivity", spec.activity)
        assertEquals(DataMode.None, spec.data)
        assertEquals("/r/Game.3ds", spec.extras["GamePath"])
        assertNotNull(byId("citra-mmj").sourceUrl)
        assertNotEquals(byId("azahar").packageName, byId("citra-mmj").packageName)
        assertNotEquals(byId("azahar-rf").packageName, byId("citra-mmj").packageName)
    }

    @Test
    fun edenDuoSitsNextToEdenWithItsOwnPackageAndTheSameLaunch() {
        val duo = byId("eden-duo")
        val spec = duo.buildLaunch("switch", "/r/Game.nsp")!!
        assertEquals("dev.igawa6.edenduo", spec.packageName)
        assertEquals("org.yuzu.yuzu_emu.activities.EmulationActivity", spec.activity)
        assertEquals(DataMode.Tree, spec.data)
        assertTrue(duo.accepts("nsp") && duo.accepts("XCI") && !duo.accepts("nutshell"))
        assertNotEquals(byId("eden").packageName, duo.packageName)
        assertNotNull(duo.sourceUrl)
    }

    @Test
    fun m64plusFzOpensTheN64GameFromAContentLinkAndIsInstalledFromThePlayStore() {
        val fz = byId("m64plus-fz")
        val spec = fz.buildLaunch("n64", "/r/Game.z64")!!
        assertEquals("org.mupen64plusae.v3.fzurita", spec.packageName)
        assertEquals("paulscode.android.mupen64plusae.SplashActivity", spec.activity)
        assertEquals("android.intent.action.VIEW", spec.action)
        assertEquals(DataMode.Content, spec.data)
        assertTrue(fz.playStore)
        assertNull(fz.sourceUrl)
        assertNotEquals(byId("joey64").packageName, fz.packageName)
    }

    @Test
    fun m64plusFzProIsItsOwnAppWithTheSameLaunchAsTheFreeBuild() {
        val free = byId("m64plus-fz")
        val pro = byId("m64plus-fz-pro")
        val spec = pro.buildLaunch("n64", "/r/Game.z64")!!
        assertEquals("org.mupen64plusae.v3.fzurita.pro", spec.packageName)
        assertEquals(free.buildLaunch("n64", "/r/Game.z64")!!.activity, spec.activity)
        assertEquals(DataMode.Content, spec.data)
        assertTrue(pro.playStore)
        assertNull(pro.sourceUrl)
        assertNotEquals(free.packageName, pro.packageName)
    }

    @Test
    fun gopher64OpensTheN64GameFromAContentLinkAndDownloadsItsRelease() {
        val spec = byId("gopher64").buildLaunch("n64", "/r/Game.z64")!!
        assertEquals("io.github.gopher64.gopher64", spec.packageName)
        assertEquals("io.github.gopher64.gopher64.SlintActivity", spec.activity)
        assertEquals("android.intent.action.VIEW", spec.action)
        assertEquals(DataMode.Content, spec.data)
        assertNotNull(byId("gopher64").sourceUrl)
        assertNotEquals(byId("joey64").packageName, byId("gopher64").packageName)
    }

    @Test
    fun melondsLaunchesLikeItsForkWatermelondsButWithItsOwnPackage() {
        val melon = byId("melonds")
        val fork = byId("watermelonds")
        val spec = melon.buildLaunch("nds", "/r/Game.nds")!!
        assertEquals("me.magnum.melonds", spec.packageName)
        assertEquals("me.magnum.melonds.ui.emulator.EmulatorActivity", spec.activity)
        assertEquals("me.magnum.melonds.LAUNCH_ROM", spec.action)
        assertEquals(DataMode.Tree, spec.data)
        assertNotNull(melon.sourceUrl)
        assertNotEquals(fork.packageName, melon.packageName)
        assertEquals(fork.buildLaunch("nds", "/r/Game.nds")!!.data, spec.data)
    }

    @Test
    fun nethersx2TurnipBootsThePs2GameFromABootPathExtraAndKeepsItsOwnPackage() {
        val spec = byId("nethersx2-turnip").buildLaunch("ps2", "/r/Game.iso")!!
        assertEquals("xyz.aethersx2.tturnip", spec.packageName)
        assertEquals("xyz.aethersx2.android.EmulationActivity", spec.activity)
        assertEquals("android.intent.action.MAIN", spec.action)
        assertEquals(DataMode.None, spec.data)
        assertEquals("/r/Game.iso", spec.extras["bootPath"])
        assertNotNull(byId("nethersx2-turnip").sourceUrl)
        assertNotEquals(byId("armsx2").packageName, byId("nethersx2-turnip").packageName)
        assertEquals("armsx2", SystemDef.parse(File(systemDir, "ps2.json").readText()).defaultEmulator)
    }

    @Test
    fun vita3kStartsTheVitaTitleFromItsTitleIdLikeItsForkAndKeepsItsOwnPackage() {
        val dir = java.nio.file.Files.createTempDirectory("vita3k").toFile()
        val shortcut = File(dir, "Gravity Rush.dpt").apply { writeText("[vita_game_id] PCSA00011\n") }
        val spec = byId("vita3k").buildLaunch("vita", shortcut.path)!!
        assertEquals("org.vita3k.emulator", spec.packageName)
        assertEquals("org.vita3k.emulator.Emulator", spec.activity)
        assertEquals(DataMode.None, spec.data)
        assertEquals("PCSA00011", spec.extras["title_id"])
        assertNotNull(byId("vita3k").sourceUrl)
        assertNotEquals(byId("vita3k-plus").packageName, byId("vita3k").packageName)
        assertEquals("vita3k-plus", SystemDef.parse(File(systemDir, "vita.json").readText()).defaultEmulator)
    }

    @Test
    fun x360MobileOpensTheXboxGameThroughItsFrontendActivityWithARomPathExtra() {
        val spec = byId("x360-mobile").buildLaunch("x360", "/r/Game.iso")!!
        assertEquals("emu.x360mobile.com", spec.packageName)
        assertEquals("jp.xenia.emulator.FrontendLaunchActivity", spec.activity)
        assertEquals(DataMode.None, spec.data)
        assertEquals("/r/Game.iso", spec.extras["rom_path"])
        assertNotNull(byId("x360-mobile").sourceUrl)
        assertNotEquals(byId("xendroid-plus").packageName, byId("x360-mobile").packageName)
        assertEquals("xendroid-plus", SystemDef.parse(File(systemDir, "x360.json").readText()).defaultEmulator)
    }

    @Test
    fun x1boxOpensTheXboxGameFromAContentLinkLikeHakuxButWithItsOwnPackage() {
        val spec = byId("x1box").buildLaunch("xbox", "/r/Game.iso")!!
        assertEquals("com.izzy2lost.x1box", spec.packageName)
        assertEquals("com.izzy2lost.x1box.LauncherActivity", spec.activity)
        assertEquals("android.intent.action.VIEW", spec.action)
        assertEquals(DataMode.Content, spec.data)
        assertNotNull(byId("x1box").sourceUrl)
        assertNotEquals(byId("hakux").packageName, byId("x1box").packageName)
        assertEquals("hakux", SystemDef.parse(File(systemDir, "xbox.json").readText()).defaultEmulator)
    }

    @Test
    fun seedlessdsOpensTheDsGameThroughItsLaunchGameAliasWithARomPathExtra() {
        val spec = byId("seedlessds").buildLaunch("nds", "/r/Game.nds")!!
        assertEquals("com.seedlessds.app", spec.packageName)
        assertEquals("com.seedlessds.app.LaunchGame", spec.activity)
        assertEquals(DataMode.None, spec.data)
        assertEquals("/r/Game.nds", spec.extras["rom_path"])
        assertNotNull(byId("seedlessds").sourceUrl)
        assertNotEquals(byId("watermelonds").packageName, byId("seedlessds").packageName)
        assertEquals("watermelonds", SystemDef.parse(File(systemDir, "nds.json").readText()).defaultEmulator)
    }

    @Test
    fun swiffOpensASwiffidEntryOfTheWebSystemFromAContentLink() {
        val spec = byId("swiff").buildLaunch("web", "/r/web/flash/Some Game.swiffid")!!
        assertEquals("io.navivani.swiff", spec.packageName)
        assertEquals("io.navivani.swiff.MainActivity", spec.activity)
        assertEquals("android.intent.action.VIEW", spec.action)
        assertEquals(DataMode.Content, spec.data)
        assertTrue(byId("swiff").accepts("swiffid") && !byId("swiff").accepts("nsp"))
        assertNotNull(byId("swiff").sourceUrl)
        val web = SystemDef.parse(File(systemDir, "web.json").readText())
        assertEquals("swiff", web.defaultEmulator)
        assertTrue("swiffid" in web.extensions && "flash" in web.folderAliases && "scratch" in web.folderAliases)
    }

    @Test
    fun armflashOpensAnArmflashEntryOfTheWebSystemAndSitsNextToSwiff() {
        val spec = byId("armflash").buildLaunch("web", "/r/web/flash/Some Game [Flash].armflash")!!
        assertEquals("com.armsx.flasharm", spec.packageName)
        assertEquals("com.armsx.flashpoint.LinkActivity", spec.activity)
        assertEquals("android.intent.action.VIEW", spec.action)
        assertEquals(DataMode.Content, spec.data)
        assertTrue(byId("armflash").accepts("armflash") && !byId("armflash").accepts("swiffid"))
        assertNotEquals(byId("swiff").packageName, byId("armflash").packageName)
        val web = SystemDef.parse(File(systemDir, "web.json").readText())
        assertTrue("armflash" in web.extensions && "swiffid" in web.extensions)
        assertEquals("swiff", web.defaultEmulator)
    }

    @Test
    fun bananaNativeOpensASwitch2NupGameThroughItsLaunchAliasWithAGameExtra() {
        val spec = byId("banana-native").buildLaunch("switch2", "/r/Game [0100000000010000].nup")!!
        assertEquals("dev.bananative.app", spec.packageName)
        assertEquals("dev.bananative.app.Launch", spec.activity)
        assertEquals(DataMode.None, spec.data)
        assertEquals("/r/Game [0100000000010000].nup", spec.extras["game"])
        assertTrue(byId("banana-native").accepts("nup") && !byId("banana-native").accepts("nsp"))
        assertTrue(!byId("eden").accepts("nup") && !byId("peanuts").accepts("nup"))
        assertNotEquals(byId("asterwake").packageName, byId("banana-native").packageName)
        assertNotNull(byId("banana-native").sourceUrl)
        val switch2 = SystemDef.parse(File(systemDir, "switch2.json").readText())
        assertTrue("nup" in switch2.extensions)
        assertEquals("asterwake", switch2.defaultEmulator)
        assertTrue("nup" !in SystemDef.parse(File(systemDir, "switch.json").readText()).extensions)
    }

    @Test
    fun cherryNativeOpensASwitch2NupGameThroughItsOwnLaunchAliasNotBananasOrPeanuts() {
        val spec = byId("cherry-native").buildLaunch("switch2", "/r/Game.nup")!!
        assertEquals("dev.nxnative.android.evolved", spec.packageName)
        assertEquals("dev.nxnative.android.evolved.Launch", spec.activity)
        assertEquals(DataMode.None, spec.data)
        assertEquals("/r/Game.nup", spec.extras["game"])
        assertTrue(byId("cherry-native").accepts("nup") && !byId("cherry-native").accepts("nsp"))
        assertNotEquals(byId("banana-native").packageName, byId("cherry-native").packageName)
        assertNotEquals(byId("peanuts").packageName, byId("cherry-native").packageName)
        assertNotNull(byId("cherry-native").sourceUrl)
        assertEquals("asterwake", SystemDef.parse(File(systemDir, "switch2.json").readText()).defaultEmulator)
    }

    @Test
    fun retroArchOffersTheExtraCoresAsOwnChoicesAndDosC64AndAmigaRunOnItsDefaults() {
        val all = File(profileDir, "retroarch.yaml").readText().let { EmulatorProfile.parseAll(it) }

        fun core(id: String, system: String) = all.first { it.id == id }.buildLaunch(system, "/r/game.rom")!!.extras["LIBRETRO"]
        assertTrue(core("retroarch-fceumm", "nes")!!.endsWith("/fceumm_libretro_android.so"))
        assertTrue(core("retroarch-mupen64plusnext", "n64")!!.endsWith("/mupen64plus_next_gles3_libretro_android.so"))
        assertTrue(core("retroarch-mupen64plusnext", "n64")!!.startsWith("/data/user/0/com.retroarch.aarch64/cores/"))
        assertEquals(setOf("genesis", "mastersystem", "segacd"), all.first { it.id == "retroarch-picodrive" }.systems)
        assertEquals(setOf("gb", "gbc"), all.first { it.id == "retroarch-gearboy" }.systems)
        assertEquals(setOf("gba"), all.first { it.id == "retroarch-gpsp" }.systems)
        assertEquals("RetroArch \u00b7 Mupen64Plus-Next", all.first { it.id == "retroarch-mupen64plusnext" }.name)
        val base = all.first { it.id == "retroarch" }
        assertTrue(base.cores["dos"]!!.endsWith("/dosbox_pure_libretro_android.so"))
        assertTrue(base.cores["c64"]!!.endsWith("/vice_x64sc_libretro_android.so"))
        assertTrue(base.cores["amiga"]!!.endsWith("/puae_libretro_android.so"))
        for (id in listOf("dos", "c64", "amiga")) {
            val def = SystemDef.parse(File(systemDir, "$id.json").readText())
            assertEquals("retroarch", def.defaultEmulator)
            assertTrue(def.extensions.isNotEmpty() && def.folderAliases.contains(SystemDef.normalise(def.folderAliases.first())))
        }
    }
}
