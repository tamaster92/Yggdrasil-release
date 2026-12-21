@file:Suppress("MagicNumber")

package dev.yggdrasil.core.data.transfer

import dev.yggdrasil.core.data.scan.RomScanner
import dev.yggdrasil.core.data.scan.SystemDef
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

sealed interface TransferEvent {
    data class Started(val id: Long, val name: String, val systemName: String, val total: Long) : TransferEvent

    data class Progress(val id: Long, val received: Long) : TransferEvent

    data class Done(val id: Long, val file: File) : TransferEvent

    data class Failed(val id: Long, val reason: String) : TransferEvent
}

/**
 * A small HTTP server that takes ROM files sent from a browser. A file is sent as the raw body of a PUT, so it streams
 * straight to disk without being held in memory, and it only gets its real name once every byte has arrived.
 */
@Suppress("TooManyFunctions")
class TransferServer(
    private val defs: List<SystemDef>,
    private val roots: () -> List<File>,
    private val pin: String,
    private val onEvent: (TransferEvent) -> Unit,
) {
    private var server: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()
    private val ids = AtomicLong(1)
    private val failures = ConcurrentHashMap<String, Pair<Int, Long>>()
    private val scanner = RomScanner(defs)
    private val sending = ConcurrentHashMap.newKeySet<String>()

    /** Starts listening on [port], or on any free port if that one is taken. Returns the port in use. */
    fun start(port: Int = DEFAULT_PORT): Int {
        val socket =
            runCatching {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(port))
                }
            }
                .getOrElse { ServerSocket(0) }
        server = socket
        pool.execute { runCatching { sweepOldParts() } }
        pool.execute {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                pool.execute { client.use { runCatching { handle(it) } } }
            }
        }
        return socket.localPort
    }

    fun stop() {
        runCatching { server?.close() }
        pool.shutdownNow()
    }

    private class Request(val method: String, val path: String, val query: Map<String, String>, val headers: Map<String, String>)

    private fun handle(socket: Socket) {
        socket.soTimeout = READ_TIMEOUT_MS
        val input = BufferedInputStream(socket.getInputStream(), BUFFER)
        val out = socket.getOutputStream()
        val request = readRequest(input) ?: return reply(out, 400, "text/plain", "Bad request")
        val ip = socket.inetAddress.hostAddress.orEmpty()
        when {
            request.method == "GET" && request.path == "/" -> reply(out, 200, "text/html; charset=utf-8", TransferPage.HTML)
            request.path.startsWith("/api/") -> api(request, ip, input, out)
            else -> reply(out, 404, "text/plain", "Not found")
        }
    }

    private fun api(request: Request, ip: String, input: InputStream, out: OutputStream) {
        val locked = failures[ip]?.let { (count, until) -> count >= MAX_FAILURES && System.currentTimeMillis() < until } == true
        if (locked) return reply(out, 429, "text/plain", "Too many wrong PINs. Wait a minute.")
        val given = request.headers["x-pin"].orEmpty()
        if (!MessageDigest.isEqual(given.toByteArray(), pin.toByteArray())) {
            failures.merge(
                ip,
                1 to System.currentTimeMillis() + LOCK_MS,
            ) { old, _ -> old.first + 1 to System.currentTimeMillis() + LOCK_MS }
            return reply(out, 401, "text/plain", "Wrong PIN")
        }
        failures.remove(ip)
        when {
            request.method == "GET" && request.path == "/api/systems" -> reply(out, 200, "application/json", systemsJson())
            request.method == "GET" && request.path == "/api/check" -> check(request, out)
            request.method == "PUT" && request.path == "/api/upload" -> upload(request, input, out)
            else -> reply(out, 404, "text/plain", "Not found")
        }
    }

    /** Where games can go: every system with the places it can be sent (each ROM root, and the folder there if it exists). */
    private fun systemsJson(): String {
        val places = roots().filter { it.isDirectory }
        return defs.joinToString(",", "{\"systems\":[", "]}") { def ->
            val exts = def.extensions.sorted().joinToString(",") { "\"${esc(it)}\"" }
            val where =
                places.mapIndexed { i, root ->
                    val folder = matchedFolder(root, def)
                    "{\"root\":$i,\"label\":\"${esc(rootLabel(root))}\",\"folder\":\"${esc((folder ?: File(root, def.id)).path)}\"," +
                        "\"exists\":${folder != null},\"free\":${root.usableSpace}}"
                }.joinToString(",", "[", "]")
            "{\"id\":\"${esc(def.id)}\",\"name\":\"${esc(def.name)}\",\"extensions\":[$exts],\"places\":$where}"
        }
    }

    /** What an upload would do: where the file goes, or why it cannot be accepted. */
    private class Plan(val def: SystemDef, val name: String, val dest: File, val overwrite: Boolean, val error: Pair<Int, String>? = null)

    private fun refuse(code: Int, text: String) = Plan(defs.first(), "", File(""), false, code to text)

    @Suppress("ReturnCount")
    private fun plan(request: Request, create: Boolean): Plan {
        val def = defs.firstOrNull { it.id == request.query["system"] } ?: return refuse(404, "Unknown system")
        val name = cleanName(request.query["name"].orEmpty()) ?: return refuse(400, "That file name cannot be used")
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext !in def.extensions) {
            val other = defs.firstOrNull { ext in it.extensions }
            return refuse(
                415,
                if (other != null) "That looks like a ${other.name} file, not ${def.name}" else "${def.name} does not use .$ext files",
            )
        }
        val dir =
            folderFor(def, request.query["root"]?.toIntOrNull(), create)
                ?: return refuse(500, "No folder to put ${def.name} games in")
        val dest = File(dir, name)
        val overwrite = request.query["overwrite"] == "1"
        if (dest.exists() && !overwrite) return refuse(409, "$name is already there")
        return Plan(def, name, dest, overwrite)
    }

    /** The unfinished copy of a file: named from what is being sent, so the same file sent again carries on where it stopped. */
    private fun partFile(plan: Plan, total: Long): File {
        val key = MessageDigest.getInstance("SHA-1").digest("${plan.def.id}|${plan.name}|$total".toByteArray())
        return File(plan.dest.parentFile, ".yggdrasil-" + key.take(KEY_BYTES).joinToString("") { "%02x".format(it) } + ".part")
    }

    /** Answers before any bytes are sent, so the page can warn without uploading a whole game first, and says how much is already here. */
    private fun check(request: Request, out: OutputStream) {
        val plan = plan(request, create = false)
        plan.error?.let { return reply(out, it.first, "text/plain", it.second) }
        val size = request.query["size"]?.toLongOrNull() ?: 0L
        val part = if (size > 0) partFile(plan, size) else null
        val have = part?.takeIf { it.isFile && it.length() < size }?.length() ?: 0L
        reply(out, 200, "application/json", "{\"ok\":true,\"resume\":$have}")
    }

    @Suppress("ReturnCount", "LongMethod")
    private fun upload(request: Request, input: InputStream, out: OutputStream) {
        val length = request.headers["content-length"]?.toLongOrNull() ?: return reply(out, 411, "text/plain", "Length required")
        val offset = request.headers["x-offset"]?.toLongOrNull() ?: 0L
        val total = request.headers["x-total"]?.toLongOrNull() ?: (offset + length)
        val plan = plan(request, create = true)
        val error =
            plan.error
                ?: if (offset < 0 || offset + length != total) (400 to "The sizes do not add up") else tooBig(plan, length)
        if (error != null) {
            drain(input, minOf(length, DRAIN_LIMIT))
            return reply(out, error.first, "text/plain", error.second)
        }
        val part = partFile(plan, total)
        if (!sending.add(part.path)) return reply(out, 409, "text/plain", "That file is already being sent")
        try {
            if (offset == 0L) part.delete()
            if (part.length() != offset) {
                drain(input, minOf(length, DRAIN_LIMIT))
                return reply(out, 416, "text/plain", "The unfinished file changed. Send it again from the start.")
            }
            receive(plan, part, input, out, offset, length, total)
        } finally {
            sending.remove(part.path)
        }
    }

    private fun receive(plan: Plan, part: File, input: InputStream, out: OutputStream, offset: Long, length: Long, total: Long) {
        val id = ids.getAndIncrement()
        onEvent(TransferEvent.Started(id, plan.name, plan.def.name, total))
        if (offset > 0) onEvent(TransferEvent.Progress(id, offset))
        val problem = copyBody(input, part, offset, length, id)
        if (problem == null) {
            if (plan.overwrite) plan.dest.delete()
            if (part.renameTo(plan.dest)) {
                onEvent(TransferEvent.Done(id, plan.dest))
                return reply(out, 200, "application/json", "{\"ok\":true}")
            }
            part.delete()
            onEvent(TransferEvent.Failed(id, "Could not save the file"))
            reply(out, 500, "text/plain", "Could not save the file")
        } else {
            // Keep what arrived: sending the same file again carries on from here.
            if (part.length() == 0L) part.delete()
            onEvent(TransferEvent.Failed(id, "$problem. Send it again to carry on."))
            runCatching { reply(out, 500, "text/plain", problem) }
        }
    }

    private fun tooBig(plan: Plan, length: Long): Pair<Int, String>? =
        when {
            length <= 0 -> 400 to "Empty file"
            (plan.dest.parentFile?.usableSpace ?: 0L) < length + SPACE_MARGIN -> 507 to "Not enough free space"
            else -> null
        }

    private fun drain(input: InputStream, bytes: Long) {
        val buffer = ByteArray(BUFFER)
        var left = bytes
        while (left > 0) {
            val n = runCatching { input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt()) }.getOrDefault(-1)
            if (n < 0) return
            left -= n
        }
    }

    /** Copies exactly [length] bytes onto [part], which holds [offset] already. Returns null when all arrived, or why it stopped. */
    private fun copyBody(input: InputStream, part: File, offset: Long, length: Long, id: Long): String? =
        try {
            FileOutputStream(part, offset > 0).buffered(BUFFER).use { pump(input, it, offset, length, id) }
        } catch (e: IOException) {
            e.message ?: "The connection dropped"
        }

    private fun pump(input: InputStream, file: OutputStream, offset: Long, length: Long, id: Long): String? {
        val buffer = ByteArray(BUFFER)
        var left = length
        var sinceReport = 0L
        while (left > 0) {
            val n = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
            if (n < 0) return "The connection dropped"
            file.write(buffer, 0, n)
            left -= n
            sinceReport += n
            if (sinceReport >= REPORT_EVERY) {
                onEvent(TransferEvent.Progress(id, offset + length - left))
                sinceReport = 0
            }
        }
        return null
    }

    /** The system's folder inside [root], found by name the same way the scanner finds it. */
    private fun matchedFolder(root: File, def: SystemDef): File? =
        root.listFiles { f -> f.isDirectory && !f.name.startsWith(".") }.orEmpty().firstOrNull { scanner.match(it.name)?.id == def.id }

    /**
     * The folder for a system: in the ROM root numbered [rootIndex] when one is asked for, otherwise in the first root that
     * already has one. A system with no folder gets one named after its id when [create] is set.
     */
    private fun folderFor(def: SystemDef, rootIndex: Int?, create: Boolean): File? {
        val all = roots().filter { it.isDirectory }
        val root =
            if (rootIndex != null) {
                all.getOrNull(
                    rootIndex,
                )
            } else {
                all.firstOrNull { matchedFolder(it, def) != null } ?: all.firstOrNull()
            }
        val found = root?.let { matchedFolder(it, def) }
        val folder = found ?: root?.let { File(it, def.id) }
        if (found == null && create) folder?.mkdirs()
        return folder?.takeIf { found != null || !create || it.isDirectory }
    }

    /** Removes unfinished files nobody carried on with for a few days. */
    private fun sweepOldParts() {
        val limit = System.currentTimeMillis() - STALE_MS
        roots().filter { it.isDirectory }.forEach { root ->
            root.walkTopDown().maxDepth(SWEEP_DEPTH).filter { it.isFile && it.name.startsWith(".yggdrasil-") && it.name.endsWith(".part") }
                .filter { it.lastModified() < limit }.forEach { it.delete() }
        }
    }

    @Suppress("ReturnCount")
    private fun readRequest(input: InputStream): Request? {
        val first = readLine(input) ?: return null
        val parts = first.split(' ')
        if (parts.size < REQUEST_PARTS) return null
        val target = parts[1]
        val path = target.substringBefore('?')
        val query =
            target.substringAfter('?', "").split('&').filter { it.isNotEmpty() }.associate {
                val key = it.substringBefore('=')
                key to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8")
            }
        val headers = mutableMapOf<String, String>()
        repeat(MAX_HEADERS) {
            val line = readLine(input) ?: return null
            if (line.isEmpty()) return Request(parts[0], path, query, headers)
            headers[line.substringBefore(':').trim().lowercase()] = line.substringAfter(':', "").trim()
        }
        return null
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (sb.length < MAX_LINE) {
            val c = input.read()
            if (c < 0) return null
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(c.toChar())
        }
        return null
    }

    private fun reply(out: OutputStream, code: Int, type: String, body: String) {
        val bytes = body.toByteArray()
        val head =
            "HTTP/1.1 $code ${STATUS[code] ?: "OK"}\r\nContent-Type: $type\r\nContent-Length: ${bytes.size}\r\n" +
                "Cache-Control: no-store\r\nConnection: close\r\n\r\n"
        out.write(head.toByteArray())
        out.write(bytes)
        out.flush()
    }

    companion object {
        const val DEFAULT_PORT = 8080
        private const val BUFFER = 256 * 1024
        private const val KEY_BYTES = 8
        private const val SWEEP_DEPTH = 3
        private const val STALE_MS = 3L * 24 * 60 * 60 * 1000
        private const val DRAIN_LIMIT = 4L * 1024 * 1024
        private const val REPORT_EVERY = 1024L * 1024
        private const val SPACE_MARGIN = 64L * 1024 * 1024
        private const val READ_TIMEOUT_MS = 60_000
        private const val MAX_FAILURES = 5
        private const val LOCK_MS = 60_000L
        private const val MAX_HEADERS = 64
        private const val MAX_LINE = 16 * 1024
        private const val REQUEST_PARTS = 2
        private const val MAX_NAME = 200
        private val STATUS =
            mapOf(
                200 to "OK", 400 to "Bad Request", 401 to "Unauthorized", 404 to "Not Found", 409 to "Conflict",
                411 to "Length Required", 416 to "Range Not Satisfiable", 415 to "Unsupported Media Type", 429 to "Too Many Requests",
                500 to "Internal Server Error", 507 to "Insufficient Storage",
            )

        /** A file name with any folder part and odd characters removed, or null if nothing usable is left. */
        fun cleanName(raw: String): String? {
            val base = raw.substringAfterLast('/').substringAfterLast('\\').filter { it.code >= ' '.code }
            val safe = base.replace(Regex("""[<>:"|?*]"""), "_").trim()
            return safe.takeIf { it.isNotEmpty() && !it.startsWith(".") && it.length <= MAX_NAME }
        }

        /** "Internal storage" for the shared storage root, "SD card" for any other volume, else the folder name. */
        fun rootLabel(root: File): String {
            val path = root.path.replace('\\', '/')
            return when {
                path.startsWith("/storage/emulated") || path.startsWith("/sdcard") -> "Internal storage"
                path.startsWith("/storage/") -> "SD card"
                else -> root.name
            }
        }

        private fun esc(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")
    }
}
