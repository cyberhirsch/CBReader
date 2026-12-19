/*
 *  This file is part of CBReader
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package app.seeneva.reader.update

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.content.edit
import app.seeneva.reader.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.tinylog.kotlin.Logger
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * A newer version of the app
 * @param version version name without a prefix, e.g. "0.3.0"
 * @param apkUrl where to download the APK
 */
data class AppUpdate(val version: String, val apkUrl: String)

/**
 * Looks for a newer app version in the releases of the GitHub repository,
 * downloads its APK and asks Android to install it.
 */
class UpdateChecker(context: Context) {
    private val context = context.applicationContext

    private val prefs = this.context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    /**
     * Should the app look for updates at start
     */
    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) = prefs.edit { putBoolean(KEY_ENABLED, value) }

    /**
     * Look for an update if it is enabled and the last check was more than a day ago
     * @return an update or null if there is no one or it wasn't checked
     */
    suspend fun checkIfDue(): AppUpdate? {
        val sinceLastCheck = System.currentTimeMillis() - prefs.getLong(KEY_LAST_CHECK, 0L)

        // A negative value means the device clock was moved back
        return if (enabled && (sinceLastCheck < 0 || sinceLastCheck >= CHECK_INTERVAL_MS)) {
            check()
        } else {
            null
        }
    }

    /**
     * Look for an update right now
     * @return an update or null if the installed version is the latest one or the check failed
     */
    suspend fun check(): AppUpdate? = withContext(Dispatchers.IO) {
        prefs.edit { putLong(KEY_LAST_CHECK, System.currentTimeMillis()) }

        runCatching {
            val release = JSONObject(readText(LATEST_RELEASE_URL))

            val version = release.getString("tag_name").removePrefix("v")

            if (!isNewer(version, BuildConfig.VERSION_NAME)) {
                return@runCatching null
            }

            val apkUrls = release.getJSONArray("assets").let { assets ->
                (0 until assets.length())
                    .map { assets.getJSONObject(it).getString("browser_download_url") }
                    // Never download from anywhere except the releases of the repository
                    .filter { it.startsWith(DOWNLOAD_URL_PREFIX) && it.endsWith(".apk") }
            }

            // An APK built for the device ABI is the best. Otherwise take an universal one
            val apkUrl = Build.SUPPORTED_ABIS
                .firstNotNullOfOrNull { abi -> apkUrls.firstOrNull { it.endsWith("-$abi.apk") } }
                ?: apkUrls.firstOrNull { url -> KNOWN_ABIS.none { url.endsWith("-$it.apk") } }

            apkUrl?.let { AppUpdate(version, it) }
        }.onFailure {
            Logger.error(it, "Can't check for an app update")
        }.getOrNull()
    }

    /**
     * Download the APK of the [update]
     * @return downloaded file
     */
    suspend fun download(update: AppUpdate): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, UPDATES_DIR).apply {
            // Remove previously downloaded updates
            deleteRecursively()
            mkdirs()
        }

        val apk = File(dir, "CBReader-${update.version}.apk")

        connect(update.apkUrl).let { connection ->
            try {
                connection.inputStream.use { input -> apk.outputStream().use { input.copyTo(it) } }
            } finally {
                connection.disconnect()
            }
        }

        apk
    }

    /**
     * Ask Android to install a downloaded [apk]. Android checks that it has the same signature as the app
     */
    fun install(apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}$AUTHORITY_SUFFIX", apk)

        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun readText(url: String): String =
        connect(url).let { connection ->
            try {
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }

    private fun connect(url: String): HttpURLConnection {
        require(url.startsWith("https://")) { "Only HTTPS is allowed" }

        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "CBReader")

            if (responseCode != HttpURLConnection.HTTP_OK) {
                disconnect()
                throw IllegalStateException("Unexpected response $responseCode from $url")
            }
        }
    }

    companion object {
        private const val REPOSITORY = "cyberhirsch/CBReader"

        private const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/$REPOSITORY/releases/latest"
        private const val DOWNLOAD_URL_PREFIX =
            "https://github.com/$REPOSITORY/releases/download/"

        private const val AUTHORITY_SUFFIX = ".update"
        private const val UPDATES_DIR = "updates"

        private const val PREF_NAME = "updates"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_LAST_CHECK = "last_check"

        private const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000
        private const val TIMEOUT_MS = 15_000

        private val KNOWN_ABIS = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

        /**
         * Compare versions like "0.3.0" and "0.2.1-gh". Everything after the numbers is ignored
         * @return true if [version] is newer than [installed]
         */
        internal fun isNewer(version: String, installed: String): Boolean {
            fun String.numbers() =
                takeWhile { it.isDigit() || it == '.' }.split('.').map { it.toIntOrNull() ?: 0 }

            val new = version.numbers()
            val old = installed.numbers()

            for (i in 0 until maxOf(new.size, old.size)) {
                val diff = new.getOrElse(i) { 0 } - old.getOrElse(i) { 0 }

                if (diff != 0) {
                    return diff > 0
                }
            }

            return false
        }
    }
}
