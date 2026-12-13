# 国内音乐平台作为 Spotube「元数据源」的可行性分析

> 目标读者：`spotube-plugin-bilibili` 作者。
> 背景：现有 B 站音源插件只负责 `AUDIO`（把曲目匹配到 B 站视频并解析音频流），
> 歌单 / 搜索 / 专辑 / 歌手等**元数据仍由 Spotube 的 Spotify 提供方拉取**，
> 而 `api.spotify.com` 受 GFW 干扰。本文评估：**改由国内音乐平台提供元数据**，各平台各自的可能性。
>
> 结论先行：**技术可行，且最优路径是「新建一个独立的 METADATA 插件、以网易云为主」，与现有 B 站音频插件组合成完全国产化链路。** 详见第 5 节。

---

## 1. 先厘清「元数据插件」到底要交付什么

Spotube v5 起把音乐能力完全插件化，一个插件的 `plugin.json` 里用 `abilities` 声明能力：

- `AUDIO`：音频流（你现在的 B 站插件）。
- `METADATA`：歌单 / 搜索 / 曲库等元数据。
- 另有 `LYRICS` / `SCROBBLE`。

元数据能力对应 **7 个独立服务接口**（`plugin_interfaces:0.2.1`），官方文档明确写道
**"实现你的提供方所支持的那些 API 即可"**，即可只实现子集，用不到的接口可以后置或抛未实现异常：

| 服务 | 关键方法（节选） | 对国产化的必要性 |
|---|---|---|
| `MetadataSearchAPI` | `searchTracks/Artists/Albums/Playlists/Users` + `supportedSearchTypes` | ★★★ 必做 |
| `MetadataTrackAPI` | `getTrack`、`savedTracks`、`save/remove`、`recommendationsBasedOnTracks` | ★★★ 必做（`getTrack`） |
| `MetadataAlbumAPI` | `getAlbum`、`getAlbumTracks`、`saved/save/remove` | ★★★ 必做（读） |
| `MetadataArtistAPI` | `getArtist`、`top10`、`albums`、`relatedArtists`、`featuredPlaylists` | ★★☆ 建议 |
| `MetadataPlaylistAPI` | `getPlaylist`、`getPlaylistTracks`、`saved*`、**`create/update/delete/addTracks`** | ★★☆ 读必做，写可后置 |
| `MetadataBrowseAPI` | `featured`、`genres`、`list`、`sublist` | ★★☆ 首页体验 |
| `MetadataUserAPI` | `getUser` | ★☆☆ 可后置 |

**宿主给插件的能力（决定「能不能直接请求」）：**

- `HttpClientAPI.request(method, url, requestHeaders, body)` —— **可自定义任意请求头**（UA / Referer / Cookie 都能设），
  走宿主原生 HTTP，**不受浏览器 CORS 限制**。这是国产接口能直连的关键。
- `WebViewAPI` —— `navigateTo` + `urlChangeFlow` + `getCookies`（**只能在 `plugin.json` 的 `cookieDomains` 声明过的域上读**）+ `evaluateJavaScript`。
  用于扫码/账号登录拿 Cookie。
- `PersistedStorageAPI` —— 存 Cookie / token / 设备指纹。
- `PluginCapability` 需声明 `NETWORK_REQUESTS`、`PERSISTENT_STORAGE`、`WEBVIEW`，并填 `cookieDomains`。

**结论：技术上没有拦路虎。** 主要成本在「各平台接口的加密/签名/登录」和「把返回字段映射到 Spotube 模型」。

### 1.1 一个绕不开的实现要点：Track 必须自带完整 Album

`MetadataTrack.album` 的类型是 `MetadataAlbum.Detailed`（含 `releaseDate / genres / trackCount`），
但多数平台的「搜索/歌曲」接口只返回专辑的**基础字段**（id、name、封面）。
因此每首曲目往往还要补一次「专辑详情」请求 —— 这会产生 **N+1 请求**，必须做**批量 + 缓存 + 限流**，
否则既慢又容易触发平台风控。这是所有平台共有的工作量。

### 1.2 与 B 站音源插件的衔接

现有 `Matching.kt` 是按 **时长 + 标题 + UP 主 + 关键词** 在 B 站站内搜索匹配。
所以元数据插件只要给出**干净的标题（去 feat./副标题）、主歌手、准确时长、封面**，
匹配命中率就取决于「这首歌在 B 站有没有对应投稿」，与元数据来自哪个平台关系不大。
换句话说：**元数据换成国产平台，B 站插件几乎不用改**，只是曲目 id 的命名空间变了（见 5.3）。

---

## 2. 评估维度

对每个平台按 8 个维度打分：匿名只读可得性、加密/签名难度、登录难度、元数据完整度、
稳定性与风控、与 B 站曲库契合度、插件适配工作量、合规风险。

---

## 3. 逐平台分析

### 3.1 网易云音乐（NetEase Cloud Music）—— **首选，可能性最高**

- **接口可得性**：极高。社区逆向最充分：原版 `Binaryify/NeteaseCloudMusicApi` 的 GitHub 仓库已停更，
  但 NPM 仍在维护，且有活跃继任者（`NeteaseMusic-API` Enhanced、`ncm-api-rs` 等，300+ 接口）。
- **加密/签名**：`weapi`（AES + RSA）、`eapi`、`linuxapi` 三种，**用标准密码学即可实现**
  （AES-128-CBC、RSA 无非对称加密、MD5），不需要 3DES/QRC 那类平台私有格式。Kotlin 里可用
  `kotlinx-` 之外的纯 JS 密码学或自带实现（参考你已内置 `Md5.kt` 的做法，注意**不要依赖宿主 `CryptoAPI`**，历史踩坑）。
- **登录**：**三个源里最简单** —— 扫码两跳直达 `MUSIC_U`，无设备注册、无二次换票；
  也可用 WebView 加载 `music.163.com` 扫码后读 Cookie（`cookieDomains = ["music.163.com","*.music.163.com","*.163.com"]`）。
- **匿名可用**：搜索、歌曲/专辑/歌手详情、歌单、排行榜、歌词**匿名即可用**（P0 无需登录）。
  但登录后才能：我的歌单、收藏写操作、每日推荐、高音质（音质与我们无关）。
- **元数据完整度**：**最全**。歌曲字段：`name / ar[]（歌手）/ al{albumId,name,picUrl} / dt(时长ms) / pop(热度0-100) / alia(别名/副标题)`；
  专辑：`name/picUrl/size/artist/publishTime/description`；歌手：详情、简介、相似歌手、热歌 Top。
  歌词有 LRC + 翻译 + YRC 逐字。华语、ACG、欧美（常带中文译名）覆盖都好。
- **局限**：一般**不公开 ISRC**（`isrcCode` 可置 null）；部分曲目因版权下架；接口会改版；
  云端机房 IP 有 460/503 风控 —— **但插件跑在用户本机/家宽，天然规避**，这与你的部署形态正好吻合。
- **契合度**：高。华语/ACG 曲库与 B 站投稿重叠度大。
- **适配工作量**：中。7 个服务都能映射（映射表见附录 A）。
- **结论**：**推荐作为默认主源。**

### 3.2 QQ 音乐（Tencent）—— **强候选 / 双源备选**

- **接口**：网关 `https://u.y.qq.com/cgi-bin/musicu.fcg`（POST，JSON 信封 `{comm, <key>:{module,method,param}}`），
  通用头 `Referer: https://y.qq.com/` + 浏览器 UA；少量老接口走 `c.y.qq.com / i.y.qq.com`。
  2025.9 / 2026.8 均有社区实测确认**只读接口可用、可匿名**（搜索、歌曲、专辑、歌手、歌单、榜单）。
- **签名**：读接口大多 `nosign`/免签即可；**写接口**才需 `sign`。对我们（以读为主）门槛低。
- **登录**：`ptlogin 扫码 → OAuth authorize → musicu 换 musickey`，比网易云繁琐 —— 但**只读元数据不需要登录**，
  只有「我的歌单/收藏写」才需要。可先不做登录。
- **元数据**：完整（`songmid / songname / singer[]{mid,name} / albummid,albumname / interval(秒)`），
  封面用 `https://y.gtimg.cn/music/photo_new/T002R300x300M000{albummid}.jpg`。
  **无 ISRC**；歌词是 QRC（3DES + zlib），但我们只做元数据，不碰歌词。
- **局限**：曲目 id 是 `songmid` 字符串；接口改版风险；部分接口对 IP/频率有风控。
- **契合度**：高（曲库最大之一）。
- **工作量**：中（单一 `musicu.fcg` 信封，比酷狗轻）。
- **结论**：**最佳「第二源」**。可做成同一插件内的可切换后端，或后续做多源聚合。

### 3.3 酷狗音乐（Kugou）—— **能对齐，但「重」**

- **接口**：搜索/发现类**匿名可用**（`songsearch.kugou.com/song_search_v2`、`mobilecdn.kugou.com/api/v3/...`），
  响应带各档 hash / Privilege / 封面。
- **签名**：**最重**。现行走模拟 Android App 的 gateway/tracker 协议，**每个请求都要 `signature`**；
  三套 MD5「双侧加盐」签名（web/android/register）+ 设备指纹 `dfid/mid` 注册（`r_register_dev`）；
  mid 是 30+ 位十进制大数，**必须按字符串/BigInt 处理**。仅元数据虽可绕开取链，但签名层仍要落一套。
- **登录**：扫码「一跳」拿 token+userid，但**必须先注册真实设备 dfid**，否则处处风控（20017/20018/20028）。
- **元数据**：完整；亮点是 **KRC 逐字歌词**（若日后要歌词可考虑）。
- **局限**：大量老端点只有 HTTP 明文；SSA 风控会弹滑块；改版快。
- **结论**：**可用但性价比低**。除非你需要 KRC 逐字歌词或明确要酷狗曲库，否则不作首选。

### 3.4 酷我音乐（Kuwo）—— **最轻量的备选 / PoC 最快**

- **接口**：`www.kuwo.cn/api/www/search/searchMusicBykeyWord?key=&pn=&rn=&httpsStatus=1` 等；
  需要 `Referer: https://www.kuwo.cn/...` + 请求头 `csrf`（值取自 Cookie `kw_token`）。
- **签名**：**几乎无加密**，是几个平台里最容易接入的（`kw_token` 从首页 Set-Cookie 取即可）。适合快速验证 PoC。
- **元数据**：中等（歌名/歌手/专辑/时长/封面/`rid`），歌手与专辑详情接口较老。
- **局限**：接口最老、稳定性与维护度不如前三个；曲库与音质一般。
- **结论**：**适合先用它跑通「元数据插件」骨架**（半天级），验证架构后再换网易云。

### 3.5 咪咕音乐（Migu）—— **一般**

- 有社区「增强版」API（`miguMusic-api-enhanced`，130+ 接口，含搜索/专辑/歌单/歌手/歌词）。
- 但维护活跃度、稳定性弱于前三；部分接口需特定头（如 `ce` 等）且文档零散。
- **结论**：**不作首选**，可作为「补曲库」的第三源再评估。

### 3.6 汽水音乐（Soda，字节）—— **不可行（对外插件）**

- App 专用。请求需官方客户端自带原生签名模块 `bdms.node` 生成 `X-Helios / X-Medusa` 头，
  且**必须从用户自己安装的汽水客户端复制 `bdms.node`**；整曲还依赖正版授权。
- **结论**：无法做成可分发的开源插件（分发/内置该模块有法律与合规问题），**排除**。

### 3.7 其他 / 补充源

| 来源 | 结论 |
|---|---|
| **B 站自身** | 已是音频源。视频搜索不是「专辑/歌手」目录结构，不适合当**元数据主源**（可在匹配层复用）。 |
| **MusicBrainz + ListenBrainz（官方插件）** | Spotube 官方现成 METADATA 插件，非 Spotify、通常可直连（需自测可达性）。**欧美曲库好、华语差** → 作「欧美兜底」。 |
| 豆瓣音乐 / 5sing | 无稳定公开接口、无专辑/歌手结构 → 不推荐。 |
| 华为音乐 / 小米音乐 / 千千音乐 | App 私有加密或覆盖窄 → 不推荐。 |
| iTunes Search API / Last.fm | 可作封面/试听/热度**补充**，但不是华语主源。 |

---

## 4. 横向对比矩阵

可行性：★★★ 高 / ★★☆ 中 / ★☆☆ 低 / ✗ 不可行。工作量按「元数据只读子集」估算。

| 平台 | 匿名只读 | 加密/签名难度 | 登录 | 元数据完整度 | 稳定性/风控 | 与 B 站契合 | 适配工作量 | 结论 |
|---|---|---|---|---|---|---|---|---|
| **网易云** | ★★★ 搜索/详情/歌单/榜单均可 | 中（weapi/eapi/linuxapi，标准密码学） | 扫码两跳，最简单 | ★★★ 最全（时长/封面/专辑/歌手/简介/热度） | ★★☆ 家宽稳，改版风险 | ★★★ | 中 | **首选** |
| **QQ 音乐** | ★★★ 只读免签可匿名 | 低（读接口 nosign） | 扫码较繁（读不需要） | ★★★ 全（无 ISRC） | ★★☆ 改版风险 | ★★★ | 中 | **第二源** |
| **酷狗** | ★★★ 搜索/发现匿名 | 高（三套双盐签 + 设备指纹） | 一跳但需设备注册 | ★★★（KRC 逐字） | ★★☆ SSA 风控 | ★★☆ | 大 | 可用，性价比低 |
| **酷我** | ★★☆ 需 Referer+kw_token | 低（几乎无加密） | 轻 | ★★☆ 中等 | ★★☆ 接口较老 | ★★☆ | 小 | 轻量备选/PoC |
| **咪咕** | ★★☆ | 中 | 中 | ★★☆ | ★☆☆ 维护弱 | ★★☆ | 中 | 一般 |
| **汽水** | ✗ | 极高（原生 bdms.node 签名） | 必须官方客户端 | ★★★ | — | ★★☆ | 极大 | **不可行** |
| **B 站自身** | ★★★ | 低（已有 WBI/MD5） | 已有 | ✗ 无专辑/歌手结构 | ★★★ | ★★★ | 小 | 不作元数据主源 |
| **MusicBrainz 官方插件** | ★★★ | 现成 | 无需 | ★★★ 欧美/★☆☆ 华语 | ★★☆ | ★★☆ | 极小（现成） | **欧美兜底** |

---

## 5. 推荐方案与架构

### 5.1 方案 A（推荐）：网易云元数据插件 + 现有 B 站音频插件

```
Spotube UI
  ├── METADATA 插件「NetEase Metadata」(新建, abilities=[METADATA])
  │     └─ 搜索/专辑/歌手/歌单/首页 → 网易云接口（weapi/linuxapi）
  └── AUDIO 插件「Bilibili Audio」(现有, abilities=[AUDIO])
        └─ 拿到 track(title/artists/durationMs) → 站内搜索匹配 → 解析音频流
```

- **完全绕开 GFW**：元数据和音频都在境内，直连。
- **复用现有工程**：同一套 Kotlin/JS → Zipline → `.smplug` 工具链、同 `plugin_interfaces:0.2.1`、同发布流程。
- **B 站插件零改动**（ID 命名空间除外，见 5.3）。

### 5.2 方案 B（可选增强）：网易云为主 + MusicBrainz 兜底

欧美曲目若在网易云因版权缺失，可让用户在设置里切到官方 MusicBrainz 元数据插件（现成），
或后续在**单一聚合插件**内部按「是否中文/是否有版权」路由到不同后端。先做 A，B 视需要再加。

### 5.3 关键设计约定

1. **能力拆分，不合并**：把元数据做成**独立插件**，不要塞进 B 站音频插件。
   Spotube 允许「一个元数据插件 + 一个音频插件」并存，这是官方设计。
2. **ID 命名空间**：`MetadataTrack.id / album.id / artist.id` 建议加前缀，如 `ne:t:<id>`、`ne:al:<id>`、`ne:ar:<id>`，
   避免将来多源聚合时与 `qq:`、`bili:` 冲突；`externalUri` 指向 `https://music.163.com/#/song?id=...` 供展示。
3. **最小可用集（P0）**：`Search(searchTracks/Albums/Artists) + Track.getTrack + Album.getAlbum/getAlbumTracks + Artist.getArtist/top10` ——
   足以支撑「搜索→点歌→播放」主链路。`Browse/Playlist 读` 为 P1，`Playlist 写/User` 为 P2。
4. **N+1 请求治理**：搜索结果的 `album` 补全做**批量 + LRU 缓存 + 并发上限**，并对失败降级为「基础 Album」。
5. **Cookie/token 只存本机**：`PersistedStorageAPI`，**绝不写进仓库**；登录由用户自己扫码，插件不内置任何账号。
6. **登录用事件驱动**：沿用你 B 站插件已经验证过的 `navigateTo` + `urlChangeFlow` + `getCookies` 模式，
   只在 `*.music.163.com` 域读 Cookie，别在 `navigateToHTML` 自建页上读（会抛 `InsufficientPermissionException` 崩 App —— 已踩过）。

### 5.4 现实问题：匹配命中率

元数据换成网易云后，**能否播放完全取决于 B 站是否有对应投稿**。华语/ACG 命中率高，
冷门/欧美/版权独占曲可能匹配不到（会走到翻唱或失败）。这不是元数据插件的问题，但要在插件说明里写清。
可考虑：元数据插件给出「别名/日文名/罗马音」帮助 B 站搜索时多关键词尝试（现有 `Matching.kt` 支持多关键词打分）。

---

## 6. 合规与工程注意事项（务必写进 README）

- 所有国产平台接口均为**非官方逆向接口**，涉及版权内容；**仅限个人学习/试听，禁止商业用途与再分发**。
- **不内置**任何中转地址、token、Cookie、账号；登录由使用者本人在本机完成，风险自负。
- **控制频率**：搜索/详情加缓存与并发上限，避免触发风控（网易云云端 IP 460/503、酷狗 SSA 滑块）。
- 遵守各平台服务条款；接口随时可能改版，插件需能优雅降级（接口失败时返回空结果而非崩溃）。

---

## 7. 工作量估算与里程碑

| 阶段 | 内容 | 预估 | 产出 |
|---|---|---|---|
| **P0** | 插件骨架（gradle + plugin.json abilities=[METADATA] + 7 服务占位）+ 网易云 weapi 请求层 + Search/Track/Album/Artist 只读 | 2–3 天 | 能搜、能点歌、能显示专辑/歌手，B 站插件可播放 |
| **P1** | Playlist 读、Browse（推荐/分类/榜单）、登录（扫码读 Cookie）、N+1 缓存 | 2–3 天 | 首页/歌单/我的歌单可用 |
| **P2** | 收藏写、歌单 CRUD（需登录）、多源聚合 / QQ 兜底 | 3–5 天 | 接近 Spotify 体验 |
| **可选** | 酷我 PoC（验证骨架） / 酷狗 KRC 歌词 | 0.5–3 天 | — |

> 若想「半天看到效果」，可先做**酷我**只读 PoC 验证插件骨架，再接**网易云**做正式版。

---

## 8. 建议的下一步

1. **定源**：默认网易云（如你更看重逐字歌词或特定曲库，再评估酷狗/QQ）。
2. **建独立仓库** `spotube-plugin-netease`（或 `spotube-plugin-cn-metadata`），复用现有工具链与 `AGENTS.md` 里的硬约束清单。
3. **先跑 P0**：Search + Track + Album + Artist 只读，配合现有 B 站音频插件做端到端验证（搜周杰伦 → 点歌 → B 站出声）。
4. 验证通过后再补 Playlist/Browse/登录。

---

## 9. 零开发经验视角：到底难在哪、各平台难度

> 面向"没有开发经验、全靠给 AI 提需求"的使用者。结论：**代码本身 AI 都能写；真正决定难度的不是"能不能写出来"，而是"接口改版后坏了，AI 还能不能照着修"。**

### 9.1 难度可拆成四层

| 层 | 内容 | 对"许愿式开发"的影响 |
|---|---|---|
| ① 请求层 | 加密 / 签名 / 自定义请求头 | AI 有现成逆向代码可抄时容易；平台私有格式（酷狗）时很难 |
| ② 数据映射 | 平台返回字段 → Spotube 模型 | AI 擅长，机械但可靠 |
| ③ 登录 | 扫码 / Cookie / token | 只影响"我的歌单/收藏"，**不影响搜索和播放** |
| ④ 长期维护 | 平台改版后插件失效 | **最大成本**：坏了你得再找 AI 修，资料少的平台 AI 也难修 |

**关键事实：只做"元数据只读"（搜索/歌曲/专辑/歌手）时，四个主流平台都不需要用户登录。** 登录只在"我的歌单/收藏"时才用得到，可以完全不碰。

### 9.2 各平台难度分级（针对零经验 + 全靠 AI）

| 平台 | 请求层 | 登录（只读是否需要） | AI 一次做对概率 | 以后坏了能否修 | 综合难度 |
|---|---|---|---|---|---|
| **网易云** | 中（标准加密，社区代码极多，AI 好抄） | 不需要 | 高 | **高（资料最多）** | ★★☆ 适中 |
| **QQ 音乐** | 低（读接口免签） | 不需要 | 高 | 中高 | ★★☆ 适中 |
| **酷我** | 低（几乎无加密，只要自动取个 token） | 不需要 | 高 | 中（资料偏少、接口较老） | ★★☆ 适中偏低 |
| **酷狗** | **高**（三套双盐签名 + 设备指纹注册） | 不需要（但签名绕不开） | 低 | 中低 | ★★★★ 很难 |
| **咪咕** | 中 | 不用 | 中 | 低 | ★★★ 偏难 |
| **汽水** | 极高（要官方客户端原生签名模块） | 必须官方客户端 | 几乎不可能 | 无 | ★★★★★ 不可行 |

一句话：**网易云 / QQ / 酷我 = 适中，可以放心让 AI 做；酷狗 = 难，别自己碰；汽水 = 做不到。**

### 9.3 关于"酷我需要 Referer 和 kw_token"——**不代表跑不起来**

这是最常见误解，明确回答：**完全能在 Spotube 里跑，而且它是最简单的一类。**

- **Referer 只是一个 HTTP 请求头**。Spotube 给插件的 `HttpClientAPI.request(...)` 自带 `requestHeaders` 参数，能塞任意请求头，不受浏览器跨域限制。
- **`kw_token` 是一个 Cookie**，而且**不用用户手动填**：插件可以先请求一次 `kuwo.cn` 首页，从响应的 `Set-Cookie` 里自动拿到 `kw_token`，再把它放进后续请求的 `csrf` 头和 `Cookie` 头即可。整个过程对用户透明。
- **你现有 B 站插件已经在做一模一样的事**：登录 B 站后读取 `SESSDATA` Cookie，再作为请求头带给 B 站接口——这套机制已经在 Spotube 里被验证可行。酷我甚至比它还简单（连登录都不用）。

所以"需要 Referer / token"只说明**请求要多带两个头**，而这两个头宿主 API 完全支持、token 还能自动获取，**不构成障碍**。

### 9.4 给你的务实建议

- **正式版直接做网易云**：资料最多、AI 最容易一次做对、长期最稳（坏了也好修）。
- 如果你担心"第一次就卡在流程上"，可以先用**酷我**跑一个极小的只读 PoC（搜索+歌曲），确认"插件能装上、能搜到歌、B 站能出声"这条链路通了，再换网易云做正式版（会有一轮重写，但风险最低）。
- **不要自己碰酷狗和汽水**：签名/风控/原生模块的坑，连 AI 都很容易反复失败，且你无法判断错在哪。

---

## 附录 A：网易云 → Spotube 字段映射（实现参考）

| Spotube 模型 | 网易云来源 | 说明 |
|---|---|---|
| `MetadataTrack.id` | `"ne:t:" + song.id` | 加前缀命名空间 |
| `title` | `song.name`（+ `alia[0]` 作副标题可选） | 匹配 B 站前建议去 `feat.`/括号 |
| `durationMs` | `song.dt` | 毫秒，直接用 |
| `trackNumber` / `discNumber` | 专辑曲序 / 1 | 详情接口补 |
| `artists[]` | `song.ar[]` → `{id:"ne:ar:"+id, name, thumbnails, externalUri}` | 歌手头像需 `artist/detail` 补 |
| `album`（Detailed） | `song.al` + 专辑详情 `/album` | 需补 `releaseDate(publishTime)/genres/trackCount(size)` |
| `thumbnails[]` | `song.al.picUrl + "?param=300y300"` | 多尺寸可拼 |
| `popularity` | `song.pop`（0–100） | |
| `isrcCode` | 一般无 → `null` | |
| `externalUri` | `https://music.163.com/#/song?id=<id>` | |
| 专辑 id / 歌手 id | `al.id` / `ar[].id` | 各自加 `ne:al:` / `ne:ar:` 前缀 |

> QQ 音乐对应关系：`songmid`→id、`songname`→title、`singer[]`→artists、`albummid/albumname`→album、
> `interval(秒)*1000`→durationMs、封面 `https://y.gtimg.cn/music/photo_new/T002R300x300M000{albummid}.jpg`、
> `externalUri=https://y.qq.com/n/ryqq/songDetail/{songmid}`。

## 附录 B：主要参考来源

- Spotube 官方插件文档（元数据 API、abilities 允许部分实现）：https://docs.spotube.cc/developing-plugins/metadata-apis/
- Spotube v5.0.0 发布说明（"Support for any music metadata service through plugins"）：https://newreleases.io/project/github/team-spotube/spotube/release/v5.0.0
- 官方 MusicBrainz 元数据插件（现成参考实现）：https://github.com/KRTirtho/spotube-plugin-musicbrainz-listenbrainz
- 网易云 API 社区实现：https://github.com/NeteaseCloudMusicApiEnhanced/api-enhanced 、https://github.com/SPlayer-Dev/ncm-api-rs 、https://github.com/xgxdmx/NeteaseMusic-API
- 网易云实测调研（登录两跳、匿名搜索、IP 风控）：https://github.com/kendu76/dsh-music-player/blob/main/docs/netease-integration-research.md
- 酷狗实测调研（三套签名、设备注册、风控）：https://github.com/kendu76/dsh-music-player/blob/main/docs/kugou-integration-research.md
- QQ 音乐 API 梳理与实测：https://github.com/copws/qq-music-api 、https://github.com/Yyyangshenghao/simple-music/blob/master/docs/qq-music-api.md
- 酷我（Referer + kw_token/csrf）：https://cloud.tencent.com.cn/developer/article/1856652
- 咪咕增强 API：https://github.com/Domdkw/miguMusic-api-enhanced
- 汽水音乐签名机制（需官方客户端 bdms.node）：https://github.com/sodahub-org/libmssdk

> 说明：以上平台接口均为非官方逆向接口，端点和可用性会随平台改版变化；落地前请以本机实测为准。
