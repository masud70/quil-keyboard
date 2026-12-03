package com.masud.keyboard.data

import android.content.Context
import com.masud.keyboard.BuildConfig
import com.masud.keyboard.core.pack.PackEntry
import com.masud.keyboard.core.pack.PackException
import com.masud.keyboard.core.pack.PackIndexLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlin.coroutines.coroutineContext

/**
 * Downloads language packs (FR-12). This is the app's only network use (NFR-12), and it runs only
 * in the settings app, when the user asks: one request for the list of packs, one for each pack
 * they choose. Requests carry no cookies, no account and nothing typed; the User-Agent names only
 * the app and its version.
 */
object PackDownloads {
    /** Where the pack list lives; empty when this build has no download source. */
    val indexUrl: String get() = BuildConfig.PACK_INDEX_URL

    val isConfigured: Boolean get() = indexUrl.isNotBlank()

    /** The host shown to the user before anything is fetched. */
    val host: String get() = runCatching { URI(indexUrl).host }.getOrNull().orEmpty()

    private const val MAX_INDEX_BYTES = 1L * 1024 * 1024
    private const val USER_AGENT = "QuilKeyboard/${BuildConfig.VERSION_NAME}"

    /** Debug builds may use a test server on this computer (`adb reverse`); release builds never. */
    private fun allowInsecure(uri: URI): Boolean = BuildConfig.DEBUG && uri.host in setOf("127.0.0.1", "localhost")

    suspend fun fetchIndex(): PackIndexLoader.Result = withContext(Dispatchers.IO) {
        if (!isConfigured) throw PackException("Downloads are not set up in this build")
        val bytes = get(indexUrl, MAX_INDEX_BYTES) { input, _ -> input.readBytes() }
        PackIndexLoader.load(bytes.decodeToString(), indexUrl, ::allowInsecure)
    }

    /**
     * Downloads and installs [entry], reporting progress from 0 to 1. Leaves nothing behind if it
     * fails or is cancelled.
     */
    suspend fun install(context: Context, entry: PackEntry, onProgress: (Float) -> Unit): Unit = withContext(Dispatchers.IO) {
        val archive = File(context.cacheDir, "pack-${entry.id}-${System.nanoTime()}.zip")
        try {
            get(entry.url, entry.size) { input, _ ->
                archive.outputStream().use { out ->
                    val buffer = ByteArray(32 * 1024)
                    var done = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        done += n
                        onProgress((done.toFloat() / entry.size).coerceAtMost(1f))
                    }
                }
            }
            LanguagePacks.installer(context).install(entry, archive)
        } finally {
            archive.delete()
        }
        LanguagePacks.invalidate()
    }

    /** Removes a downloaded pack's files. Turn the language off in settings first. */
    suspend fun remove(context: Context, id: String) = withContext(Dispatchers.IO) {
        LanguagePacks.installer(context).uninstall(id)
        LanguagePacks.invalidate()
    }

    /** Deletes leftovers of an interrupted install; cheap, so it runs whenever the screen opens. */
    suspend fun cleanUp(context: Context) = withContext(Dispatchers.IO) {
        LanguagePacks.installer(context).cleanUp()
        context.cacheDir.listFiles { f -> f.name.startsWith("pack-") }?.forEach { it.delete() }
    }

    /** GETs [url], refusing more than [maxBytes], and hands the body to [read]. */
    private suspend fun <T> get(url: String, maxBytes: Long, read: suspend (InputStream, Long) -> T): T {
        val uri = URI(url)
        if (!PackIndexLoader.isAllowed(uri, ::allowInsecure)) throw PackException("Only https downloads are allowed: $url")
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = true
            connection.useCaches = false
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Accept-Encoding", "identity")
            val code = try {
                connection.responseCode
            } catch (e: IOException) {
                throw PackException("Could not connect to ${uri.host}. Check your internet connection.", e)
            }
            // Redirects (GitHub sends release files to another host) must stay on https too.
            if (!PackIndexLoader.isAllowed(connection.url.toURI(), ::allowInsecure)) throw PackException("The download was redirected to an insecure address")
            if (code != HttpURLConnection.HTTP_OK) throw PackException("${uri.host} answered $code")
            val length = connection.contentLengthLong
            if (length > maxBytes) throw PackException("The download is larger than expected")
            return connection.inputStream.use { raw -> read(LimitedInputStream(raw, maxBytes), length) }
        } catch (e: IOException) {
            throw PackException("The download failed: ${e.message}", e)
        } finally {
            connection.disconnect()
        }
    }

    /** Fails instead of reading past [limit] bytes, whatever the server claims. */
    private class LimitedInputStream(private val input: InputStream, private val limit: Long) : InputStream() {
        private var count = 0L
        override fun read(): Int = input.read().also { if (it >= 0) check(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = input.read(b, off, len).also { if (it > 0) check(it) }
        private fun check(n: Int) {
            count += n
            if (count > limit) throw IOException("more data than expected")
        }

        override fun close() = input.close()
    }
}
