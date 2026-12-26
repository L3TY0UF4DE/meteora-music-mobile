package com.thomaswiebe.jellytune.data

import com.thomaswiebe.jellytune.core.AppInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.encodeURLPathPart

sealed class JellyfinError(message: String) : Exception(message) {
    data object InvalidServerURL : JellyfinError("That server address doesn't look like a valid URL.")
    data object Unauthorized : JellyfinError("Wrong username or password.")
    data class Http(val status: Int) : JellyfinError("The server returned an error (HTTP $status).")
    data class Decode(val detail: String) : JellyfinError("Couldn't read the server response.")
    data class Network(val detail: String) : JellyfinError(detail)
}

class JellyfinClient(
    val baseURL: String,
    val token: String?,
    val deviceID: String
) {
    companion object {
        const val appName = "Meteora Music"
        val appVersion: String = AppInfo.VERSION_NAME

        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        private val sharedClient = HttpClient {
            install(HttpTimeout) {
                connectTimeoutMillis = 20_000
                socketTimeoutMillis = 60_000
                requestTimeoutMillis = 60_000
            }
        }

        private suspend fun send(
            method: HttpMethod,
            url: String,
            body: String? = null,
            authorization: String? = null
        ): Pair<String, Int> {
            try {
                val response = sharedClient.request(url) {
                    this.method = method
                    if (authorization != null) {
                        header(HttpHeaders.Authorization, authorization)
                    }
                    if (body != null) {
                        contentType(ContentType.Application.Json)
                        setBody(body)
                    }
                }
                return response.bodyAsText() to response.status.value
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                throw JellyfinError.Network(e.message ?: "Couldn't reach the server.")
            }
        }

        suspend fun authenticate(
            serverURL: String,
            username: String,
            password: String,
            deviceID: String
        ): JellyfinSession {
            val base = normalizeServerURL(serverURL)
                ?: throw JellyfinError.InvalidServerURL
            val client = JellyfinClient(base, token = null, deviceID = deviceID)

            val (data, status) = send(
                HttpMethod.Post,
                "$base/Users/AuthenticateByName",
                json.encodeToString(AuthPayload(username.trim(), password)),
                authorization = client.authorizationHeader
            )

            if (status == 401 || status == 400) throw JellyfinError.Unauthorized
            if (status !in 200..299) throw JellyfinError.Http(status)

            val auth: AuthResponse = try {
                json.decodeFromString(data)
            } catch (e: Exception) {
                throw JellyfinError.Decode(e.message ?: "auth")
            }

            var serverName = runCatching { Url(base).host }.getOrNull() ?: ""
            var serverVersion: String? = null
            runCatching { client.serverInfo() }.getOrNull()?.let {
                serverName = it.serverName ?: serverName
                serverVersion = it.version
            }

            return JellyfinSession(
                serverURL = base,
                accessToken = auth.accessToken,
                userID = auth.user.id,
                userName = auth.user.name,
                serverName = serverName,
                deviceID = deviceID,
                serverVersion = serverVersion
            )
        }

        fun normalizeServerURL(raw: String): String? {
            var address = raw.trim()
            if (address.isEmpty()) return null
            if (!address.startsWith("http://", ignoreCase = true) &&
                !address.startsWith("https://", ignoreCase = true)
            ) {
                address = "http://$address"
            }
            val scheme = address.substringBefore("://").lowercase()
            if (scheme != "http" && scheme != "https") return null
            val rest = address.substringAfter("://")
            if (rest.isEmpty() || rest.startsWith("/") || '?' in rest || '#' in rest) return null
            if (rest.substringBefore('/').isBlank()) return null

            val normalized = "$scheme://$rest".trimEnd('/')
            return runCatching {
                val url = Url(normalized)
                if (url.host.isBlank()) null else normalized
            }.getOrNull()
        }

        @Serializable
        private data class AuthPayload(
            @SerialName("Username") val username: String,
            @SerialName("Pw") val password: String
        )
    }


    val authorizationHeader: String
        get() {
            val fields = mutableListOf(
                "Client=\"$appName\"",
                "Device=\"iOS\"",
                "DeviceId=\"$deviceID\"",
                "Version=\"$appVersion\""
            )
            if (token != null) fields += "Token=\"$token\""
            return "MediaBrowser " + fields.joinToString(", ")
        }

    // MARK: - Endpoints

    suspend fun serverInfo(): PublicServerInfo =
        get("System/Info/Public")

    /** The user's libraries (Jellyfin "views"). Filter with [JellyfinLibrary.isMusic]. */
    suspend fun libraries(userID: String): List<JellyfinLibrary> =
        get<UserViewsResponse>("Users/$userID/Views").items

    suspend fun albums(userID: String, libraryID: String? = null): List<MediaItem> =
        allItems(userID, "MusicAlbum", "SortName", "ProductionYear,AlbumArtist", libraryID)

    suspend fun recentAlbums(
        userID: String,
        limit: Int = 12,
        libraryID: String? = null
    ): List<MediaItem> {
        val query = mutableListOf(
            "userId" to userID,
            "IncludeItemTypes" to "MusicAlbum",
            "Recursive" to "true",
            "SortBy" to "DateCreated,SortName",
            "SortOrder" to "Descending",
            "Fields" to "ProductionYear,AlbumArtist",
            "ImageTypeLimit" to "1",
            "EnableImageTypes" to "Primary",
            "Limit" to limit.toString()
        )
        if (!libraryID.isNullOrEmpty()) query += "ParentId" to libraryID
        val result: ItemQueryResult = get("Items", query)
        return result.items
    }

    suspend fun artists(userID: String, libraryID: String? = null): List<MediaItem> =
        allItems(userID, "MusicArtist", "SortName", null, libraryID)

    suspend fun songs(userID: String, libraryID: String? = null): List<MediaItem> =
        allItems(userID, "Audio", "SortName", "MediaSources,MediaStreams,AlbumArtist,ProductionYear", libraryID)

    suspend fun tracks(albumID: String, userID: String): List<MediaItem> {
        val result: ItemQueryResult = get(
            "Items",
            listOf(
                "userId" to userID,
                "ParentId" to albumID,
                "IncludeItemTypes" to "Audio",
                "SortBy" to "ParentIndexNumber,IndexNumber,SortName",
                "Fields" to "MediaSources,MediaStreams,RunTimeTicks,AlbumArtist,ProductionYear",
                "ImageTypeLimit" to "1",
                "EnableImageTypes" to "Primary",
                "Limit" to "500"
            )
        )
        return result.items
    }

    /** Jellyfin 10.10+ lyrics endpoint. 404/503 simply means no lyrics. */
    suspend fun lyrics(itemID: String): JellyfinLyricsResponse? {
        return try {
            get("Audio/$itemID/Lyrics")
        } catch (e: JellyfinError.Http) {
            if (e.status == 404 || e.status == 503) null else throw e
        }
    }

    suspend fun search(term: String, userID: String, libraryID: String? = null): SearchResults = coroutineScope {
        val artistsDeferred = async {
            searchItems(term, userID, "MusicArtist", null, 8, libraryID)
        }
        val albumsDeferred = async {
            searchItems(term, userID, "MusicAlbum", "ProductionYear,AlbumArtist", 12, libraryID)
        }
        val songsDeferred = async {
            searchItems(term, userID, "Audio", "MediaSources,MediaStreams,AlbumArtist,ProductionYear", 20, libraryID)
        }
        SearchResults(
            artists = artistsDeferred.await(),
            albums = albumsDeferred.await(),
            songs = songsDeferred.await()
        )
    }

    private suspend fun searchItems(
        term: String,
        userID: String,
        types: String,
        fields: String?,
        limit: Int,
        libraryID: String? = null
    ): List<MediaItem> {
        val query = mutableListOf(
            "userId" to userID,
            "IncludeItemTypes" to types,
            "Recursive" to "true",
            "SearchTerm" to term,
            "SortBy" to "SortName",
            "SortOrder" to "Ascending",
            "ImageTypeLimit" to "1",
            "EnableImageTypes" to "Primary",
            "Limit" to limit.toString()
        )
        if (fields != null) query += "Fields" to fields
        if (!libraryID.isNullOrEmpty()) query += "ParentId" to libraryID
        val result: ItemQueryResult = get("Items", query)
        return result.items
    }

    private suspend fun allItems(
        userID: String,
        types: String,
        sortBy: String,
        fields: String?,
        libraryID: String? = null
    ): List<MediaItem> {
        val pageSize = 500
        val items = mutableListOf<MediaItem>()
        while (true) {
            val query = mutableListOf(
                "userId" to userID,
                "IncludeItemTypes" to types,
                "Recursive" to "true",
                "SortBy" to sortBy,
                "SortOrder" to "Ascending",
                "ImageTypeLimit" to "1",
                "EnableImageTypes" to "Primary",
                "StartIndex" to items.size.toString(),
                "Limit" to pageSize.toString()
            )
            if (fields != null) query += "Fields" to fields
            if (!libraryID.isNullOrEmpty()) query += "ParentId" to libraryID
            val result: ItemQueryResult = get("Items", query)
            if (result.items.isEmpty()) break
            items += result.items
            val total = result.totalRecordCount
            if (total != null) {
                if (items.size >= total) break
            } else if (result.items.size < pageSize) {
                break
            }
        }
        return items
    }

    // MARK: - URL building

    fun imageURL(itemID: String, maxHeight: Int): String {
        val query = mutableListOf("maxHeight=$maxHeight", "quality=85")
        if (token != null) query += "api_key=${token.encodeURLParameter()}"
        return "$baseURL/Items/${itemID.encodeURLPathPart()}/Images/Primary?${query.joinToString("&")}"
    }

    /** Original file, no transcoding — reported stats describe what plays. */
    fun streamURL(item: MediaItem): String {
        var path = "Audio/${item.id.encodeURLPathPart()}/stream"
        item.streamContainer?.let { path += ".$it" }
        val query = mutableListOf("static=true")
        if (token != null) query += "api_key=${token.encodeURLParameter()}"
        return "$baseURL/$path?${query.joinToString("&")}"
    }

    // MARK: - Playback reporting

    suspend fun reportPlaybackStart(info: JellyfinPlaybackStartInfo) {
        post("Sessions/Playing", json.encodeToString(info))
    }

    suspend fun reportPlaybackProgress(info: JellyfinPlaybackProgressInfo) {
        post("Sessions/Playing/Progress", json.encodeToString(info))
    }

    suspend fun reportPlaybackStopped(info: JellyfinPlaybackStopInfo) {
        post("Sessions/Playing/Stopped", json.encodeToString(info))
    }

    // MARK: - Transport

    private suspend fun getRaw(path: String, query: List<Pair<String, String>> = emptyList()): String {
        val url = if (query.isEmpty()) "$baseURL/$path"
        else "$baseURL/$path?" + query.joinToString("&") { (k, v) ->
            "${k.encodeURLParameter()}=${v.encodeURLParameter()}"
        }
        return decode(send(HttpMethod.Get, url, authorization = authorizationHeader))
    }

    private suspend inline fun <reified T : Any> get(path: String, query: List<Pair<String, String>> = emptyList()): T {
        val data = getRaw(path, query)
        return try {
            json.decodeFromString(data)
        } catch (e: Exception) {
            throw JellyfinError.Decode(e.message ?: "decode")
        }
    }

    private suspend fun post(path: String, body: String) {
        val (_, status) = send(
            HttpMethod.Post,
            "$baseURL/$path",
            body,
            authorization = authorizationHeader
        )
        if (status !in 200..299) throw JellyfinError.Http(status)
    }

    private fun decode(pair: Pair<String, Int>): String {
        val (data, status) = pair
        if (status !in 200..299) throw JellyfinError.Http(status)
        return data
    }

}
