package me.dsh.cnmetadata

import app.cash.zipline.Zipline
import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport
import me.dsh.cnmetadata.core.RealCoreAPI
import me.dsh.cnmetadata.metadata.RealAlbumAPI
import me.dsh.cnmetadata.metadata.RealArtistAPI
import me.dsh.cnmetadata.metadata.RealBrowseAPI
import me.dsh.cnmetadata.metadata.RealPlaylistAPI
import me.dsh.cnmetadata.metadata.RealSearchAPI
import me.dsh.cnmetadata.metadata.RealTrackAPI
import me.dsh.cnmetadata.metadata.RealUserAPI
import me.dsh.cnmetadata.net.NeClient
import me.dsh.cnmetadata.net.NeSession
import org.spotube.plugin_interfaces.core.runPluginInitialized
import org.spotube.plugin_interfaces.host_apis.HttpClientAPI
import org.spotube.plugin_interfaces.host_apis.HttpClientAPI_SERVICE_NAME
import org.spotube.plugin_interfaces.host_apis.PersistedStorageAPI
import org.spotube.plugin_interfaces.host_apis.PersistedStorageAPI_SERVICE_NAME
import org.spotube.plugin_interfaces.host_apis.WebViewAPI
import org.spotube.plugin_interfaces.host_apis.WebViewAPI_SERVICE_NAME
import org.spotube.plugin_interfaces.plugin_apis.core.CoreAPI
import org.spotube.plugin_interfaces.plugin_apis.core.CoreAPI_SERVICE_NAME
import org.spotube.plugin_interfaces.plugin_apis.metadata.album.MetadataAlbumAPI
import org.spotube.plugin_interfaces.plugin_apis.metadata.album.MetadataAlbumAPI_SERVICE_NAME
import org.spotube.plugin_interfaces.plugin_apis.metadata.artist.MetadataArtistAPI
import org.spotube.plugin_interfaces.plugin_apis.metadata.artist.MetadataArtistAPI_SERVICE_NAME
import org.spotube.plugin_interfaces.plugin_apis.metadata.browse.MetadataBrowseAPI
import org.spotube.plugin_interfaces.plugin_apis.metadata.browse.MetadataBrowseAPI_SERVICE_NAME
import org.spotube.plugin_interfaces.plugin_apis.metadata.playlist.MetadataPlaylistAPI
import org.spotube.plugin_interfaces.plugin_apis.metadata.playlist.MetadataPlaylistAPI_SERVICE_NAME
import org.spotube.plugin_interfaces.plugin_apis.metadata.search.MetadataSearchAPI
import org.spotube.plugin_interfaces.plugin_apis.metadata.search.MetadataSearchAPI_SERVICE_NAME
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrackAPI
import org.spotube.plugin_interfaces.plugin_apis.metadata.track.MetadataTrackAPI_SERVICE_NAME
import org.spotube.plugin_interfaces.plugin_apis.metadata.user.MetadataUserAPI
import org.spotube.plugin_interfaces.plugin_apis.metadata.user.MetadataUserAPI_SERVICE_NAME

private val zipline by lazy { Zipline.get() }

@OptIn(ExperimentalJsExport::class)
@JsExport
fun main() {
    runPluginInitialized {
        val http = zipline.take<HttpClientAPI>(HttpClientAPI_SERVICE_NAME)
        val webView = zipline.take<WebViewAPI>(WebViewAPI_SERVICE_NAME)
        val storage = zipline.take<PersistedStorageAPI>(PersistedStorageAPI_SERVICE_NAME)

        val session = NeSession()
        val client = NeClient(http, session)
        val core = RealCoreAPI(webView, storage, session, client)

        // Restore saved login before binding services.
        runCatching { core.restore() }

        zipline.bind<CoreAPI>(CoreAPI_SERVICE_NAME, core)
        zipline.bind<MetadataSearchAPI>(MetadataSearchAPI_SERVICE_NAME, RealSearchAPI(client))
        zipline.bind<MetadataTrackAPI>(MetadataTrackAPI_SERVICE_NAME, RealTrackAPI(client))
        zipline.bind<MetadataAlbumAPI>(MetadataAlbumAPI_SERVICE_NAME, RealAlbumAPI(client))
        zipline.bind<MetadataArtistAPI>(MetadataArtistAPI_SERVICE_NAME, RealArtistAPI(client))
        zipline.bind<MetadataPlaylistAPI>(MetadataPlaylistAPI_SERVICE_NAME, RealPlaylistAPI(client))
        zipline.bind<MetadataBrowseAPI>(MetadataBrowseAPI_SERVICE_NAME, RealBrowseAPI(client))
        zipline.bind<MetadataUserAPI>(MetadataUserAPI_SERVICE_NAME, RealUserAPI(client))
    }
}
