package dev.yggdrasil.core.data

import dev.yggdrasil.core.data.scan.RomScanner
import dev.yggdrasil.core.data.scan.SystemDef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RomScannerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val defs =
        listOf(
            def("psp", "[\"iso\",\"cso\"]", "[\"playstation portable\"]"),
            def("gamecube", "[\"iso\",\"rvz\"]", "[\"gc\",\"game cube\"]"),
            def("snes", "[\"sfc\",\"smc\",\"zip\"]", "[\"super nintendo\"]"),
            def("ps1", "[\"m3u\",\"cue\",\"chd\"]", "[\"psx\",\"playstation\"]"),
        )
    private val scanner = RomScanner(defs)

    private fun def(id: String, ext: String, alias: String) =
        SystemDef.parse(
            """{"id":"$id","name":"$id","maker":"x","year":2000,"extensions":$ext,"folderAliases":$alias,
            "defaultEmulator":"e","tileBg":"#112233","tileFg":"#445566","iconPath":"M0 0"}""",
        )

    private fun file(path: String): File = File(tmp.root, path).also { it.parentFile?.mkdirs() }.also { it.writeText("x") }

    @Test
    fun matchesFoldersByAliasIgnoringCaseAndPunctuation() {
        assertEquals("gamecube", scanner.match("GAMECUBE")?.id)
        assertEquals("gamecube", scanner.match("Game-Cube")?.id)
        assertEquals("gamecube", scanner.match("GC")?.id)
        assertEquals("psp", scanner.match("Playstation Portable")?.id)
        assertEquals("snes", scanner.match("Super_Nintendo")?.id)
        assertNull(scanner.match("Wii U"))
    }

    @Test
    fun keepsOnlyKnownExtensionsAndReportsUnmatchedFolders() {
        file("Psp/Burnout Legends (USA).iso")
        file("Psp/readme.txt")
        file("Psp/.hidden.iso")
        file("Snes/ActRaiser.sfc")
        file("Atari 2600/Pitfall.a26")
        val report = scanner.scan(tmp.root)
        assertEquals(listOf("ActRaiser", "Burnout Legends"), report.games.map { it.title }.sorted())
        assertEquals(listOf("Atari 2600"), report.unmatchedFolders)
        assertEquals(1, report.skippedFiles)
    }

    @Test
    fun rescanOfOneSystemReadsOnlyThatSystemsFolders() {
        file("Psp/Burnout Legends (USA).iso")
        file("Snes/ActRaiser.sfc")
        file("Atari 2600/Pitfall.a26")
        val seen = mutableListOf<String>()
        val report = scanner.scan(tmp.root, { seen += it }, onlySystem = "snes")
        assertEquals(listOf("ActRaiser"), report.games.map { it.title })
        assertEquals(listOf("Snes"), seen)
        assertEquals(emptyList<String>(), report.unmatchedFolders)
    }

    @Test
    fun findsGamesInSubfoldersButNotTooDeep() {
        file("Gamecube/Mario/Mario Party.iso")
        file("Gamecube/a/b/c/d/Too Deep.iso")
        assertEquals(listOf("Mario Party"), scanner.scan(tmp.root).games.map { it.title })
    }

    @Test
    fun aMultiDiscGameShowsOnceAsItsPlaylistAndASingleDiscStaysAGame() {
        file("PSX/Chrono Cross/Chrono Cross (Disc 1).cue")
        file("PSX/Chrono Cross/Chrono Cross (Disc 1).bin")
        file("PSX/Chrono Cross/Chrono Cross (Disc 2).cue")
        File(tmp.root, "PSX/Chrono Cross/Chrono_Cross.m3u").writeText("Chrono Cross (Disc 1).cue\r\nChrono Cross (Disc 2).cue")
        file("PSX/Crash/Crash Bandicoot (USA).cue")
        val titles = scanner.scan(tmp.root).games.map { it.title }.sorted()
        assertEquals(listOf("Chrono Cross", "Crash Bandicoot"), titles)
    }

    private val switchScanner =
        RomScanner(
            listOf(
                SystemDef.parse(
                    """{"id":"switch","name":"Switch","maker":"x","year":2017,"extensions":["nutshell","nsp","xci"],"titleIds":true,
                    "folderAliases":["switch"],"defaultEmulator":"e","tileBg":"#112233","tileFg":"#445566","iconPath":"M0 0"}""",
                ),
            ),
        )

    @Test
    fun aSwitchFolderListsBaseGamesOnlyAndLeavesOutUpdatesAndAddOns() {
        file("switch/Astral Chain/Astral Chain [01007300020FA000].nsp")
        file("switch/Astral Chain/Astral Chain (NSP)(Update 1.0.1).nsp")
        file("switch/Astral Chain/Astral Chain [0100C1F0051B6800].nsp")
        file("switch/Fire Emblem Engage/Fire Emblem Engage [Wave 1 DLC][0100A6301214F001][USA][v0].nsp")
        file("switch/Fire Emblem Engage/Fire Emblem Engage [0100A6301214E000][USA][v0](eShop).nsp")
        file("switch/Fire Emblem Engage/Fire Emblem Engage [0100A6301214E800][USA][v327680].nsp")
        file("switch/Princess Peach Showtime!/Princess Peach Showtime.xci")
        val report = switchScanner.scan(tmp.root)
        assertEquals(listOf("Astral Chain", "Fire Emblem Engage", "Princess Peach Showtime"), report.games.map { it.title }.sorted())
        assertEquals(4, report.skippedFiles)
    }

    @Test
    fun aSwitchGameWithAPeanutsEntryShowsOnlyAsTheEntry() {
        file("switch/Super Mario 3D World + Bowser's Fury [010028600EBDA000].nutshell")
        file("switch/Super Mario 3d World/Super Mario 3D World + Bowsers Fury [010028600EBDA000] [v0].nsp")
        file("switch/Kirby/Kirby and the Forgotten Land [01004D300C5AE000][v0](eShop).nsp")
        val games = switchScanner.scan(tmp.root).games
        assertEquals(2, games.size)
        assertEquals(setOf("nutshell", "nsp"), games.map { File(it.path).extension }.toSet())
        assertTrue(games.any { it.path.endsWith(".nutshell") && it.title == "Super Mario 3D World + Bowser's Fury" })
    }

    @Test
    fun otherSystemsKeepEveryFileTheyListWhateverItsName() {
        file("gc/Game [0100AAAA0000F001] (Update).rvz")
        assertEquals(1, scanner.scan(tmp.root).games.size)
    }

    @Test
    fun readsTheLastTitleIdInAFileName() {
        assertEquals("0100A6301214F001", RomScanner.titleId("Game [Wave 1 DLC][0100a6301214f001][USA][v0].nsp"))
        assertNull(RomScanner.titleId("Princess Peach Showtime.xci"))
        assertNull(RomScanner.titleId("Mario Kart [WAVE][010015200002300x].nsp"))
    }

    @Test
    fun cleansTitles() {
        assertEquals("Fire Emblem: Path of Radiance", RomScanner.cleanTitle("Fire Emblem_ Path of Radiance (USA) [!]"))
        assertEquals("Crazy Taxi 2", RomScanner.cleanTitle("Crazy_Taxi_2 (Disc 1)"))
        assertEquals("(USA)", RomScanner.cleanTitle("(USA)"))
    }

    @Test
    fun idsAreStableAndSystemScoped() {
        file("Psp/Game.iso")
        val a = scanner.scan(tmp.root).games.single().id
        val b = scanner.scan(tmp.root).games.single().id
        assertEquals(a, b)
        assertTrue(a.startsWith("g-"))
        assertNotNull(a)
    }
}
