package dev.yggdrasil.core.data.scrape

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class HttpReply(val code: Int, val body: String)

/** The one place that touches the network, so the clients can be tested with canned replies. */
fun interface HttpFetcher {
    fun get(url: String, headers: Map<String, String>): HttpReply

    /** Sends [body] as plain text. A fetcher that cannot post reports no answer. */
    fun post(url: String, headers: Map<String, String>, body: String): HttpReply = HttpReply(UrlConnectionFetcher.NO_REPLY, "")
}

class UrlConnectionFetcher : HttpFetcher, Downloader {
    override fun download(url: String, dest: java.io.File): Boolean =
        try {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.responseCode in OK_RANGE && copy(connection, dest)
        } catch (_: IOException) {
            false
        }

    private fun copy(connection: HttpURLConnection, dest: java.io.File): Boolean {
        connection.inputStream.use { input -> dest.outputStream().use { input.copyTo(it) } }
        return true
    }

    override fun get(url: String, headers: Map<String, String>): HttpReply =
        try {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            headers.forEach { (k, v) -> connection.setRequestProperty(k, v) }
            val code = connection.responseCode
            val stream = if (code in OK_RANGE) connection.inputStream else connection.errorStream
            HttpReply(code, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } catch (_: IOException) {
            // The failure text can quote the request address, which carries logins, so it is never kept.
            HttpReply(NO_REPLY, "")
        }

    override fun post(url: String, headers: Map<String, String>, body: String): HttpReply =
        try {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.requestMethod = "POST"
            connection.doOutput = true
            headers.forEach { (k, v) -> connection.setRequestProperty(k, v) }
            connection.outputStream.use { it.write(body.toByteArray()) }
            val code = connection.responseCode
            val stream = if (code in OK_RANGE) connection.inputStream else connection.errorStream
            HttpReply(code, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } catch (_: IOException) {
            // The failure text can quote the request address, which carries logins, so it is never kept.
            HttpReply(NO_REPLY, "")
        }

    companion object {
        /** Returned when there was no answer at all (offline, timeout). */
        const val NO_REPLY = -1
        private const val TIMEOUT_MS = 20_000
        private val OK_RANGE = 200..299
    }
}
