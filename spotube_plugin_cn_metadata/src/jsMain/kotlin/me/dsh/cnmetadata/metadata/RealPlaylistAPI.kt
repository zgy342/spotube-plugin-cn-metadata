package me.dsh.cnmetadata.metadata

import me.dsh.cnmetadata.net.NeClient
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationResult
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationStrategy
import org.spotube.plugin_interfaces.plugin_apis.metadata.playlist.MetadataPlaylist
import org.spotube.plugin_interfaces.plugin_apis.metadata.playlist.MetadataPlaylistAPI
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrack

class RealPlaylistAPI(private val client: NeClient) : MetadataPlaylistAPI {

    override suspend fun getPlaylist(id: String): MetadataPlaylist =
        client.getPlaylist(id) ?: throw NoSuchElementException("playlist not found: $id")

    override suspend fun getPlaylistTracks(id: String, pagination: PaginationStrategy?): PaginationResult<MetadataTrack> {
        val all = client.getPlaylistTracks(id)
        val (offset, limit) = paginationParams(pagination)
        return slicePage(all, offset, limit)
    }

    override suspend fun savedPlaylists(pagination: PaginationStrategy?): PaginationResult<MetadataPlaylist> {
        val uid = client.uid() ?: return PaginationResult(emptyList(), 0, null)
        val (offset, limit) = paginationParams(pagination)
        val page = client.getUserPlaylists(uid, limit, offset)
        return paged(page.items, page.total, offset, limit)
    }

    override suspend fun isSavedPlaylists(ids: List<String>): List<Boolean> = ids.map { false }

    override suspend fun savePlaylists(ids: List<String>) {
        ids.forEach { client.subscribePlaylist(it, true) }
    }

    override suspend fun removeSavedPlaylists(ids: List<String>) {
        ids.forEach { client.subscribePlaylist(it, false) }
    }

    override suspend fun createPlaylist(
        name: String,
        description: String?,
        isPublic: Boolean,
        isCollaborating: Boolean,
        imageBase64: String,
        trackIds: List<String>,
    ): MetadataPlaylist {
        val created = client.createPlaylist(name, description, isPublic)
            ?: throw IllegalStateException("create playlist failed (login required?)")
        if (trackIds.isNotEmpty()) {
            client.manipulateTracks(created.id, trackIds, add = true)
        }
        return created
    }

    override suspend fun updatePlaylist(
        id: String,
        name: String?,
        description: String?,
        isPublic: Boolean?,
        isCollaborating: Boolean?,
        imageBase64: String?,
        trackIds: List<String>?,
    ): MetadataPlaylist =
        throw UnsupportedOperationException("Playlist rename/update is not available via NetEase public API")

    override suspend fun deletePlaylist(id: String) {
        client.deletePlaylist(id)
    }

    override suspend fun addTracksToPlaylist(playlistId: String, trackIds: List<String>) {
        client.manipulateTracks(playlistId, trackIds, add = true)
    }

    override suspend fun removeTracksFromPlaylist(playlistId: String, trackIds: List<String>) {
        client.manipulateTracks(playlistId, trackIds, add = false)
    }
}
