package me.dsh.cnmetadata.metadata

import me.dsh.cnmetadata.net.NeClient
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationResult
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationStrategy
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrack
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrackAPI

class RealTrackAPI(private val client: NeClient) : MetadataTrackAPI {

    override suspend fun getTrack(id: String): MetadataTrack =
        client.getTrack(id) ?: throw NoSuchElementException("track not found: $id")

    /** "我喜欢的音乐" lives in the user's playlists (specialType == 5). */
    override suspend fun savedTracks(pagination: PaginationStrategy?): PaginationResult<MetadataTrack> {
        val likedId = client.likedPlaylistId() ?: return PaginationResult(emptyList(), 0, null)
        val all = client.getPlaylistTracks("ne:pl:$likedId")
        val (offset, limit) = paginationParams(pagination)
        return slicePage(all, offset, limit)
    }

    override suspend fun isSavedTracks(ids: List<String>): List<Boolean> {
        val likedId = client.likedPlaylistId() ?: return ids.map { false }
        val liked = client.getPlaylistTracks("ne:pl:$likedId").map { it.id.removePrefix("ne:t:") }.toSet()
        return ids.map { liked.contains(it.removePrefix("ne:t:")) }
    }

    override suspend fun saveTracks(ids: List<String>) {
        ids.forEach { client.likeTrack(it.removePrefix("ne:t:"), true) }
    }

    override suspend fun removeSavedTracks(ids: List<String>) {
        ids.forEach { client.likeTrack(it.removePrefix("ne:t:"), false) }
    }

    override suspend fun recommendationsBasedOnTracks(seedTrackIds: List<String>, limit: Int): List<MetadataTrack> =
        emptyList()
}
