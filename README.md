# Spotube 国产元数据插件（CN Metadata）

> 给 [Spotube](https://github.com/team-spotube/spotube) 提供一个**从国内音乐平台获取元数据**的
> `METADATA` 插件。配合 [B 站音源插件](https://github.com/zgy342/spotube-plugin-bilibili)，
> 可组成「元数据 + 音频」**全链路国产化**的播放方案，绕开 GFW 对 Spotify 的干扰。

## 这是什么

Spotube v5 起把音乐能力插件化。本仓库是一个 **元数据（METADATA）插件**：
负责 搜索 / 歌曲 / 专辑 / 歌手 / 歌单 / 首页 等目录信息，本身**不提供音频**。
音频由单独的音源插件（如 B 站插件）负责。二者可同时启用、各司其职。

- 目标主源：**网易云音乐**（可扩展 QQ 音乐 / 酷我 作为备源）
- 插件能力声明：`abilities = ["METADATA"]`
- 接口版本：`plugin_interfaces:0.2.1`，manifest `apiVersion = "0.2.0"`

## 架构

```
Spotube UI
  ├── [本插件] CN Metadata  (abilities=[METADATA])
  │     └─ 搜索/专辑/歌手/歌单/首页 → 国内平台接口
  └── [现有] Bilibili Audio (abilities=[AUDIO])
        └─ track(title/artists/duration) → B 站站内匹配 → 音频流
```

## 状态

- [x] 平台可行性分析 → `docs/metadata-plugin-platform-analysis.zh-CN.md`
- [x] 路线图（P0 / P1 / P2）→ `docs/roadmap.zh-CN.md`
- [x] P0：工程骨架 + 网易云只读（搜索 / 歌曲 / 专辑 / 歌手 / 歌单）——**代码完成，本地构建通过（v0.1.0）**
- [x] P1：首页推荐 / 扫码登录 / 「我的歌单」——**代码完成，本地构建通过（v0.2.0）**
- [x] P2：收藏写（喜欢 / 专辑 / 歌手 / 歌单订阅）+ 歌单 CRUD（建 / 删 / 加歌 / 移歌）——**v0.3.0**；歌单改名与多源兜底暂未支持

> P0 版本已能编译出 `plugin-production.smplug`。元数据走网易云明文 `api` 接口（搜索/详情均可匿名使用），
> 与 B 站音频插件组合即可完成「搜索 → 点歌 → 播放」。

## 构建（需要 JDK 21）

```bash
./gradlew packageProductionPlugin
# 产物：spotube_plugin_cn_metadata/build/distributions/plugin-production.smplug
```

Windows 无工具链时可跑 `scripts/setup-build.ps1`（从镜像拉 JDK/Gradle）。

## 安装

把生成的 `.smplug` 在 Spotube 的插件页安装；或在仓库公开并加上 topic
`spotube-zipline-plugin` 后，从 App 内「可用插件」安装。

## ⚠️ 使用声明

- 本插件使用**非官方逆向接口**，涉及平台版权内容，**仅限个人学习、技术研究与日常试听**。
- **严禁商业用途与内容再分发**。
- 不内置任何账号、Cookie、token 或中转地址；登录由使用者本人于本机完成，**账号风控风险自负**。
- 接口随平台改版可能失效，插件会尽力降级但不作可用性保证。

## 参考

- Spotube 插件文档：https://docs.spotube.cc/developing-plugins/metadata-apis/
- 可行性分析：`docs/metadata-plugin-platform-analysis.zh-CN.md`

## License

AGPL-3.0-or-later
