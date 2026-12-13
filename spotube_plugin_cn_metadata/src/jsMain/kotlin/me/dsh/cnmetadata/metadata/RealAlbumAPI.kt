package me.dsh.cnmetadata.metadata

import me.dsh.cnmetadata.net.NeClient
import org.spotube.plugin_interfaces.plugin_apis.metadata.album.MetadataAlbum
import org.spotube.plugin_interfaces.plugin_apis.metadata.album.MetadataAlbumAPI
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationResult
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationStrategy
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrack

class RealAlbumAPI(private val client: NeClient) : MetadataAlbumAPI {

    override suspend fun getAlbum(id: String): MetadataAlbum.Detailed =
        client.getAlbum(id) ?: throw NoSuchElementException("album not found: $id")

    override suspend fun getTrackAlbum(track: MetadataTrack): MetadataAlbum.Detailed {
        track.album?.let { return it }
        return client.getTrack(track.id)?.album
            ?: throw NoSuchElementException("album not found for track: ${track.id}")
    }

    override suspend fun getAlbumTracks(id: String, pagination: PaginationStrategy?): PaginationResult<MetadataTrack> {
        val all = client.getAlbumTracks(id)
        val (offset, limit) = paginationParams(pagination)
        return slicePage(all, offset, limit)
    }

    override suspend fun savedAlbums(pagination: PaginationStrategy?): PaginationResult<MetadataAlbum.Detailed> =
        PaginationResult(emptyList(), 0, null)

    override suspend fun isSavedAlbums(ids: List<String>): List<Boolean> = ids.map { false }

    override suspend fun saveAlbums(ids: List<String>) {
        ids.forEach { client.subAlbum(it, true) }
    }

    override suspend fun removeSavedAlbums(ids: List<String>) {
        ids.forEach { client.subAlbum(it, false) }
    }
}
