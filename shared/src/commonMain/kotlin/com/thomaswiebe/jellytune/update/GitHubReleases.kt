package com.thomaswiebe.jellytune.update

import com.thomaswiebe.jellytune.core.AppInfo
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Semantic version comparison for release tags such as "v1.4",
 * "v1.4-christmas" or "v1.5.2". Missing components count as zero, matching
 * the macOS MacSemanticVersion implementation.
 */
data class SemanticVersion(val components: List<Int>) : Comparable<SemanticVersion> {
    val displayString: String
        get() = components.joinToString(".")

    override fun compareTo(other: SemanticVersion): Int {
        val count = maxOf(components.size, other.components.size)
        for (index in 0 until count) {
            val left = components.getOrElse(index) { 0 }
            val right = other.components.getOrElse(index) { 0 }
            if (left != right) return left.compareTo(right)
        }
        return 0
    }

    companion object {
        fun parse(raw: String): SemanticVersion? {
            val numeric = raw
                .dropWhile { !it.isDigit() }
                .takeWhile { it.isDigit() || it == '.' }
            val parts = numeric.split('.').mapNotNull { it.toIntOrNull() }
            if (parts.isEmpty()) return null
            return SemanticVersion(parts)
        }
    }
}

data class ReleaseInfo(
    val tag: String,
    val version: SemanticVersion,
    val name: String,
    val notes: String,
    val releaseURL: String?,
    val apkName: String?,
    val apkURL: String?,
    val apkDigest: String?
) {
    val versionName: String
        get() = version.displayString
}

class ReleaseFeedException(message: String) : Exception(message)

/**
 * The public GitHub "latest release" feed for the app.
 *
 * The Beta has no release repository of its own yet, so it keeps reading the
 * Android app's feed. Only release notes and version metadata are used on
 * iOS; the APK asset fields are kept for parity with Android but never acted
 * on here.
 */
object GitHubReleases {
    const val REPO = "L3TY0UF4DE/meteora-music-android"
    const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/$REPO/releases/latest"
    const val RELEASES_URL = "https://github.com/$REPO/releases"

    private val json = Json { ignoreUnknownKeys = true }

    private val http = HttpClient {
        install(HttpTimeout) {
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 20_000
            requestTimeoutMillis = 25_000
        }
    }

    suspend fun fetchLatest(): ReleaseInfo {
        val (body, status) = try {
            val response = http.get(LATEST_RELEASE_URL) {
                header(HttpHeaders.Accept, "application/vnd.github+json")
                header(HttpHeaders.UserAgent, "MeteoraMusicBeta/${AppInfo.VERSION_NAME}")
            }
            response.bodyAsText() to response.status.value
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw ReleaseFeedException(
                "Couldn't reach GitHub. Check your connection and try again."
            )
        }

        when {
            status == 403 || status == 429 -> throw ReleaseFeedException(
                "GitHub's request limit was reached. Try again a little later."
            )
            status !in 200..299 -> throw ReleaseFeedException(
                "GitHub returned status $status."
            )
        }

        val release = try {
            json.decodeFromString<GitHubReleaseResponse>(body)
        } catch (e: Exception) {
            throw ReleaseFeedException("Couldn't read the GitHub release.")
        }

        val version = SemanticVersion.parse(release.tagName)
            ?: throw ReleaseFeedException("The latest release tag isn't a version number.")

        val apk = release.assets.firstOrNull {
            it.name.lowercase().endsWith(".apk") && it.browserDownloadURL.isNotBlank()
        }
        val digest = apk?.digest
            ?.lowercase()
            ?.removePrefix("sha256:")
            ?.takeIf { it.length == 64 && it.all { c -> c in "0123456789abcdef" } }

        return ReleaseInfo(
            tag = release.tagName,
            version = version,
            name = release.name ?: "Meteora Music ${version.displayString}",
            notes = release.body.orEmpty(),
            releaseURL = release.htmlURL,
            apkName = apk?.name,
            apkURL = apk?.browserDownloadURL,
            apkDigest = digest
        )
    }
}

@Serializable
private data class GitHubReleaseResponse(
    @SerialName("tag_name") val tagName: String = "",
    val name: String? = null,
    val body: String? = null,
    @SerialName("html_url") val htmlURL: String? = null,
    val assets: List<GitHubAssetResponse> = emptyList()
)

@Serializable
private data class GitHubAssetResponse(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadURL: String = "",
    val digest: String? = null
)
