package nl.giejay.android.tv.immich.update

import android.content.Context
import arrow.core.Either
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import nl.giejay.android.tv.immich.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.Instant
import java.time.format.DateTimeParseException
import javax.inject.Inject

private const val LATEST_RELEASE_URL =
    "https://api.github.com/repos/spartan-dou/Immich-Android-TV/releases/latest"
private const val DOWNLOAD_BUFFER_BYTES = 64 * 1024
private const val PERCENT = 100
private const val SHA256_PREFIX = "sha256:"

/** Folder of the app's cache shared with the system installer, see `res/xml/update_paths.xml`. */
private const val UPDATES_FOLDER = "updates"

/**
 * Updates from this fork's GitHub releases. Builds are told apart by release tag, not by version:
 * several releases can share one version. Android itself refuses an APK signed with another key.
 */
class GitHubUpdateRepository internal constructor(
    private val json: Json,
    private val folder: File,
    private val currentTag: String,
    private val latestReleaseUrl: String,
) : UpdateRepository {

    @Inject
    constructor(@ApplicationContext context: Context, json: Json) : this(
        json = json,
        folder = File(context.cacheDir, UPDATES_FOLDER),
        currentTag = BuildConfig.RELEASE_TAG,
        latestReleaseUrl = LATEST_RELEASE_URL,
    )

    // Not the app's API client: that one adds the Immich API key to every request
    private val client by lazy { OkHttpClient() }

    override suspend fun findUpdate(): Either<String, AppRelease?> {
        // Local builds aren't releases: there is nothing to compare them with
        if (currentTag.isBlank()) return Either.Right(null)
        return request("Could not check for updates", latestReleaseUrl) { body ->
            val latest = json.decodeFromString<GitHubRelease>(body.string())
            if (latest.tag == currentTag) {
                // Up to date: the APK this version was installed from is no longer needed
                folder.deleteRecursively()
                null
            } else {
                latest.toAppRelease()
            }
        }
    }

    override suspend fun download(release: AppRelease, onProgress: (percent: Int) -> Unit): Either<String, File> =
        withContext(Dispatchers.IO) {
            request("Could not download the update", release.apkUrl) { body ->
                folder.deleteRecursively()
                folder.mkdirs()
                val apk = File(folder, "${release.tag}.apk")
                val sha256 = body.copyTo(apk, release.apkSize) { percent ->
                    ensureActive()
                    onProgress(percent)
                }
                if (apk.length() != release.apkSize || (release.sha256 ?: sha256) != sha256) {
                    apk.delete()
                    throw IOException("Incomplete or corrupt download")
                }
                apk
            }
        }

    private suspend fun <T> request(failure: String, url: String, read: (ResponseBody) -> T): Either<String, T> =
        withContext(Dispatchers.IO) {
            try {
                client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    val body = response.body
                    if (response.isSuccessful && body != null) {
                        Either.Right(read(body))
                    } else {
                        Either.Left("$failure: HTTP ${response.code}")
                    }
                }
            } catch (e: IOException) {
                Timber.w(e, failure)
                Either.Left("$failure: ${e.message}")
            } catch (e: SerializationException) {
                Timber.w(e, failure)
                Either.Left("$failure: ${e.message}")
            }
        }
}

/** Null for a release without an APK: there would be nothing to install. */
private fun GitHubRelease.toAppRelease(): AppRelease? {
    val apk = assets.firstOrNull { it.name.endsWith(".apk") } ?: return null
    return AppRelease(
        tag = tag,
        name = name ?: tag,
        publishedAt = publishedAt?.let(::parseInstant),
        apkUrl = apk.url,
        apkSize = apk.size,
        sha256 = apk.digest?.takeIf { it.startsWith(SHA256_PREFIX) }?.removePrefix(SHA256_PREFIX),
    )
}

private fun parseInstant(value: String): Instant? = try {
    Instant.parse(value)
} catch (e: DateTimeParseException) {
    Timber.d(e, "Unexpected release date")
    null
}

/** Returns the SHA-256 of what was written. */
private fun ResponseBody.copyTo(file: File, expectedSize: Long, onProgress: (Int) -> Unit): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
    var written = 0L
    byteStream().use { input ->
        file.outputStream().use { output ->
            var count = input.read(buffer)
            while (count != -1) {
                output.write(buffer, 0, count)
                digest.update(buffer, 0, count)
                written += count
                onProgress((written * PERCENT / expectedSize.coerceAtLeast(1)).toInt().coerceAtMost(PERCENT))
                count = input.read(buffer)
            }
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
