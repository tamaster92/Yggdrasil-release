package dev.yggdrasil.core.data

import dev.yggdrasil.core.data.emulator.DataMode
import dev.yggdrasil.core.data.emulator.EmulatorProfile
import dev.yggdrasil.core.data.emulator.MiniYaml
import dev.yggdrasil.core.data.scan.SystemDef
import dev.yggdrasil.core.model.AndroidGames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EmulatorProfileTest {
    // Gradle runs unit tests from the module folder, so the shipped files are one level up.
    private val profileDir = File("../profiles/emulators")
    private val systemDir = File("../profiles/systems")

    @Test
    fun onlyTheTwoScreenSystemsAreMarkedDualScreen() {
        val dual =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.filter { it.dualScreen }
        assertEquals(setOf("3ds", "nds"), dual.map { it.id }.toSet())
    }

    private fun profiles() =
        profileDir.listFiles { f -> f.extension == "yaml" }.orEmpty().sortedBy {
            it.name
        }.flatMap { EmulatorProfile.parseAll(it.readText()) }

    private fun byId(id: String) = profiles().first { it.id == id }

    @Test
    fun miniYamlReadsScalarsListsAndOneLevelOfNesting() {
        val m = MiniYaml.parse("# c\nid: a\nsystems: [x, \"y\"]\nlaunch:\n  action: v # trailing\nextras:\n  k: w\n")
        assertEquals("a", m["id"])
        assertEquals(listOf("x", "y"), m["systems"])
        @Suppress("UNCHECKED_CAST")
        assertEquals("v", (m["launch"] as Map<String, Any>)["action"])
        assertEquals(mapOf("k" to "w"), m["extras"])
    }

    @Test
    fun everyShippedProfileParsesAndNamesARealSystem() {
        val systems = systemDir.listFiles { f -> f.extension == "json" }.orEmpty().map { SystemDef.parse(it.readText()).id }.toSet()
        val all = profiles()
        assertTrue(all.size >= 4)
        all.forEach { p ->
            assertTrue(p.id, p.packageName.isNotEmpty() && p.activity.isNotEmpty())
            assertTrue("${p.id} systems", p.systems.isNotEmpty() && p.systems.all { it in systems })
        }
    }

    @Test
    fun everySystemDefaultEmulatorHasAProfile() {
        val ids = profiles().map { it.id }.toSet()
        systemDir.listFiles { f -> f.extension == "json" }.orEmpty().forEach {
            val d = SystemDef.parse(it.readText())
            // Android games are installed apps that open themselves, so that system has no emulator.
            if (d.id == AndroidGames.SYSTEM_ID) return@forEach
            assertTrue("${d.id} -> ${d.defaultEmulator}", d.defaultEmulator in ids)
            assertTrue(byId(d.defaultEmulator).supports(d.id))
        }
    }

    @Test
    fun androidGamesHaveASystemWithoutFileExtensions() {
        val d = SystemDef.parse(File(systemDir, "android.json").readText())
        assertEquals(AndroidGames.SYSTEM_ID, d.id)
        assertTrue(d.extensions.isEmpty())
        assertEquals("g-" + "%08x".format("android/app:com.example.game".hashCode()), AndroidGames.id("com.example.game"))
        assertEquals("com.example.game", AndroidGames.packageOf(AndroidGames.path("com.example.game")))
        assertNull(AndroidGames.packageOf("/sdcard/ROMs/Snes/a.sfc"))
    }

    @Test
    fun ppssppUsesAContentUri() {
        val spec = byId("ppsspp").buildLaunch("psp", "/r/Game.iso")!!
        assertEquals(DataMode.Content, spec.data)
        assertEquals("android.intent.action.VIEW", spec.action)
        assertTrue(spec.extras.isEmpty())
    }

    @Test
    fun dolphinPassesThePathAsAnExtra() {
        val spec = byId("dolphin").buildLaunch("gamecube", "/r/Kirby.rvz")!!
        assertEquals(DataMode.None, spec.data)
        assertEquals(mapOf("AutoStartFile" to "/r/Kirby.rvz"), spec.extras)
    }

    @Test
    fun retroarchFillsInTheCoreForTheSystemAndRefusesOthers() {
        val spec = byId("retroarch").buildLaunch("snes", "/r/Act.sfc")!!
        assertEquals("/r/Act.sfc", spec.extras["ROM"])
        assertTrue(spec.extras.getValue("LIBRETRO").endsWith("snes9x_libretro_android.so"))
        assertNull(byId("retroarch").buildLaunch("dreamcast", "/r/x.gdi"))
    }

    @Test
    fun profilesAreVerifiedUnlessMarked() {
        // New profiles stay marked until a game has booted from them on the Thor; add the id to this list while it is unverified.
        assertEquals(
            setOf(
                "yabasanshiro2",
                "m64plus-fz",
            ),
            profiles().filter { !it.verified }.map { it.id }.toSet(),
        )
        assertNotNull(byId("armsx2").buildLaunch("ps2", "/r/x.iso"))
    }

    @Test
    fun downloadSourcesAreHttpsFromTheEmulatorsOwnProject() {
        val retroarch = byId("retroarch")
        assertTrue(retroarch.sourceUrl!!.startsWith("https://buildbot.libretro.com/"))
        assertTrue(retroarch.sourceMb > 0)
        profiles().mapNotNull { it.sourceUrl }.forEach { assertTrue(it.startsWith("https://")) }
        assertNull(byId("ppsspp").sourceUrl)
    }

    @Test
    fun flycastGetsTheGameAsAPlainPath() {
        val spec = byId("flycast").buildLaunch("dreamcast", "/storage/emulated/0/Roms/Dreamcast/Crazy Taxi/Crazy Taxi (USA).chd")!!
        assertEquals(DataMode.Path, spec.data)
        assertEquals("com.flycast.emulator", spec.packageName)
    }

    @Test
    fun azaharRfOpensThe3dsGameFromAContentUri() {
        val spec = byId("azahar-rf").buildLaunch("3ds", "/r/Game.3ds")!!
        assertEquals("io.github.rfandango.azahar", spec.packageName)
        assertEquals("org.citra.citra_emu.activities.EmulationActivity", spec.activity)
        assertEquals(DataMode.Content, spec.data)
    }

    @Test
    fun azaharAndAzaharRfAreSeparateAppsForThe3ds() {
        val azahar = byId("azahar")
        val rf = byId("azahar-rf")
        assertEquals("org.azahar_emu.azahar", azahar.packageName)
        assertEquals("org.citra.citra_emu.activities.EmulationActivity", azahar.buildLaunch("3ds", "/r/Game.3ds")!!.activity)
        assertEquals(DataMode.Content, azahar.buildLaunch("3ds", "/r/Game.3ds")!!.data)
        assertTrue(azahar.packageName != rf.packageName)
    }

    @Test
    fun watermelondsBootsTheDsGameFromADocumentLinkInItsRomFolder() {
        val spec = byId("watermelonds").buildLaunch("nds", "/r/Game.nds")!!
        assertEquals("me.magnum.melondualds", spec.packageName)
        assertEquals("me.magnum.melondualds.LAUNCH_ROM", spec.action)
        assertEquals(DataMode.Tree, spec.data)
        assertTrue(spec.extras.isEmpty())
    }

    @Test
    fun duckstationBootsThePlayStationGameFromABootPathExtra() {
        val spec = byId("duckstation").buildLaunch("ps1", "/r/Game.cue")!!
        assertEquals("com.github.stenzek.duckstation", spec.packageName)
        assertEquals("com.github.stenzek.duckstation.EmulationActivity", spec.activity)
        assertNull(spec.action)
        assertEquals(DataMode.None, spec.data)
        assertEquals(mapOf("bootPath" to "/r/Game.cue"), spec.extras)
    }

    @Test
    fun thePlayStationIsRecognisedByItsFoldersAndDiscFiles() {
        val ps1 =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "ps1" }
        assertTrue(setOf("m3u", "cue", "chd", "pbp", "iso").all { it in ps1.extensions })
        assertTrue("bin" !in ps1.extensions)
        assertTrue(SystemDef.normalise("Ps1") in ps1.folderAliases && SystemDef.normalise("PSX") in ps1.folderAliases)
        assertEquals(57, ps1.screenscraperId)
        assertEquals("duckstation", ps1.defaultEmulator)
    }

    @Test
    fun hakuxOpensTheXboxGameFromAContentLink() {
        val spec = byId("hakux").buildLaunch("xbox", "/r/Game.iso")!!
        assertEquals("com.rfandango.haku_x", spec.packageName)
        assertEquals("com.rfandango.haku_x.LauncherActivity", spec.activity)
        assertEquals("android.intent.action.VIEW", spec.action)
        assertEquals(DataMode.Content, spec.data)
    }

    @Test
    fun theXboxIsRecognisedByItsFolderAndDiscImages() {
        val xbox =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "xbox" }
        assertTrue("iso" in xbox.extensions && SystemDef.normalise("Xbox") in xbox.folderAliases)
        assertEquals(32, xbox.screenscraperId)
        assertEquals("hakux", xbox.defaultEmulator)
    }

    @Test
    fun xendroidPlusStartsTheXbox360GameFromAFileLinkInAnExtra() {
        val spec =
            byId(
                "xendroid-plus",
            ).buildLaunch("x360", "/storage/emulated/0/ROMs/x360/Burnout Revenge (USA)/Burnout Revenge (USA).iso")!!
        assertEquals("xendroid.compose.fork", spec.packageName)
        assertEquals("xendroid.compose.EmulatorHostActivity", spec.activity)
        assertEquals("xendroid.intent.action.xendroid", spec.action)
        assertEquals(DataMode.None, spec.data)
        assertEquals(
            "file:///storage/emulated/0/ROMs/x360/Burnout%20Revenge%20(USA)/Burnout%20Revenge%20(USA).iso",
            spec.extras["game_uri"],
        )
    }

    @Test
    fun theOriginalXendroidSitsNextToXendroidPlusAsAnotherXbox360Choice() {
        val spec = byId("xendroid").buildLaunch("x360", "/r/Game.iso")!!
        assertEquals("xendroid.compose", spec.packageName)
        assertEquals("xendroid.compose.EmulatorHostActivity", spec.activity)
        assertEquals("file:///r/Game.iso", spec.extras["game_uri"])
        assertTrue(byId("xendroid").supports("x360") && byId("xendroid-plus").supports("x360"))
        assertNotEquals(byId("xendroid").packageName, byId("xendroid-plus").packageName)
    }

    @Test
    fun joey64OpensTheNintendo64GameFromAContentLinkWithNoExtras() {
        val spec = byId("joey64").buildLaunch("n64", "/r/Game.z64")!!
        assertEquals("com.joeysretro.joey64", spec.packageName)
        assertEquals("com.joeysretro.joey64.MainActivity", spec.activity)
        assertEquals("android.intent.action.VIEW", spec.action)
        assertEquals(DataMode.Content, spec.data)
        assertTrue(spec.extras.isEmpty())
    }

    @Test
    fun theNintendo64IsRecognisedByItsFolderAndCartridgeFiles() {
        val n64 =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "n64" }
        assertTrue(listOf("z64", "n64", "v64").all { it in n64.extensions })
        assertTrue(SystemDef.normalise("N64") in n64.folderAliases && SystemDef.normalise("Nintendo 64") in n64.folderAliases)
        assertEquals(14, n64.screenscraperId)
        assertEquals("joey64", n64.defaultEmulator)
    }

    @Test
    fun vita3kStartsTheTitleNamedInTheShortcutFile() {
        val dir = java.nio.file.Files.createTempDirectory("vita").toFile()
        val shortcut = File(dir, "Gravity Rush.dpt").apply { writeText("[vita_game_id] PCSA00011\n") }
        val spec = byId("vita3k-plus").buildLaunch("vita", shortcut.path)!!
        assertEquals("org.vita3kplus.emulator", spec.packageName)
        assertEquals("org.vita3k.emulator.Emulator", spec.activity)
        assertEquals(DataMode.None, spec.data)
        assertEquals(mapOf("title_id" to "PCSA00011"), spec.extras)
        val empty = File(dir, "Empty.dpt").apply { writeText("nothing here") }
        assertNull(byId("vita3k-plus").buildLaunch("vita", empty.path))
        assertNull(byId("vita3k-plus").buildLaunch("vita", File(dir, "Missing.dpt").path))
        assertEquals("PCSE00123", EmulatorProfile.titleId(File(dir, "Bare.dpt").apply { writeText("PCSE00123") }))
        assertEquals("PCSE00034", EmulatorProfile.titleId(File(dir, "Blobs.dpt").apply { writeText("[vita_game_id]\npcse00034") }))
    }

    @Test
    fun thePsVitaIsRecognisedByItsFolderAndShortcutFiles() {
        val vita =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "vita" }
        assertTrue("dpt" in vita.extensions && SystemDef.normalise("vita") in vita.folderAliases)
        assertTrue(SystemDef.normalise("PS Vita") in vita.folderAliases)
        assertEquals(62, vita.screenscraperId)
        assertEquals("vita3k-plus", vita.defaultEmulator)
    }

    @Test
    fun cemuOpensTheWiiUGameFromAContentLink() {
        val spec = byId("cemu").buildLaunch("wiiu", "/r/Game.wua")!!
        assertEquals("info.cemu.cemu", spec.packageName)
        assertEquals("info.cemu.cemu.emulation.EmulationActivity", spec.activity)
        assertEquals("android.intent.action.VIEW", spec.action)
        assertEquals(DataMode.Content, spec.data)
    }

    @Test
    fun theWiiUIsRecognisedByItsFolderAndPackedGameFiles() {
        val wiiu =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "wiiu" }
        assertTrue("wua" in wiiu.extensions && SystemDef.normalise("wiiu") in wiiu.folderAliases)
        assertTrue(SystemDef.normalise("Wii U") in wiiu.folderAliases)
        assertEquals(18, wiiu.screenscraperId)
        assertEquals("cemu", wiiu.defaultEmulator)
    }

    @Test
    fun armsx3OpensThePs3GameFromAPathExtraThroughArmsx2sActivity() {
        val spec = byId("armsx3").buildLaunch("ps3", "/r/Game.iso")!!
        assertEquals("com.armsx3", spec.packageName)
        assertEquals("com.armsx2.Main", spec.activity)
        assertEquals("android.intent.action.VIEW", spec.action)
        assertEquals(DataMode.None, spec.data)
        assertEquals("/r/Game.iso", spec.extras["path"])
        assertNotEquals(byId("armsx2").packageName, byId("armsx3").packageName)
    }

    @Test
    fun thePs3IsRecognisedByItsFolderAndStaysApartFromTheOtherPlayStations() {
        val defs = systemDir.listFiles { f -> f.extension == "json" }.orEmpty().map { SystemDef.parse(it.readText()) }.associateBy { it.id }
        val ps3 = defs.getValue("ps3")
        assertTrue("iso" in ps3.extensions && SystemDef.normalise("Ps3") in ps3.folderAliases)
        assertTrue(SystemDef.normalise("PlayStation 3") in ps3.folderAliases)
        val ps3Name = SystemDef.normalise("ps3")
        assertTrue(ps3Name !in defs.getValue("ps2").folderAliases)
        assertTrue(ps3Name !in defs.getValue("ps1").folderAliases)
        assertEquals(59, ps3.screenscraperId)
        assertEquals("armsx3", ps3.defaultEmulator)
    }

    @Test
    fun peanutsOpensASwitchEntryThroughItsFixedNameLaunchAlias() {
        val spec = byId("peanuts").buildLaunch("switch", "/r/Astral Chain [01007300020FA000].nutshell")!!
        assertEquals("dev.nxnative.android.peanuts", spec.packageName)
        assertEquals("dev.peanuts.launch.LaunchActivity", spec.activity)
        assertEquals("android.intent.action.VIEW", spec.action)
        assertEquals(DataMode.Content, spec.data)
    }

    @Test
    fun edenOpensSwitchFilesAndPeanutsOpensItsEntries() {
        val eden = byId("eden")
        val spec = eden.buildLaunch("switch", "/r/Game.nsp")!!
        assertEquals("dev.eden.eden_emulator", spec.packageName)
        assertEquals("org.yuzu.yuzu_emu.activities.EmulationActivity", spec.activity)
        assertEquals(DataMode.Tree, spec.data)
        assertTrue(eden.accepts("nsp") && eden.accepts("XCI") && !eden.accepts("nutshell"))
        assertTrue(byId("peanuts").accepts("nutshell") && !byId("peanuts").accepts("nsp"))
        assertTrue(byId("armsx3").accepts("iso") && byId("armsx3").accepts(null))
    }

    @Test
    fun theSwitchListsPeanutsEntriesAndIsRecognisedByItsFolder() {
        val defs = systemDir.listFiles { f -> f.extension == "json" }.orEmpty().map { SystemDef.parse(it.readText()) }.associateBy { it.id }
        val sw = defs.getValue("switch")
        assertEquals(setOf("nutshell", "nsp", "xci"), sw.extensions.toSet())
        assertTrue(sw.titleIds)
        assertTrue(SystemDef.normalise("Nintendo Switch") in sw.folderAliases)
        assertTrue(SystemDef.normalise("switch") in sw.folderAliases)
        assertEquals(225, sw.screenscraperId)
        assertEquals("peanuts", sw.defaultEmulator)
    }

    @Test
    fun theXbox360AndTheXboxStayApartByFolderName() {
        val defs = systemDir.listFiles { f -> f.extension == "json" }.orEmpty().map { SystemDef.parse(it.readText()) }.associateBy { it.id }
        val x360 = defs.getValue("x360")
        assertTrue(SystemDef.normalise("Xbox 360") in x360.folderAliases && SystemDef.normalise("x360") in x360.folderAliases)
        assertTrue(
            SystemDef.normalise("Xbox") !in x360.folderAliases && SystemDef.normalise("Xbox 360") !in defs.getValue("xbox").folderAliases,
        )
        assertEquals(33, x360.screenscraperId)
        assertEquals("xendroid-plus", x360.defaultEmulator)
    }

    @Test
    fun theTwoNintendoHandheldsAreRecognisedByTheirFoldersAndFiles() {
        val defs = systemDir.listFiles { f -> f.extension == "json" }.orEmpty().map { SystemDef.parse(it.readText()) }.associateBy { it.id }
        assertTrue("nds" in defs.getValue("nds").extensions && SystemDef.normalise("Nintendo DS") in defs.getValue("nds").folderAliases)
        assertTrue("3ds" in defs.getValue("3ds").extensions && SystemDef.normalise("Nintendo 3DS") in defs.getValue("3ds").folderAliases)
        assertEquals(15, defs.getValue("nds").screenscraperId)
        assertEquals(17, defs.getValue("3ds").screenscraperId)
    }

    @Test
    fun theGameBoysRunOnRetroArchWithTheGambatteCore() {
        val ra = byId("retroarch")
        listOf("gb", "gbc").forEach { id ->
            assertTrue(ra.supports(id))
            val spec = ra.buildLaunch(id, "/r/Game.gb")!!
            assertTrue(spec.extras.getValue("LIBRETRO").endsWith("gambatte_libretro_android.so"))
        }
        val defs = systemDir.listFiles { f -> f.extension == "json" }.orEmpty().map { SystemDef.parse(it.readText()) }
        assertEquals(setOf("gb"), defs.first { it.id == "gb" }.extensions.toSet())
        assertEquals(setOf("gbc", "gb"), defs.first { it.id == "gbc" }.extensions.toSet())
        assertEquals(9, defs.first { it.id == "gb" }.screenscraperId)
        assertEquals(10, defs.first { it.id == "gbc" }.screenscraperId)
    }

    @Test
    fun theGameBoyAdvanceRunsOnRetroArchWithTheMgbaCore() {
        val ra = byId("retroarch")
        assertTrue(ra.supports("gba"))
        assertTrue(ra.buildLaunch("gba", "/r/Game.gba")!!.extras.getValue("LIBRETRO").endsWith("mgba_libretro_android.so"))
        val gba =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "gba" }
        assertEquals(setOf("gba", "agb"), gba.extensions.toSet())
        assertEquals(12, gba.screenscraperId)
        assertEquals("gba", gba.folderAliases.first { it == "gba" })
    }

    @Test
    fun theNesRunsOnRetroArchWithTheMesenCore() {
        val ra = byId("retroarch")
        assertTrue(ra.supports("nes"))
        assertTrue(ra.buildLaunch("nes", "/r/Game.nes")!!.extras.getValue("LIBRETRO").endsWith("mesen_libretro_android.so"))
        val nes =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "nes" }
        assertEquals(setOf("nes", "unf", "unif"), nes.extensions.toSet())
        assertEquals(3, nes.screenscraperId)
        assertTrue("nintendo" in nes.folderAliases && "famicom" in nes.folderAliases)
    }

    @Test
    fun theGenesisRunsOnRetroArchWithGenesisPlusGx() {
        val ra = byId("retroarch")
        assertTrue(ra.supports("genesis"))
        assertTrue(ra.buildLaunch("genesis", "/r/Game.md")!!.extras.getValue("LIBRETRO").endsWith("genesis_plus_gx_libretro_android.so"))
        val md =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "genesis" }
        assertEquals(setOf("md", "gen", "smd", "bin"), md.extensions.toSet())
        assertEquals(1, md.screenscraperId)
        assertTrue("megadrive" in md.folderAliases && "genesis" in md.folderAliases)
    }

    @Test
    fun theSegaCdRunsOnRetroArchWithGenesisPlusGxAndListsDiscsNotTracks() {
        val ra = byId("retroarch")
        assertTrue(ra.supports("segacd"))
        assertTrue(ra.buildLaunch("segacd", "/r/Game.cue")!!.extras.getValue("LIBRETRO").endsWith("genesis_plus_gx_libretro_android.so"))
        val cd =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "segacd" }
        assertEquals(setOf("cue", "chd", "iso", "m3u"), cd.extensions.toSet())
        assertEquals(20, cd.screenscraperId)
        assertTrue("segacd" in cd.folderAliases && "megacd" in cd.folderAliases)
    }

    @Test
    fun theMasterSystemRunsOnRetroArchWithGenesisPlusGx() {
        val ra = byId("retroarch")
        assertTrue(ra.supports("mastersystem"))
        val core = ra.buildLaunch("mastersystem", "/r/Game.sms")!!.extras.getValue("LIBRETRO")
        assertTrue(core.endsWith("genesis_plus_gx_libretro_android.so"))
        val sms =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "mastersystem" }
        assertEquals(setOf("sms"), sms.extensions.toSet())
        assertEquals(2, sms.screenscraperId)
        assertTrue("master" in sms.folderAliases && "mastersystem" in sms.folderAliases)
    }

    @Test
    fun yabaSanshiro2ProOpensTheSaturnGameWithAClipAndAPathExtra() {
        val spec = byId("yabasanshiro2").buildLaunch("saturn", "/r/Game.cue")!!
        assertEquals("org.devmiyax.yabasanshioro2.pro", spec.packageName)
        assertEquals(DataMode.Clip, spec.data)
        assertEquals("org.uoyabause.android.Yabause", spec.activity)
        assertEquals("/r/Game.cue", spec.extras.getValue("org.uoyabause.android.FileNameUri"))
        val sat =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "saturn" }
        assertEquals(setOf("cue", "chd", "m3u", "iso"), sat.extensions.toSet())
        assertEquals(22, sat.screenscraperId)
        assertEquals("retroarch", sat.defaultEmulator)
        assertTrue(
            byId(
                "retroarch",
            ).buildLaunch("saturn", "/r/Game.cue")!!.extras.getValue("LIBRETRO").endsWith("mednafen_saturn_libretro_android.so"),
        )
    }

    @Test
    fun gameNativeOpensTheLinkForTheNumberInAFrontendFile() {
        val dir = java.nio.file.Files.createTempDirectory("gn").toFile()
        val steam = File(dir, "Trails.steam").apply { writeText("1018770\n") }
        val custom = File(dir, "Mine.pcgame").apply { writeText("-12") }
        val big = File(dir, "Added.steam").apply { writeText("18366033117036150784") }
        val spec = byId("gamenative").buildLaunch("pc", steam.path)!!
        assertEquals("app.gamenative", spec.packageName)
        assertEquals("app.gamenative.MainActivity", spec.activity)
        assertEquals(DataMode.Link, spec.data)
        assertEquals("gamenative://run?appid=1018770&gamesource=STEAM", spec.link)
        assertEquals("CUSTOM_GAME", byId("gamenative").sources["pcgame"])
        // An id that is not a positive Int (DroidDeck numbers its added games with 64 bits) cannot be used by GameNative.
        assertNull(byId("gamenative").buildLaunch("pc", big.path))
        assertNull(byId("gamenative").buildLaunch("pc", custom.path))
        assertTrue(byId("gamenative").readsGameId && !byId("droiddeck").readsGameId)
    }

    @Test
    fun cemuPlusSitsNextToCemuAndOpensWiiUGamesTheSameWay() {
        val plus = byId("cemu-plus").buildLaunch("wiiu", "/r/Game.wua")!!
        val cemu = byId("cemu").buildLaunch("wiiu", "/r/Game.wua")!!
        assertEquals("info.cemu.cemuplus", plus.packageName)
        assertEquals("info.cemu.cemu", cemu.packageName)
        assertEquals(cemu.activity, plus.activity)
        assertEquals(DataMode.Content, plus.data)
        assertEquals(setOf("wiiu"), byId("cemu-plus").systems)
    }

    @Test
    fun wiiGamesOpenInDolphinLikeGameCubeOnes() {
        val wii =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "wii" }
        assertEquals("dolphin", wii.defaultEmulator)
        assertEquals(16, wii.screenscraperId)
        assertTrue(setOf("rvz", "wbfs", "iso").all { it in wii.extensions })
        assertTrue("wii" in wii.folderAliases)
        val spec = byId("dolphin").buildLaunch("wii", "/r/Game.rvz")!!
        assertEquals("org.dolphinemu.dolphinemu", spec.packageName)
        assertEquals(mapOf("AutoStartFile" to "/r/Game.rvz"), spec.extras)
        assertTrue("wii" in byId("dolphin").systems && "gamecube" in byId("dolphin").systems)
    }

    @Test
    fun atari2600RunsInRetroArchWithTheStellaCore() {
        val atari =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "atari2600" }
        assertEquals("retroarch", atari.defaultEmulator)
        assertEquals(26, atari.screenscraperId)
        assertTrue("a26" in atari.extensions && "atari2600" in atari.folderAliases)
        val spec = byId("retroarch").buildLaunch("atari2600", "/r/Joust.a26")!!
        assertEquals("/data/user/0/com.retroarch.aarch64/cores/stella_libretro_android.so", spec.extras["LIBRETRO"])
        assertEquals("/r/Joust.a26", spec.extras["ROM"])
    }

    @Test
    fun asterwakeOpensSwitch2NupFilesThroughItsLaunchAlias() {
        val sw2 =
            systemDir.listFiles {
                    f ->
                f.extension == "json"
            }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "switch2" }
        assertEquals("asterwake", sw2.defaultEmulator)
        assertEquals(setOf("nup"), sw2.extensions)
        assertTrue("switch2" in sw2.folderAliases && "nx2" in sw2.folderAliases)
        val spec = byId("asterwake").buildLaunch("switch2", "/r/Game.nup")!!
        assertEquals("dev.asterwake.android", spec.packageName)
        assertEquals("dev.asterwake.android.Launch", spec.activity)
        assertEquals(DataMode.None, spec.data)
        assertEquals(mapOf("game" to "/r/Game.nup"), spec.extras)
    }

    @Test
    fun droidDeckOpensPcGameFilesThroughItsFrontEndActivity() {
        val spec = byId("droiddeck").buildLaunch("pc", "/r/Game.steam")!!
        assertEquals("com.droiddeck.launcher", spec.packageName)
        assertEquals("com.droiddeck.launcher.FrontEndActivity", spec.activity)
        assertEquals(DataMode.Content, spec.data)
        val pc = systemDir.listFiles { f -> f.extension == "json" }.orEmpty().map { SystemDef.parse(it.readText()) }.first { it.id == "pc" }
        assertTrue(setOf("steam", "epic", "gog").all { it in pc.extensions })
        // GameNative writes a .pcgame file for each game added from a folder, so it is listed again.
        assertTrue("pcgame" in pc.extensions)
        // A .url file is a website shortcut (SteamRIP leaves one in its folders), not a game.
        assertFalse("url" in pc.extensions)
        assertEquals("droiddeck", pc.defaultEmulator)
        assertTrue("windows" in pc.folderAliases && "pc" in pc.folderAliases)
    }

    @Test
    fun playStoreEmulatorsOpenTheirStorePageInsteadOfDownloading() {
        listOf("dolphin", "ppsspp", "duckstation").forEach {
            assertTrue(it, byId(it).playStore)
            assertNull(it, byId(it).sourceUrl)
        }
        assertNotNull(byId("armsx2").sourceUrl)
        assertFalse(byId("armsx2").playStore)
    }
}
