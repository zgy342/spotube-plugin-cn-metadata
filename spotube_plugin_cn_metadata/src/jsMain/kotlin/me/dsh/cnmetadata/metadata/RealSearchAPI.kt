package me.dsh.cnmetadata.metadata

import me.dsh.cnmetadata.net.NeClient
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationResult
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationStrategy
import org.spotube.plugin_interfaces.plugin_apis.metadata.search.MetadataSearchAPI
import org.spotube.plugin_interfaces.plugin_apis.metadata.search.MetadataSearchResult
import org.spotube.plugin_interfaces.plugin_apis.metadata.search.MetadataSupportedSearchType

class RealSearchAPI(private val client: NeClient) : MetadataSearchAPI {

    override val supportedSearchTypes: List<MetadataSupportedSearchType> = listOf(
        MetadataSupportedSearchType.TRACK,
        MetadataSupportedSearchType.ARTIST,
        MetadataSupportedSearchType.ALBUM,
        MetadataSupportedSearchType.PLAYLIST,
    )

    override suspend fun search(query: String): List<MetadataSearchResult> {
        val tracks = client.searchSongs(query, 10, 0).items.map { MetadataSearchResult.Track(it) }
        val artists = client.searchArtists(query, 5, 0).items.map { MetadataSearchResult.Artist(it) }
        val albums = client.searchAlbums(query, 5, 0).items.map { MetadataSearchResult.Album(it) }
        val playlists = client.searchPlaylists(query, 5, 0).items.map { MetadataSearchResult.Playlist(it) }
        return tracks + artists + albums + playlists
    }

    override suspend fun searchTracks(query: String, pagination: PaginationStrategy?): PaginationResult<MetadataSearchResult.Track> {
        val (offset, limit) = paginationParams(pagination)
        val page = client.searchSongs(query, limit, offset)
        return paged(page.items.map { MetadataSearchResult.Track(it) }, page.total, offset, limit)
    }

    override suspend fun searchArtists(query: String, pagination: PaginationStrategy?): PaginationResult<MetadataSearchResult.Artist> {
        val (offset, limit) = paginationParams(pagination)
        val page = client.searchArtists(query, limit, offset)
        return paged(page.items.map { MetadataSearchResult.Artist(it) }, page.total, offset, limit)
    }

    override suspend fun searchAlbums(query: String, pagination: PaginationStrategy?): PaginationResult<MetadataSearchResult.Album> {
        val (offset, limit) = paginationParams(pagination)
        val page = client.searchAlbums(query, limit, offset)
        return paged(page.items.map { MetadataSearchResult.Album(it) }, page.total, offset, limit)
    }

    override suspend fun searchPlaylists(query: String, pagination: PaginationStrategy?): PaginationResult<MetadataSearchResult.Playlist> {
        val (offset, limit) = paginationParams(pagination)
        val page = client.searchPlaylists(query, limit, offset)
        return paged(page.items.map { MetadataSearchResult.Playlist(it) }, page.total, offset, limit)
    }

    override suspend fun searchUsers(query: String, pagination: PaginationStrategy?): PaginationResult<MetadataSearchResult.User> =
        PaginationResult(emptyList(), 0, null)
}
