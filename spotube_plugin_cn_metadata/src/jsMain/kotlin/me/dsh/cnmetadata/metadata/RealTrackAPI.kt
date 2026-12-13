package me.dsh.cnmetadata.metadata

import me.dsh.cnmetadata.net.NeClient
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationResult
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationStrategy
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrack
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrackAPI

class RealTrackAPI(private val client: NeClient) : MetadataTrackAPI {

    override suspend fun getTrack(id: String): MetadataTrack =
        client.getTrack(id) ?: throw NoSuchElementException("track not found: $id")

    override suspend fun savedTracks(pagination: PaginationStrategy?): PaginationResult<MetadataTrack> =
        PaginationResult(emptyList(), 0, null)

    override suspend fun isSavedTracks(ids: List<String>): List<Boolean> = ids.map { false }

    override suspend fun saveTracks(ids: List<String>) {}

    override suspend fun removeSavedTracks(ids: List<String>) {}

    override suspend fun recommendationsBasedOnTracks(seedTrackIds: List<String>, limit: Int): List<MetadataTrack> =
        emptyList()
}
