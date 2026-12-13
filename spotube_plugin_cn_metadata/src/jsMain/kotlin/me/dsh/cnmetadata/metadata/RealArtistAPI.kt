package me.dsh.cnmetadata.metadata

import me.dsh.cnmetadata.net.NeClient
import org.spotube.plugin_interfaces.plugin_apis.metadata.album.MetadataAlbum
import org.spotube.plugin_interfaces.plugin_apis.metadata.artist.MetadataArtist
import org.spotube.plugin_interfaces.plugin_apis.metadata.artist.MetadataArtistAPI
import org.spotube.plugin_interfaces.plugin_apis.metadata.artist.MetadataArtistOverview
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationResult
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationStrategy
import org.spotube.plugin_interfaces.plugin_apis.metadata.playlist.MetadataPlaylist
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrack

class RealArtistAPI(private val client: NeClient) : MetadataArtistAPI {

    override suspend fun getArtist(id: String): MetadataArtist.Detailed =
        client.getArtist(id) ?: throw NoSuchElementException("artist not found: $id")

    override suspend fun artistOverview(id: String): MetadataArtistOverview {
        val artist = getArtist(id)
        val top = client.getArtistTop(id, 10)
        val albums = client.getArtistAlbums(id, 20, 0)
        return MetadataArtistOverview(
            artist = artist,
            top10Tracks = top,
            albums = paged(albums.items, albums.total, 0, 20),
            relatedArtists = PaginationResult(emptyList(), 0, null),
            featuredPlaylists = PaginationResult(emptyList(), 0, null),
        )
    }

    override suspend fun getArtistTop10Tracks(id: String): List<MetadataTrack> = client.getArtistTop(id, 10)

    override suspend fun relatedArtists(id: String, pagination: PaginationStrategy?): PaginationResult<MetadataArtist.Basic> =
        PaginationResult(emptyList(), 0, null)

    override suspend fun featuredPlaylists(id: String, pagination: PaginationStrategy?): PaginationResult<MetadataPlaylist> =
        PaginationResult(emptyList(), 0, null)

    override suspend fun getArtistAlbums(id: String, pagination: PaginationStrategy?): PaginationResult<MetadataAlbum.Detailed> {
        val (offset, limit) = paginationParams(pagination)
        val page = client.getArtistAlbums(id, limit, offset)
        return paged(page.items, page.total, offset, limit)
    }

    override suspend fun savedArtists(pagination: PaginationStrategy?): PaginationResult<MetadataArtist.Detailed> =
        PaginationResult(emptyList(), 0, null)

    override suspend fun isSavedArtists(ids: List<String>): List<Boolean> = ids.map { false }

    override suspend fun saveArtists(ids: List<String>) {
        ids.forEach { client.subArtist(it, true) }
    }

    override suspend fun removeSavedArtists(ids: List<String>) {
        ids.forEach { client.subArtist(it, false) }
    }
}
