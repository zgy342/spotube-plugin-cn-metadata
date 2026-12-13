package me.dsh.cnmetadata.net

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.spotube.plugin_interfaces.host_apis.HttpClientAPI
import org.spotube.plugin_interfaces.host_apis.HttpMethod
import org.spotube.plugin_interfaces.plugin_apis.metadata.album.MetadataAlbum
import org.spotube.plugin_interfaces.plugin_apis.metadata.album.MetadataAlbumType
import org.spotube.plugin_interfaces.plugin_apis.metadata.artist.MetadataArtist
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.Thumbnail
import org.spotube.plugin_interfaces.plugin_apis.metadata.playlist.MetadataPlaylist
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrack
import org.spotube.plugin_interfaces.plugin_apis.metadata.user.MetadataUser
import kotlin.js.Date

/** A page of results plus the upstream total, so callers can build PaginationResult. */
data class Paged<T>(val items: List<T>, val total: Int)

/**
 * NetEase Cloud Music client using the plain (unencrypted) `/api/...` endpoints.
 *
 * Verified reachable anonymously with `User-Agent` + `Referer` + a light cookie
 * (`os=pc; appver=8.9.70; NMTID=...`). No weapi/eapi encryption needed for the
 * read-only P0 surface (search / track / album / artist / playlist).
 */
class NeClient(private val http: HttpClientAPI, private val session: NeSession) {

    companion object {
        private const val BASE = "https://music.163.com"
        private const val UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        private const val REFERER = "https://music.163.com/"
        private const val COOKIE = "os=pc; appver=8.9.70; NMTID=00OqX8p1Yb3c4d5e6f7g8h9i0j1k2l3m4"
    }

    private fun headers(): Map<String, String> = buildMap {
        put("User-Agent", UA)
        put("Referer", REFERER)
        put("Accept", "application/json, text/plain, */*")
        val login = session.cookieHeader
        put("Cookie", if (login.isNullOrBlank()) COOKIE else "$COOKIE; $login")
    }

    private suspend fun get(url: String): String? = try {
        val resp = http.request(HttpMethod.Get, url, headers(), null)
        if (resp.statusCode in 200..299) resp.body else null
    } catch (t: Throwable) {
        null
    }

    private fun enc(value: String): String = js("encodeURIComponent")(value) as String

    // ---------------------------------------------------------------- mapping

    private fun thumb(url: String?): List<Thumbnail> {
        if (url.isNullOrBlank()) return emptyList()
        val u = if (url.startsWith("http://")) "https://" + url.removePrefix("http://") else url
        return listOf(Thumbnail(u, 300, 300))
    }

    private fun fmtDate(ms: Long?): String? {
        if (ms == null || ms <= 0L) return null
        return runCatching { Date(ms.toDouble()).toISOString().substring(0, 10) }.getOrNull()
    }

    private fun albumTypeOf(type: String?): MetadataAlbumType = when (type?.trim()?.lowercase()) {
        "single", "ep" -> MetadataAlbumType.Single
        "合集", "collection", "compilation" -> MetadataAlbumType.Collection
        else -> MetadataAlbumType.Album
    }

    private fun artistBasic(o: JsonObject): MetadataArtist.Basic {
        val id = o.str("id") ?: ""
        return MetadataArtist.Basic(
            id = "ne:ar:$id",
            name = o.str("name") ?: "",
            thumbnails = thumb(o.str("picUrl") ?: o.str("img1v1Url")),
            externalUri = "https://music.163.com/#/artist?id=$id",
        )
    }

    private fun extractArtists(o: JsonObject): List<MetadataArtist.Basic> {
        val list = o.arr("artists")?.objects()?.map { artistBasic(it) }
        if (!list.isNullOrEmpty()) return list
        val single = o.obj("artist")
        if (single != null) return listOf(artistBasic(single))
        return emptyList()
    }

    private fun albumDetailedFromObj(o: JsonObject, fallback: List<MetadataArtist.Basic>): MetadataAlbum.Detailed {
        val id = o.str("id") ?: ""
        val artists = extractArtists(o).ifEmpty { fallback }
        val tags = o.str("tags")
        return MetadataAlbum.Detailed(
            releaseDate = fmtDate(o.lng("publishTime")),
            genres = if (tags.isNullOrBlank()) emptyList() else tags.split('/', ',', ';').map { it.trim() }.filter { it.isNotEmpty() },
            trackCount = o.int("size") ?: 0,
            id = "ne:al:$id",
            title = o.str("name") ?: "",
            description = o.str("description")?.takeIf { it.isNotBlank() } ?: o.str("briefDesc"),
            thumbnails = thumb(o.str("picUrl") ?: o.str("blurPicUrl")),
            albumType = albumTypeOf(o.str("type")),
            artists = artists,
            externalUri = "https://music.163.com/#/album?id=$id",
        )
    }

    private fun albumBasicFromObj(o: JsonObject): MetadataAlbum.Basic {
        val id = o.str("id") ?: ""
        return MetadataAlbum.Basic(
            id = "ne:al:$id",
            title = o.str("name") ?: "",
            description = o.str("description")?.takeIf { it.isNotBlank() } ?: o.str("briefDesc"),
            thumbnails = thumb(o.str("picUrl") ?: o.str("blurPicUrl")),
            albumType = albumTypeOf(o.str("type")),
            artists = extractArtists(o),
            externalUri = "https://music.163.com/#/album?id=$id",
        )
    }

    private fun songToTrack(o: JsonObject): MetadataTrack {
        val id = o.str("id") ?: ""
        val artists = (o.arr("ar") ?: o.arr("artists"))?.objects()?.map { artistBasic(it) } ?: emptyList()
        val albumObj = o.obj("al") ?: o.obj("album")
        val album = albumObj?.let { albumDetailedFromObj(it, artists) }
        val duration = o.lng("dt") ?: o.lng("duration") ?: 0L
        return MetadataTrack(
            id = "ne:t:$id",
            title = o.str("name") ?: "",
            durationMs = duration,
            trackNumber = o.int("no"),
            discNumber = o.int("disc") ?: o.int("cd"),
            artists = artists,
            album = album,
            thumbnails = album?.thumbnails?.ifEmpty { null },
            explicit = null,
            popularity = (o.dbl("pop") ?: o.dbl("popularity"))?.toInt(),
            isrcCode = null,
            externalUri = "https://music.163.com/#/song?id=$id",
        )
    }

    private fun playlistFromObj(o: JsonObject): MetadataPlaylist {
        val id = o.str("id") ?: ""
        val creator = o.obj("creator")
        val owner = creator?.let {
            MetadataUser(
                id = "ne:u:" + (it.str("userId") ?: ""),
                username = it.str("nickname") ?: "",
                displayName = it.str("nickname"),
                thumbnails = thumb(it.str("avatarUrl")),
                externalUri = null,
            )
        }
        return MetadataPlaylist(
            id = "ne:pl:$id",
            title = o.str("name") ?: "",
            description = o.str("description")?.takeIf { it.isNotBlank() },
            thumbnails = thumb(o.str("coverImgUrl")),
            trackCount = o.int("trackCount") ?: 0,
            externalUri = "https://music.163.com/#/playlist?id=$id",
            owner = owner,
        )
    }

    // ---------------------------------------------------------------- tracks

    private suspend fun fetchSongDetails(rawIds: List<String>): List<MetadataTrack> {
        if (rawIds.isEmpty()) return emptyList()
        val idsParam = rawIds.joinToString(",")
        val songs = parseObj(get("$BASE/api/song/detail?ids=%5B$idsParam%5D"))?.arr("songs")?.objects() ?: return emptyList()
        return songs.map { songToTrack(it) }
    }

    suspend fun getTrack(id: String): MetadataTrack? {
        val raw = id.removePrefix("ne:t:")
        return fetchSongDetails(listOf(raw)).firstOrNull()
    }

    // ---------------------------------------------------------------- search

    suspend fun searchSongs(query: String, limit: Int, offset: Int): Paged<MetadataTrack> {
        val result = parseObj(get("$BASE/api/search/get/web?s=${enc(query)}&type=1&limit=$limit&offset=$offset"))?.obj("result")
        val objs = result?.arr("songs")?.objects() ?: emptyList()
        val total = result?.int("songCount") ?: objs.size
        val ids = objs.mapNotNull { it.str("id") }
        val detailed = fetchSongDetails(ids)
        val items = if (detailed.isNotEmpty()) detailed else objs.map { songToTrack(it) }
        return Paged(items, total)
    }

    suspend fun searchAlbums(query: String, limit: Int, offset: Int): Paged<MetadataAlbum.Basic> {
        val result = parseObj(get("$BASE/api/search/get/web?s=${enc(query)}&type=10&limit=$limit&offset=$offset"))?.obj("result")
        val objs = result?.arr("albums")?.objects() ?: emptyList()
        val total = result?.int("albumCount") ?: objs.size
        return Paged(objs.map { albumBasicFromObj(it) }, total)
    }

    suspend fun searchArtists(query: String, limit: Int, offset: Int): Paged<MetadataArtist.Basic> {
        val result = parseObj(get("$BASE/api/search/get/web?s=${enc(query)}&type=100&limit=$limit&offset=$offset"))?.obj("result")
        val objs = result?.arr("artists")?.objects() ?: emptyList()
        val total = result?.int("artistCount") ?: objs.size
        return Paged(objs.map { artistBasic(it) }, total)
    }

    suspend fun searchPlaylists(query: String, limit: Int, offset: Int): Paged<MetadataPlaylist> {
        val result = parseObj(get("$BASE/api/search/get/web?s=${enc(query)}&type=1000&limit=$limit&offset=$offset"))?.obj("result")
        val objs = result?.arr("playlists")?.objects() ?: emptyList()
        val total = result?.int("playlistCount") ?: objs.size
        return Paged(objs.map { playlistFromObj(it) }, total)
    }

    // ---------------------------------------------------------------- album

    suspend fun getAlbum(id: String): MetadataAlbum.Detailed? {
        val raw = id.removePrefix("ne:al:")
        val albumObj = parseObj(get("$BASE/api/album/$raw"))?.obj("album")
        if (albumObj != null) {
            val songs = albumObj.arr("songs")?.objects() ?: emptyList()
            var detailed = albumDetailedFromObj(albumObj, emptyList())
            if (detailed.trackCount == 0 && songs.isNotEmpty()) detailed = detailed.copy(trackCount = songs.size)
            return detailed
        }
        // Fallback to /api/v1/album which is more stable on some networks.
        val songs = parseObj(get("$BASE/api/v1/album/$raw"))?.arr("songs")?.objects() ?: return null
        val first = songs.firstOrNull() ?: return null
        val al = first.obj("al") ?: return null
        val artists = first.arr("ar")?.objects()?.map { artistBasic(it) } ?: emptyList()
        return MetadataAlbum.Detailed(
            releaseDate = fmtDate(first.lng("publishTime")),
            genres = emptyList(),
            trackCount = songs.size,
            id = "ne:al:$raw",
            title = al.str("name") ?: "",
            description = null,
            thumbnails = thumb(al.str("picUrl")),
            albumType = MetadataAlbumType.Album,
            artists = artists,
            externalUri = "https://music.163.com/#/album?id=$raw",
        )
    }

    suspend fun getAlbumTracks(id: String): List<MetadataTrack> {
        val raw = id.removePrefix("ne:al:")
        val songs = parseObj(get("$BASE/api/album/$raw"))?.obj("album")?.arr("songs")?.objects()
        if (!songs.isNullOrEmpty()) return songs.map { songToTrack(it) }
        val v1 = parseObj(get("$BASE/api/v1/album/$raw"))?.arr("songs")?.objects() ?: return emptyList()
        return v1.map { songToTrack(it) }
    }

    // ---------------------------------------------------------------- artist

    suspend fun getArtist(id: String): MetadataArtist.Detailed? {
        val raw = id.removePrefix("ne:ar:")
        val o = parseObj(get("$BASE/api/artist/$raw"))?.obj("artist") ?: return null
        return MetadataArtist.Detailed(
            genres = emptyList(),
            biography = o.str("briefDesc")?.takeIf { it.isNotBlank() },
            followersCount = null,
            id = "ne:ar:$raw",
            name = o.str("name") ?: "",
            thumbnails = thumb(o.str("picUrl") ?: o.str("img1v1Url")),
            externalUri = "https://music.163.com/#/artist?id=$raw",
        )
    }

    suspend fun getArtistTop(id: String, limit: Int): List<MetadataTrack> {
        val raw = id.removePrefix("ne:ar:")
        val songs = parseObj(get("$BASE/api/artist/top/song?id=$raw"))?.arr("songs")?.objects() ?: return emptyList()
        return songs.take(limit).map { songToTrack(it) }
    }

    suspend fun getArtistAlbums(id: String, limit: Int, offset: Int): Paged<MetadataAlbum.Detailed> {
        val raw = id.removePrefix("ne:ar:")
        val root = parseObj(get("$BASE/api/artist/albums/$raw?limit=$limit&offset=$offset"))
        val objs = root?.arr("hotAlbums")?.objects() ?: emptyList()
        val more = root?.str("more") == "true"
        val items = objs.map { albumDetailedFromObj(it, emptyList()) }
        val total = if (more) offset + items.size + 1 else offset + items.size
        return Paged(items, total)
    }

    // ---------------------------------------------------------------- playlist

    private suspend fun playlistObj(raw: String): JsonObject? =
        parseObj(get("$BASE/api/v6/playlist/detail?id=$raw&n=1000"))?.obj("playlist")

    suspend fun getPlaylist(id: String): MetadataPlaylist? {
        val pl = playlistObj(id.removePrefix("ne:pl:")) ?: return null
        return playlistFromObj(pl)
    }

    suspend fun getPlaylistTracks(id: String): List<MetadataTrack> {
        val pl = playlistObj(id.removePrefix("ne:pl:")) ?: return emptyList()
        val tracks = pl.arr("tracks")?.objects() ?: emptyList()
        if (tracks.isNotEmpty()) return tracks.map { songToTrack(it) }
        val ids = pl.arr("trackIds")?.objects()?.mapNotNull { it.str("id") } ?: emptyList()
        return fetchSongDetails(ids.take(1000))
    }

    suspend fun featuredPlaylists(limit: Int): List<MetadataPlaylist> {
        val arr = parseObj(get("$BASE/api/personalized/playlist?limit=$limit&total=true&n=1000"))?.arr("result")
            ?: return emptyList()
        return arr.objects().map { o ->
            val id = o.str("id") ?: ""
            MetadataPlaylist(
                id = "ne:pl:$id",
                title = o.str("name") ?: "",
                description = null,
                thumbnails = thumb(o.str("picUrl") ?: o.str("coverImgUrl")),
                trackCount = o.int("trackCount") ?: o.int("songCount") ?: 0,
                externalUri = "https://music.163.com/#/playlist?id=$id",
                owner = null,
            )
        }
    }

    // ---------------------------------------------------------------- account / my playlists

    /** The signed-in account id, from /api/nuser/account/get (works with the login cookie). */
    suspend fun getUid(): String? {
        val o = parseObj(get("$BASE/api/nuser/account/get")) ?: return null
        val fromAccount = o.obj("account")?.str("id")
        if (!fromAccount.isNullOrBlank()) return fromAccount
        return o.obj("profile")?.str("userId")
    }

    /** Cached uid, fetching and caching it the first time it's needed. */
    suspend fun uid(): String? {
        session.uid?.let { if (it.isNotBlank()) return it }
        val fetched = getUid() ?: return null
        session.setUid(fetched)
        return fetched
    }

    suspend fun getUserPlaylists(uid: String, limit: Int, offset: Int): Paged<MetadataPlaylist> {
        val root = parseObj(get("$BASE/api/user/playlist?uid=$uid&limit=$limit&offset=$offset"))
        val objs = root?.arr("playlist")?.objects() ?: emptyList()
        val more = root?.str("more") == "true"
        val total = if (more) offset + objs.size + 1 else offset + objs.size
        return Paged(objs.map { playlistFromObj(it) }, total)
    }

    /** Home "recommended new songs" — each item wraps a song object in old-format shape. */
    suspend fun featuredNewSongs(limit: Int): List<MetadataTrack> {
        val result = parseObj(get("$BASE/api/personalized/newsong?limit=$limit"))?.arr("result") ?: return emptyList()
        return result.objects().mapNotNull { it.obj("song")?.let { s -> songToTrack(s) } }
    }

    suspend fun getUser(id: String): MetadataUser? {
        val raw = id.removePrefix("ne:u:")
        val o = parseObj(get("$BASE/api/v1/user/detail/$raw")) ?: return null
        val profile = o.obj("profile") ?: o
        val uid = profile.str("userId") ?: raw
        return MetadataUser(
            id = "ne:u:$uid",
            username = profile.str("nickname") ?: "",
            displayName = profile.str("nickname"),
            thumbnails = thumb(profile.str("avatarUrl")),
            externalUri = null,
        )
    }

    // ---------------------------------------------------------------- writes (need login)

    private fun csrfToken(): String {
        val c = session.cookieHeader ?: return ""
        return Regex("(?:^|;\\s*)__csrf=([^;]+)").find(c)?.groupValues?.get(1) ?: ""
    }

    private suspend fun postForm(url: String, params: Map<String, String>): JsonObject? = try {
        val body = params.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
        val reqHeaders = headers() + mapOf("Content-Type" to "application/x-www-form-urlencoded")
        val resp = http.request(HttpMethod.Post, url, reqHeaders, body)
        if (resp.statusCode in 200..299) parseObj(resp.body) else null
    } catch (t: Throwable) {
        null
    }

    private fun ok(o: JsonObject?): Boolean = o?.int("code") == 200

    /** 我喜欢的音乐 = a specialType==5 playlist in the user's playlists. */
    suspend fun likedPlaylistId(): String? {
        val uid = uid() ?: return null
        val objs = parseObj(get("$BASE/api/user/playlist?uid=$uid&limit=1000&offset=0"))?.arr("playlist")?.objects()
            ?: return null
        return objs.firstOrNull { it.int("specialType") == 5 }?.str("id")
    }

    suspend fun likeTrack(rawId: String, like: Boolean): Boolean {
        val now = (Date.now() / 1000.0).toLong().toString()
        val o = postForm(
            "$BASE/api/radio/like",
            mapOf(
                "alg" to "itembased",
                "trackId" to rawId,
                "like" to like.toString(),
                "time" to now,
                "csrf_token" to csrfToken(),
            ),
        )
        return ok(o)
    }

    suspend fun createPlaylist(name: String, description: String?, isPublic: Boolean): MetadataPlaylist? {
        val o = postForm(
            "$BASE/api/playlist/create",
            mapOf("name" to name, "csrf_token" to csrfToken()),
        ) ?: return null
        val id = o.str("id") ?: o.obj("playlist")?.str("id") ?: return null
        return getPlaylist("ne:pl:$id")
    }

    suspend fun manipulateTracks(playlistId: String, trackIds: List<String>, add: Boolean): Boolean {
        val pid = playlistId.removePrefix("ne:pl:")
        val arr = trackIds.joinToString(",", "[", "]") { it.removePrefix("ne:t:") }
        val o = postForm(
            "$BASE/api/playlist/manipulate/tracks",
            mapOf(
                "op" to if (add) "add" else "del",
                "pid" to pid,
                "trackIds" to arr,
                "csrf_token" to csrfToken(),
            ),
        )
        return ok(o)
    }

    suspend fun deletePlaylist(id: String): Boolean {
        val o = postForm(
            "$BASE/api/playlist/delete",
            mapOf("id" to id.removePrefix("ne:pl:"), "csrf_token" to csrfToken()),
        )
        return ok(o)
    }

    suspend fun subscribePlaylist(id: String, subscribe: Boolean): Boolean {
        val o = postForm(
            "$BASE/api/playlist/subscribe",
            mapOf(
                "id" to id.removePrefix("ne:pl:"),
                "t" to if (subscribe) "1" else "2",
                "csrf_token" to csrfToken(),
            ),
        )
        return ok(o)
    }

    suspend fun subAlbum(id: String, subscribe: Boolean): Boolean {
        val o = postForm(
            "$BASE/api/album/sub",
            mapOf("id" to id.removePrefix("ne:al:"), "csrf_token" to csrfToken()),
        )
        return ok(o)
    }

    suspend fun subArtist(id: String, subscribe: Boolean): Boolean {
        val o = postForm(
            "$BASE/api/artist/sub",
            mapOf("artistId" to id.removePrefix("ne:ar:"), "csrf_token" to csrfToken()),
        )
        return ok(o)
    }
}
