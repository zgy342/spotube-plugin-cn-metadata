# AGENTS.md — 给未来的开发者 / AI 会话

> 本文件是仓库交接说明书。动手前先读完，下面的「硬约束」都是实测踩出来的结论，不是猜测。

## 项目是什么

Spotube 的**元数据插件**（纯 `METADATA` 能力）：为 Spotube 提供搜索/专辑/歌手/歌单/首页等目录信息，
数据来自国内音乐平台（首选网易云）。音频由独立的音源插件（如 B 站插件）提供。

- 技术栈：Kotlin Multiplatform → Kotlin/JS → `.smplug`（Zipline 沙箱）
- 插件接口：`plugin_interfaces:0.2.1`，manifest `apiVersion = "0.2.0"`（不要随意改）
- 能力声明：`abilities = [PluginAbility.METADATA]`；capabilities 至少含
  `NETWORK_REQUESTS`，登录另需 `PERSISTENT_STORAGE` + `WEBVIEW` + `cookieDomains`

## 元数据插件的 7 个服务（官方允许只实现子集）

| 服务 | 是否必做 | 说明 |
|---|---|---|
| `MetadataSearchAPI` | ★★★ | 搜索（tracks/artists/albums/playlists/users） |
| `MetadataTrackAPI` | ★★★ | `getTrack` 必做；`saved*`/`recommendations` 可后置 |
| `MetadataAlbumAPI` | ★★★ | `getAlbum`/`getAlbumTracks` 读必做 |
| `MetadataArtistAPI` | ★★☆ | 详情/热歌/专辑 |
| `MetadataPlaylistAPI` | ★★☆ | 读必做；create/update/delete 写可后置 |
| `MetadataBrowseAPI` | ★★☆ | 首页推荐/分类 |
| `MetadataUserAPI` | ★☆☆ | 可后置 |

官方文档原话：在 `plugin.json` 的 abilities 里放 `METADATA`，**实现你的提供方支持的那些 API 即可**。

## 硬约束（实测结论）

1. **`HttpClientAPI.request(method, url, requestHeaders, body)` 可自定义任意请求头**
   （UA / Referer / Cookie 都能设），走宿主原生 HTTP，**不受 CORS 限制**。国产接口能直连靠的就是它。
2. **加密/签名要在插件内自己实现**（Kotlin/JS 纯函数），**不要 `zipline.take<CryptoAPI>`** ——
   B 站插件早期就因取宿主 CryptoAPI 导致初始化异常。
3. **登录只能用事件驱动**：`navigateTo(url)` + `urlChangeFlow`，**只在 `cookieDomains` 声明过的域上**
   才 `getCookies`；在自己的 `navigateToHTML` 页上读 Cookie 会抛 `InsufficientPermissionException` 崩 App。
4. **`MetadataTrack.album` 是 `MetadataAlbum.Detailed`**（含 `releaseDate/genres/trackCount`），
   但搜索/歌曲接口通常只给专辑基础字段 → 需要补「专辑详情」。**必须批量 + 缓存 + 并发上限**，
   否则 N+1 请求既慢又触发平台风控。
5. **ID 要加命名空间前缀**（如 `ne:t:`/`ne:al:`/`ne:ar:`），避免将来多源聚合冲突；
   `externalUri` 指向平台网页地址。
6. **不把任何账号 / Cookie / token / 中转地址写进仓库**；登录态只存 `PersistedStorageAPI`（本机）。
7. **控制频率**：所有请求加超时、缓存、并发上限；接口失败要**优雅降级**（返回空结果而非崩溃）。

## 构建 / 发布

```bash
./gradlew packageProductionPlugin   # 需要 JDK 21
```

Windows 无工具链用 `scripts/setup-build.ps1`。发布：推 `v*` tag 触发 CI 出包；
上架靠「公开仓库 + topic `spotube-zipline-plugin`」，无审核入口。

## 目录（规划）

```
spotube_plugin_cn_metadata/src/jsMain/…
  js.kt                 绑定 CoreAPI + 各 Metadata* 服务
  core/RealCoreAPI.kt   设置面板 / 登录 / 更新检查
  net/                  请求层（加密/签名/缓存）
  metadata/Real*API.kt  7 个服务的实现
docs/                   可行性分析、路线图
```
