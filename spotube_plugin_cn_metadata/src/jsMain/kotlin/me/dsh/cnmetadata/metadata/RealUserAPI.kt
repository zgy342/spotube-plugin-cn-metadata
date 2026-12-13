package me.dsh.cnmetadata.metadata

import me.dsh.cnmetadata.net.NeClient
import org.spotube.plugin_interfaces.plugin_apis.metadata.user.MetadataUser
import org.spotube.plugin_interfaces.plugin_apis.metadata.user.MetadataUserAPI

class RealUserAPI(private val client: NeClient) : MetadataUserAPI {
    override suspend fun getUser(id: String): MetadataUser? = client.getUser(id)
}
