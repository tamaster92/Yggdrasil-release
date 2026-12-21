package dev.yggdrasil.core.data.ra

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

class RaTest {
    private fun md5(vararg parts: ByteArray): String {
        val d = MessageDigest.getInstance("MD5")
        parts.forEach { d.update(it) }
        return d.digest().joinToString("") { "%02x".format(it) }
    }

    private class Item(val name: String, val lba: Int, val size: Int, val dir: Boolean)

    /** Builds a small ISO 9660 image: a descriptor at sector 16, then each directory and file at its sector. */
    private fun iso(dirs: Map<Int, List<Item>>, files: Map<Int, ByteArray>, rootLba: Int = 18): File {
        val sectors = HashMap<Int, ByteArray>()
        val descriptor = ByteArray(2048)
        descriptor[0] = 1
        "CD001".forEachIndexed { i, c -> descriptor[1 + i] = c.code.toByte() }
        put32(descriptor, 156 + 2, rootLba)
        put32(descriptor, 156 + 10, 2048)
        sectors[16] = descriptor
        for ((lba, items) in dirs) {
            val out = ByteArrayOutputStream()
            for (item in items) {
                val name = item.name.toByteArray()
                var length = 33 + name.size
                if (length % 2 == 1) length++
                val rec = ByteArray(length)
                rec[0] = length.toByte()
                put32(rec, 2, item.lba)
                put32(rec, 10, item.size)
                rec[25] = if (item.dir) 2 else 0
                rec[32] = name.size.toByte()
                name.copyInto(rec, 33)
                out.write(rec)
            }
            sectors[lba] = out.toByteArray().copyOf(2048)
        }
        for ((lba, data) in files) sectors[lba] = data
        val last = sectors.keys.max()
        val file = File.createTempFile("disc", ".iso")
        file.outputStream().use { o ->
            for (s in 0..last) {
                val b = sectors[s] ?: ByteArray(2048)
                o.write(b)
                if (b.size % 2048 != 0) o.write(ByteArray(2048 - b.size % 2048))
            }
        }
        return file
    }

    private fun put32(b: ByteArray, at: Int, v: Int) {
        for (i in 0..3) b[at + i] = (v shr (8 * i)).toByte()
    }

    @Test
    fun pspHashIsParamThenEboot() {
        val sfo = "param-sfo".toByteArray()
        val boot = "eboot-bin".toByteArray()
        val file =
            iso(
                dirs =
                    mapOf(
                        18 to listOf(Item("PSP_GAME", 19, 2048, true)),
                        19 to listOf(Item("PARAM.SFO;1", 21, sfo.size, false), Item("SYSDIR", 20, 2048, true)),
                        20 to listOf(Item("EBOOT.BIN;1", 22, boot.size, false)),
                    ),
                files = mapOf(21 to sfo, 22 to boot),
            )
        assertEquals(md5(sfo, boot), RaHasher.hash("psp", file))
        file.delete()
    }

    @Test
    fun ps2HashIsBootNameThenExecutable() {
        val exe = "executable".toByteArray()
        val cnf = "BOOT2 = cdrom0:\\SLUS_123.45;1\r\nVER = 1.00\r\n".toByteArray()
        val file =
            iso(
                dirs = mapOf(18 to listOf(Item("SYSTEM.CNF;1", 19, cnf.size, false), Item("SLUS_123.45;1", 20, exe.size, false))),
                files = mapOf(19 to cnf, 20 to exe),
            )
        assertEquals(md5("SLUS_123.45".toByteArray(), exe), RaHasher.hash("ps2", file))
        file.delete()
    }

    @Test
    fun notAnIsoGivesNoHash() {
        val file = File.createTempFile("not", ".iso").apply { writeBytes(ByteArray(40_000)) }
        assertNull(RaHasher.hash("psp", file))
        assertNull(RaHasher.hash("gamecube", file))
        file.delete()
    }

    @Test
    fun snesHashSkipsACopierHeader() {
        val body = ByteArray(2048) { (it % 251).toByte() }
        val plain = File.createTempFile("snes-plain", ".sfc").apply { writeBytes(body) }
        val headed = File.createTempFile("snes-headed", ".smc").apply { writeBytes(ByteArray(512) + body) }
        assertEquals(md5(body), RaHasher.hash("snes", plain))
        assertEquals(md5(body), RaHasher.hash("snes", headed))
        plain.delete()
        headed.delete()
    }

    @Test
    fun parsesTheGameListAndProfile() {
        val list =
            RaClient.parseGameList(
                """[{"ID":7,"Title":"Chrono Trigger","Hashes":["AB12","cd34"]},{"ID":0,"Title":"x"},{"Title":"y"}]""",
            )!!
        assertEquals(1, list.size)
        assertEquals(RaGameEntry(7, "Chrono Trigger", listOf("AB12", "cd34")), list[0])
        assertNull(RaClient.parseGameList("not json"))
        assertEquals(RaProfile("Me", 1234), RaClient.parseProfile("""{"User":"Me","TotalPoints":1234}"""))
        assertNull(RaClient.parseProfile("""{"Message":"nope"}"""))
    }

    @Test
    fun namesAreMatchedAfterTidying() {
        assertEquals("legend of zelda", RaMatcher.normalize("The Legend of Zelda (USA) [!]"))
        assertEquals("sonic and knuckles", RaMatcher.normalize("Sonic & Knuckles"))
        assertEquals("super mario world", RaMatcher.normalize("Super Mario World ~Hack~ (Rev 1)"))
        val index = RaMatcher.nameIndex(listOf(RaGameEntry(1, "Gran Turismo | GT", emptyList())))
        assertEquals(1, RaMatcher.byName("GT (Europe)", index)?.id)
        assertNull(RaMatcher.byName("Gran Turismo 2", index))
    }

    @Test
    fun matchingPrefersHashThenNameAndKeepsManualMatches() =
        runBlocking {
            val stored = HashMap<String, RaStoredMatch>()
            stored["g3"] = RaStoredMatch("g3", 99, "By hand", RaMatchService.MANUAL)
            val store =
                object : RaMatchStore {
                    override suspend fun saved() = stored.values.toList()

                    override suspend fun put(match: RaStoredMatch) {
                        stored[match.gameId] = match
                    }

                    override suspend fun remove(gameId: String) {
                        stored.remove(gameId)
                    }
                }
            val rows =
                listOf(
                    RaGameRow("g1", "Hashed Game", "snes", "/x/1.sfc"),
                    RaGameRow("g2", "Named Game (USA)", "snes", "/x/2.sfc"),
                    RaGameRow("g3", "Whatever", "snes", "/x/3.sfc"),
                    RaGameRow("g4", "Unknown", "snes", "/x/4.sfc"),
                    RaGameRow("g5", "Wii Thing", "wii", "/x/5.rvz"),
                )
            val list = listOf(RaGameEntry(10, "Real Title", listOf("AAAA")), RaGameEntry(11, "Named Game", listOf("BBBB")))
            val service =
                RaMatchService(
                    games = { rows },
                    store = store,
                    lists = RaGameLists { if (it == 3) list else null },
                    hasher = { _, f -> if (f.name == "1.sfc") "aaaa" else null },
                    pauseMs = 0,
                )
            val r = service.matchAll()
            assertEquals(RaMatchSummary(total = 5, byHash = 1, byName = 1, unmatched = 1, skipped = 1, failedSystems = emptyList()), r)
            assertEquals(10, stored["g1"]?.raGameId)
            assertEquals(RaMatchService.HASH, stored["g1"]?.how)
            assertEquals(RaMatchService.NAME, stored["g2"]?.how)
            assertEquals("By hand", stored["g3"]?.raTitle)
            assertNull(stored["g4"])
            assertTrue(stored.size == 3)
        }

    @Test
    fun aFailedListIsReportedNotCounted() =
        runBlocking {
            val service =
                RaMatchService(
                    games = { listOf(RaGameRow("g", "T", "psp", "/p")) },
                    store =
                        object : RaMatchStore {
                            override suspend fun saved() = emptyList<RaStoredMatch>()

                            override suspend fun put(match: RaStoredMatch) = Unit

                            override suspend fun remove(gameId: String) = Unit
                        },
                    lists = RaGameLists { null },
                    pauseMs = 0,
                )
            val r = service.matchAll()
            assertEquals(listOf("psp"), r.failedSystems)
            assertEquals(0, r.unmatched)
            assertNotNull(r)
        }
}
