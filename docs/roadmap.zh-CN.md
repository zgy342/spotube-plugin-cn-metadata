# 路线图（CN Metadata 插件）

> 以「网易云主源」为主线。每阶段都可独立验证、可独立发布。

## P0 — 只读核心（能搜、能点歌、能出声）

**目标**：与现有 B 站音频插件组合，实现「搜一首歌 → 点播放 → B 站出声」。

- 工程骨架：KMP + Zipline，`abilities=[METADATA]`，绑定 CoreAPI + Search/Track/Album/Artist
- 请求层：网易云 `weapi`/`linuxapi`（AES/RSA/MD5 纯函数实现）
- 实现只读：
  - `searchTracks / searchAlbums / searchArtists`
  - `getTrack`
  - `getAlbum / getAlbumTracks`
  - `getArtist / getArtistTop10Tracks / getArtistAlbums`
- 专辑详情批量补全 + LRU 缓存 + 并发上限
- 字段映射（见分析文档附录 A），ID 加 `ne:` 前缀

**验收**：搜索「晴天 周杰伦」能出结果；点歌能显示封面/专辑/歌手；切到 B 站音频插件能播放。

## P1 — 浏览与歌单

> ✅ 已完成（v0.2.0）：首页推荐（推荐歌单 + 新歌）、扫码登录（WebView 读取 music.163.com cookie）、「我的歌单」（含「我喜欢的音乐」）。

- `MetadataBrowseAPI`：推荐歌单、分类、榜单
- `MetadataPlaylistAPI` 读：歌单详情、歌单歌曲（分页/大歌单批量）
- 登录（扫码两跳 MUSIC_U，事件驱动读 Cookie），解锁「我的歌单」
- `MetadataUserAPI`

**验收**：首页有推荐；能打开并播放公开歌单；登录后能看到自己的歌单。

## P2 — 写操作与多源兜底

> ✅ 已完成（v0.3.0）：收藏写（喜欢/取消、专辑/歌手/歌单订阅）、歌单 CRUD（建/删/加歌/移歌）。
> ⏳ 暂未支持：`updatePlaylist` 改名（网易云明文 `playlist/update` 接口不存在）、QQ 多源兜底。

- 收藏写：`save/remove`（Track/Album/Artist）
- 歌单 CRUD：create/update/delete/addTracks/removeTracks（需登录）
- 可选：QQ 音乐后端（读接口免签、匿名可用）作为第二源 / 兜底
- 可选：酷狗 KRC 逐字歌词（若做 LYRICS 能力）

**验收**：能收藏、能建歌单加歌；主源缺版权时能切备源。

## 风险与对策

| 风险 | 对策 |
|---|---|
| 平台接口改版 | 请求层集中封装；失败降级；保留社区实现对照 |
| 风控（网易云 460/503、酷狗 SSA） | 家宽运行、控频、缓存、持久化设备指纹 |
| 匹配不到 B 站投稿 | 元数据给别名/多关键词；README 写清命中率预期 |
| 合规 | 非官方接口声明、仅个人使用、不内置凭据 |
