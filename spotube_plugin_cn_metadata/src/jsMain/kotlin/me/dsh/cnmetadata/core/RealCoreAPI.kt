package me.dsh.cnmetadata.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import net.swiftzer.semver.SemVer
import org.spotube.plugin_interfaces.plugin_apis.core.CoreAPI
import org.spotube.plugin_interfaces.plugin_apis.core.PluginUpdateInfo

/**
 * Minimal CoreAPI for the P0 metadata plugin.
 *
 * Read-only metadata (search / track / album / artist / playlist) works anonymously,
 * so no login is required. Authentication for "my playlists / library" arrives in P2.
 */
class RealCoreAPI : CoreAPI {

    private val logged = MutableStateFlow(false)

    override val requiresAuthentication: Boolean = false
    override val loggedInFlow: StateFlow<Boolean> = logged

    override suspend fun login() {
        // No-op in P0: anonymous reads only.
    }

    override suspend fun logout() {
        logged.value = false
    }

    override suspend fun checkPluginUpdates(currentVersion: SemVer): PluginUpdateInfo? = null

    override fun supportMarkdownText(currentVersion: SemVer): String = """
        # CN Metadata

        从**网易云音乐**获取元数据（搜索 / 歌曲 / 专辑 / 歌手 / 歌单）。
        音频由单独的音源插件（如 B 站音频插件）提供。

        - 只读：搜索、歌曲、专辑、歌手、歌单、首页推荐
        - 无需登录（匿名可用）
        - 接口为非官方逆向接口，仅供个人学习试听，请勿用于商业用途或再分发

        Version: ${currentVersion}
    """.trimIndent()
}
