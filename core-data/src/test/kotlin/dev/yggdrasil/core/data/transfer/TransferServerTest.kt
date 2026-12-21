package dev.yggdrasil.core.data.transfer

import dev.yggdrasil.core.data.scan.SystemDef
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.CopyOnWriteArrayList

class TransferServerTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun def(id: String, name: String, vararg ext: String) =
        SystemDef(id, name, "", 0, ext.toSet(), emptySet<String>() + SystemDef.normalise(id) + SystemDef.normalise(name), "", 0, 0, "")

    private val defs = listOf(def("snes", "SNES", "sfc", "smc"), def("ps2", "PlayStation 2", "iso", "chd"))
    private lateinit var root: File
    private lateinit var server: TransferServer
    private val events = CopyOnWriteArrayList<TransferEvent>()
    private var port = 0

    @Before
    fun up() {
        root = tmp.newFolder("roms")
        server = TransferServer(defs, { listOf(root) }, "4821") { events += it }
        port = server.start(0)
    }

    @After
    fun down() = server.stop()

    private fun put(
        system: String,
        name: String,
        body: ByteArray,
        pin: String = "4821",
        overwrite: Boolean = false,
        extra: String = "",
        headers: Map<String, String> = emptyMap(),
    ): Pair<Int, String> {
        val q = "system=$system&name=${URLEncoder.encode(name, "UTF-8")}" + (if (overwrite) "&overwrite=1" else "") + extra
        val c = URL("http://127.0.0.1:$port/api/upload?$q").openConnection() as HttpURLConnection
        c.requestMethod = "PUT"
        c.doOutput = true
        c.setRequestProperty("X-Pin", pin)
        headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        c.setFixedLengthStreamingMode(body.size.toLong())
        c.outputStream.use { it.write(body) }
        val code = c.responseCode
        val text = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
        return code to text
    }

    @Test
    fun uploadLandsInTheMatchingFolderAndLeavesNoPartFile() {
        File(root, "SNES").mkdirs()
        val data = ByteArray(3 * 1024 * 1024) { (it % 251).toByte() }
        val (code, _) = put("snes", "Game.sfc", data)
        assertEquals(200, code)
        assertTrue(File(root, "SNES/Game.sfc").readBytes().contentEquals(data))
        assertTrue(File(root, "SNES").listFiles().orEmpty().none { it.name.endsWith(".part") })
        assertTrue(events.any { it is TransferEvent.Done })
    }

    @Test
    fun aMissingSystemFolderIsCreatedNamedAfterTheSystemId() {
        assertEquals(200, put("ps2", "Disc.iso", ByteArray(10)).first)
        assertTrue(File(root, "ps2/Disc.iso").isFile)
    }

    @Test
    fun wrongPinIsRefusedAndWritesNothing() {
        assertEquals(401, put("snes", "x.sfc", ByteArray(10), pin = "0000").first)
        assertEquals(0, root.listFiles().orEmpty().size)
    }

    @Test
    fun fiveWrongPinsLockTheClientOut() {
        repeat(5) { put("snes", "x.sfc", ByteArray(1), pin = "0000") }
        assertEquals(429, put("snes", "x.sfc", ByteArray(1)).first)
    }

    @Test
    fun aFileForAnotherSystemIsRefusedWithAHint() {
        val (code, text) = put("snes", "Disc.iso", ByteArray(10))
        assertEquals(415, code)
        assertTrue(text.contains("PlayStation 2"))
    }

    @Test
    fun anUnknownExtensionIsRefused() {
        assertEquals(415, put("snes", "notes.txt", ByteArray(10)).first)
    }

    @Test
    fun anExistingFileAsksFirstThenOverwritesOnRequest() {
        assertEquals(200, put("snes", "Game.sfc", ByteArray(4) { 1 }).first)
        assertEquals(409, put("snes", "Game.sfc", ByteArray(4) { 2 }).first)
        assertEquals(1, File(root, "snes/Game.sfc").readBytes()[0].toInt())
        assertEquals(200, put("snes", "Game.sfc", ByteArray(4) { 2 }, overwrite = true).first)
        assertEquals(2, File(root, "snes/Game.sfc").readBytes()[0].toInt())
    }

    @Test
    fun folderPartsInTheNameAreStripped() {
        assertEquals(200, put("snes", "../../evil.sfc", ByteArray(4)).first)
        assertTrue(File(root, "snes/evil.sfc").isFile)
        assertFalse(File(tmp.root, "evil.sfc").exists())
    }

    @Test
    fun checkWarnsBeforeAnyBytesAreSent() {
        put("snes", "Game.sfc", ByteArray(4))

        fun check(q: String) =
            (URL("http://127.0.0.1:$port/api/check?$q").openConnection() as HttpURLConnection)
                .apply { setRequestProperty("X-Pin", "4821") }.responseCode
        assertEquals(409, check("system=snes&name=Game.sfc"))
        assertEquals(200, check("system=snes&name=Game.sfc&overwrite=1"))
        assertEquals(200, check("system=snes&name=New.sfc"))
        assertEquals(415, check("system=snes&name=Disc.iso"))
    }

    @Test
    fun aDroppedConnectionLeavesNoGameBehindOnlyAHiddenUnfinishedFile() {
        File(root, "SNES").mkdirs()
        val socket = java.net.Socket("127.0.0.1", port)
        val head = "PUT /api/upload?system=snes&name=Half.sfc HTTP/1.1\r\nX-Pin: 4821\r\nContent-Length: 1000000\r\n\r\n"
        socket.getOutputStream().write(head.toByteArray() + ByteArray(1000))
        socket.close()
        Thread.sleep(500)
        assertFalse(File(root, "SNES/Half.sfc").exists())
        assertTrue(File(root, "SNES").listFiles().orEmpty().all { it.name.startsWith(".") })
        assertTrue(events.any { it is TransferEvent.Failed })
    }

    private fun get(path: String): String {
        val c = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
        c.setRequestProperty("X-Pin", "4821")
        return c.inputStream.bufferedReader().readText()
    }

    @Test
    fun aDroppedUploadCarriesOnFromWhereItStopped() {
        File(root, "SNES").mkdirs()
        val data = ByteArray(2_000_000) { (it % 247).toByte() }
        val half = 800_000
        val socket = java.net.Socket("127.0.0.1", port)
        val head = "PUT /api/upload?system=snes&name=Big.sfc HTTP/1.1\r\nX-Pin: 4821\r\nContent-Length: ${data.size}\r\n\r\n"
        socket.getOutputStream().write(head.toByteArray() + data.copyOf(half))
        socket.getOutputStream().flush()
        Thread.sleep(500)
        socket.close()
        Thread.sleep(500)
        assertFalse(File(root, "SNES/Big.sfc").exists())
        val resume = get("/api/check?system=snes&name=Big.sfc&size=${data.size}")
        assertTrue(resume, resume.contains("\"resume\":$half"))
        val (code, _) =
            put("snes", "Big.sfc", data.copyOfRange(half, data.size), headers = mapOf("X-Offset" to "$half", "X-Total" to "${data.size}"))
        assertEquals(200, code)
        assertTrue(File(root, "SNES/Big.sfc").readBytes().contentEquals(data))
        assertTrue(File(root, "SNES").listFiles().orEmpty().none { it.name.endsWith(".part") })
    }

    @Test
    fun anOffsetThatDoesNotMatchTheUnfinishedFileIsRefused() {
        File(root, "SNES").mkdirs()
        val (code, _) = put("snes", "Odd.sfc", ByteArray(10), headers = mapOf("X-Offset" to "5", "X-Total" to "15"))
        assertEquals(416, code)
        assertFalse(File(root, "SNES/Odd.sfc").exists())
    }

    @Test
    fun staleUnfinishedFilesAreSweptWhenTheServerStarts() {
        val dir = File(root, "SNES").apply { mkdirs() }
        val old = File(dir, ".yggdrasil-aaaa.part").apply { writeText("x") }
        val fresh = File(dir, ".yggdrasil-bbbb.part").apply { writeText("x") }
        old.setLastModified(System.currentTimeMillis() - 5L * 24 * 60 * 60 * 1000)
        val again = TransferServer(defs, { listOf(root) }, "4821") {}
        again.start(0)
        Thread.sleep(500)
        again.stop()
        assertFalse(old.exists())
        assertTrue(fresh.exists())
    }

    @Test
    fun everyRootIsOfferedAndTheChosenOneIsUsed() {
        val sd = tmp.newFolder("sdcard")
        File(root, "SNES").mkdirs()
        server.stop()
        server = TransferServer(defs, { listOf(root, sd) }, "4821") { events += it }
        port = server.start(0)
        val systems = get("/api/systems")
        assertTrue(systems, systems.contains("\"root\":0") && systems.contains("\"root\":1"))
        assertEquals(200, put("snes", "OnCard.sfc", ByteArray(4), extra = "&root=1").first)
        assertTrue(File(sd, "snes/OnCard.sfc").isFile)
        assertEquals(200, put("snes", "Default.sfc", ByteArray(4)).first)
        assertTrue(File(root, "SNES/Default.sfc").isFile)
    }

    @Test
    fun rootLabelsTellInternalFromSdCard() {
        assertEquals("Internal storage", TransferServer.rootLabel(File("/storage/emulated/0/ROMs")))
        assertEquals("SD card", TransferServer.rootLabel(File("/storage/FAAF-1285/roms")))
    }

    @Test
    fun thePageIsServedWithoutAPin() {
        val c = URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection
        assertEquals(200, c.responseCode)
        assertTrue(c.inputStream.bufferedReader().readText().contains("YGGDRASIL TRANSFER"))
    }

    @Test
    fun cleanNameRejectsHiddenAndEmptyNames() {
        assertEquals(null, TransferServer.cleanName(".hidden.sfc"))
        assertEquals(null, TransferServer.cleanName("   "))
        assertEquals("a_b.sfc", TransferServer.cleanName("a:b.sfc"))
    }
}
