package dev.yggdrasil.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.model.InstallStage
import dev.yggdrasil.core.model.SetupInstall
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * RetroArch's `cores` folder, reached through the documents access RetroArch offers. The owner grants it once with the folder picker;
 * after that Yggdrasil can tell which cores are installed and download missing ones from libretro's build server into it.
 */
@Singleton
@Suppress("TooManyFunctions")
class RetroCores
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val scope: CoroutineScope,
    ) {
        private val prefs = context.getSharedPreferences("retro_cores", Context.MODE_PRIVATE)
        private val resolver = context.contentResolver
        private val grantedMutable = MutableStateFlow(false)
        private val filesMutable = MutableStateFlow<Set<String>>(emptySet())
        private val jobsMutable = MutableStateFlow<Map<String, SetupInstall>>(emptyMap())

        /** True once the owner has allowed access to RetroArch's cores folder and the permission still holds. */
        val granted: StateFlow<Boolean> = grantedMutable.asStateFlow()

        /** File names in the cores folder, like `handy_libretro_android.so`. Empty until access is granted. */
        val files: StateFlow<Set<String>> = filesMutable.asStateFlow()

        /** Core downloads, keyed by core file name. */
        val jobs: StateFlow<Map<String, SetupInstall>> = jobsMutable.asStateFlow()

        init {
            refresh()
        }

        /** Where the folder picker should open: RetroArch's cores folder. */
        fun pickerStart(): Uri = DocumentsContract.buildDocumentUri(AUTHORITY, CORES_ID)

        /** Keeps access to the folder the owner picked. Returns a message for the owner when it was not the cores folder, else null. */
        fun grant(tree: Uri): String? {
            val id = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull()
            if (tree.authority != AUTHORITY || id == null || !id.endsWith("/cores")) {
                return "Pick the cores folder inside RetroArch"
            }
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { resolver.takePersistableUriPermission(tree, flags) }.onFailure { return "Android refused access to that folder" }
            prefs.edit().putString(TREE, tree.toString()).apply()
            refresh()
            return null
        }

        /** Reads the access state and the folder's file names again. */
        fun refresh() {
            scope.launch(Dispatchers.IO) {
                val tree = tree()
                grantedMutable.value = tree != null
                filesMutable.value = tree?.let { runCatching { list(it) }.getOrDefault(emptySet()) }.orEmpty()
            }
        }

        /** Downloads [file] (for example `handy_libretro_android.so`) from libretro's build server into the cores folder. */
        fun install(file: String) {
            val tree = tree() ?: return
            if (jobsMutable.value[file]?.stage in ACTIVE) return
            scope.launch(Dispatchers.IO) {
                report(file, InstallStage.Downloading, 0f, "Downloading")
                val result =
                    runCatching {
                        val bytes = download(file) { report(file, InstallStage.Downloading, it, "Downloading") }
                        report(file, InstallStage.Installing, 1f, "Adding to RetroArch")
                        write(tree, file, bytes)
                    }
                val failure = result.exceptionOrNull()
                if (failure == null) {
                    report(
                        file,
                        InstallStage.Done,
                        1f,
                        "Installed",
                    )
                } else {
                    report(file, InstallStage.Failed, 0f, failure.message ?: "Failed")
                }
                refresh()
            }
        }

        private fun report(file: String, stage: InstallStage, progress: Float, detail: String) {
            jobsMutable.update { it + (file to SetupInstall(file, file, stage, progress, detail)) }
        }

        private fun tree(): Uri? {
            val saved = prefs.getString(TREE, null)?.let(Uri::parse) ?: return null
            return saved.takeIf {
                    uri ->
                resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission && it.isWritePermission }
            }
        }

        private fun download(file: String, onProgress: (Float) -> Unit): ByteArray {
            val connection = URL("$BASE/$file.zip").openConnection() as HttpURLConnection
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            try {
                check(connection.responseCode == HttpURLConnection.HTTP_OK) { "libretro has no $file (HTTP ${connection.responseCode})" }
                val raw = connection.inputStream.use { readAll(it, connection.contentLength, file, onProgress) }
                check(raw.isNotEmpty()) { "Empty download" }
                return unzip(raw, file)
            } finally {
                connection.disconnect()
            }
        }

        private fun readAll(input: java.io.InputStream, total: Int, file: String, onProgress: (Float) -> Unit): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(BUFFER)
            var n = input.read(buffer)
            while (n >= 0) {
                out.write(buffer, 0, n)
                check(out.size() <= MAX_BYTES) { "$file is larger than expected" }
                if (total > 0) onProgress(out.size().toFloat() / total)
                n = input.read(buffer)
            }
            return out.toByteArray()
        }

        private fun unzip(zip: ByteArray, file: String): ByteArray =
            ZipInputStream(zip.inputStream()).use { stream ->
                generateSequence { stream.nextEntry }.firstOrNull { it.name == file }
                    ?: error("$file was not in the download")
                stream.readBytes()
            }

        private fun write(tree: Uri, file: String, bytes: ByteArray) {
            val root = DocumentsContract.getTreeDocumentId(tree)
            val dir = DocumentsContract.buildDocumentUriUsingTree(tree, root)
            val made =
                DocumentsContract.createDocument(resolver, dir, "application/octet-stream", file)
                    ?: error("RetroArch refused the file")
            val out = resolver.openOutputStream(made, "wt") ?: error("Could not write to RetroArch")
            out.use { it.write(bytes) }
        }

        private fun list(tree: Uri): Set<String> {
            val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val names = mutableSetOf<String>()
            resolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
                while (it.moveToNext()) names += it.getString(0)
            }
            return names
        }

        companion object {
            /** RetroArch's package. */
            const val PACKAGE = "com.retroarch.aarch64"
            private const val AUTHORITY = "$PACKAGE.documents"
            private const val CORES_ID = "/data/user/0/$PACKAGE/cores"
            private const val TREE = "tree"
            private const val BASE = "https://buildbot.libretro.com/nightly/android/latest/arm64-v8a"
            private const val TIMEOUT_MS = 30_000
            private const val BUFFER = 64 * 1024
            private const val MAX_BYTES = 200 * 1024 * 1024
            private val ACTIVE = setOf(InstallStage.Waiting, InstallStage.Downloading, InstallStage.Installing)
        }
    }
