package me.dsh.cnmetadata.core

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import me.dsh.cnmetadata.net.NeClient
import me.dsh.cnmetadata.net.NeSession
import net.swiftzer.semver.SemVer
import org.spotube.plugin_interfaces.host_apis.PersistedStorageAPI
import org.spotube.plugin_interfaces.host_apis.WebViewAPI
import org.spotube.plugin_interfaces.plugin_apis.core.CoreAPI
import org.spotube.plugin_interfaces.plugin_apis.core.PluginUpdateInfo

/**
 * Account-based CoreAPI: anonymous reads (search/track/album/artist/playlist) already work,
 * and signing in (free) unlocks "my playlists" and the liked-music list.
 *
 * Login uses the same event-driven WebView pattern proven by the Bilibili plugin: we open the
 * official NetEase login page and only *read cookies* for music.163.com (declared in
 * cookieDomains). We never touch passwords.
 */
class RealCoreAPI(
    private val webView: WebViewAPI,
    private val storage: PersistedStorageAPI,
    private val session: NeSession,
    private val client: NeClient,
) : CoreAPI {

    private val logged = MutableStateFlow(false)

    override val requiresAuthentication: Boolean = true
    override val loggedInFlow: StateFlow<Boolean> = logged

    /** Restores a previously saved session (called once at plugin startup). */
    suspend fun restore() {
        val cookie = runCatching { storage.getString(KEY_COOKIE) }.getOrNull()
        if (!cookie.isNullOrBlank()) {
            session.update(cookie)
            session.setUid(runCatching { storage.getString(KEY_UID) }.getOrNull())
            logged.value = true
        }
    }

    override suspend fun login() {
        runCatching { webView.navigateTo("https://music.163.com/#/login") }

        var waited = 0L
        while (waited < LOGIN_TIMEOUT_MS) {
            delay(POLL_INTERVAL_MS)
            waited += POLL_INTERVAL_MS

            val cookies = runCatching { webView.getCookies("https://music.163.com") }.getOrNull() ?: continue
            val musicU = cookies.firstOrNull { it.name == "MUSIC_U" && it.value.isNotBlank() } ?: continue
            val header = cookies
                .filter { it.name.isNotBlank() && it.value.isNotBlank() }
                .joinToString("; ") { "${it.name}=${it.value}" }

            session.update(header)
            runCatching { storage.putString(KEY_COOKIE, header) }
            logged.value = true

            // Resolve the account id so "my playlists" can be fetched.
            val uid = runCatching { client.getUid() }.getOrNull()
            if (!uid.isNullOrBlank()) {
                session.setUid(uid)
                runCatching { storage.putString(KEY_UID, uid) }
            }
            runCatching { webView.exitWebView() }
            return
        }
        runCatching { webView.exitWebView() }
    }

    override suspend fun logout() {
        session.clear()
        logged.value = false
        runCatching { storage.remove(KEY_COOKIE) }
        runCatching { storage.remove(KEY_UID) }
    }

    override suspend fun checkPluginUpdates(currentVersion: SemVer): PluginUpdateInfo? = null

    override fun supportMarkdownText(currentVersion: SemVer): String = """
        # CN Metadata

        从**网易云音乐**获取元数据（搜索 / 歌曲 / 专辑 / 歌手 / 歌单 / 首页推荐）。
        音频由单独的音源插件（如 B 站音频插件）提供。

        ## 登录（可选但推荐）
        点击插件行的「登录」，在弹出的网易云官方页面扫码或用手机号登录。
        插件只读取 music.163.com 的 cookie，**不接触密码**。登录后可显示「我的歌单」与「我喜欢的音乐」。
        不登录也能搜索、播放、浏览公开内容。

        ## 声明
        接口为非官方逆向接口，仅供个人学习试听，请勿用于商业用途或再分发。

        Version: ${currentVersion}
    """.trimIndent()

    private companion object {
        const val KEY_COOKIE = "netease.cookie"
        const val KEY_UID = "netease.uid"
        const val LOGIN_TIMEOUT_MS = 5 * 60 * 1000L
        const val POLL_INTERVAL_MS = 2000L
    }
}
