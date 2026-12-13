package me.dsh.cnmetadata.metadata

import me.dsh.cnmetadata.net.NeClient
import org.spotube.plugin_interfaces.plugin_apis.metadata.browse.MetadataBrowseAPI
import org.spotube.plugin_interfaces.plugin_apis.metadata.browse.MetadataBrowseGenre
import org.spotube.plugin_interfaces.plugin_apis.metadata.browse.MetadataBrowseItem
import org.spotube.plugin_interfaces.plugin_apis.metadata.browse.MetadataBrowseSection
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationResult
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationStrategy

class RealBrowseAPI(private val client: NeClient) : MetadataBrowseAPI {

    override suspend fun featured(): List<MetadataBrowseItem> {
        val playlists = client.featuredPlaylists(10).map { MetadataBrowseItem.Playlist(it) }
        val songs = client.featuredNewSongs(10).map { MetadataBrowseItem.Track(it) }
        return playlists + songs
    }

    override suspend fun genres(): List<MetadataBrowseGenre> = emptyList()

    override suspend fun list(genreId: String, pagination: PaginationStrategy?): PaginationResult<MetadataBrowseSection> =
        PaginationResult(emptyList(), 0, null)

    override suspend fun sublist(genreId: String, sectionId: String, pagination: PaginationStrategy?): PaginationResult<MetadataBrowseItem> =
        PaginationResult(emptyList(), 0, null)
}
