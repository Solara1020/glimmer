# Third-Party Notices

Glimmer 自身代码以 MIT 许可发布（见 `LICENSE`）。随包/构建使用的第三方组件及许可如下（持续补充）：

| 组件 | 用途 | 许可 | 备注 |
| --- | --- | --- | --- |
| yt-dlp 2026.12.12 | 视频解析与下载核心（Python） | Unlicense | 公有领域，可自由嵌入 |
| yt-dlp-ejs 0.9.0 | YouTube JS 验证脚本（与 yt-dlp 配套） | Unlicense（含 ISC/MIT 部分） | 随 yt-dlp 版本匹配 |
| Chaquopy 17.x | 在 Android 上运行 Python | MIT | 构建插件与运行时 |
| AndroidX / Jetpack Compose / Material3 / Lifecycle / Activity / Core | 安卓界面与基础库 | Apache-2.0 | 通过 Google Maven 引入 |
| AndroidX Media3（ExoPlayer / Session / UI）1.11.2 | 内置播放器、后台播放服务与通知控制 | Apache-2.0 | 通过 Google Maven 引入 |
| AndroidX Palette 1.0.0 | 照片主题提取配色 | Apache-2.0 | 通过 Google Maven 引入 |
| Kotlin / kotlinx.coroutines | 语言与协程 | Apache-2.0 | |
| 霞鹜文楷 Lite（LXGW WenKai Lite） | 标题字体（规划引入，尚未随包） | SIL Open Font License 1.1 | 后续引入时保留字体名（RFN），子集/改名按 OFL 要求处理 |
| Hanken Grotesk | 英文与数字字体（规划引入，尚未随包） | SIL Open Font License 1.1 | |
| FFmpeg（仅 LGPL-2.1+ 构建，独立可执行文件） | 合并封装 / HDR / AV1 等特殊场景 | LGPL-2.1-or-later | 不启用 `--enable-gpl/--enable-version3/--enable-nonfree`；随包附许可与源码获取方式（M2 起引入） |
| QuickJS（MIT，规划用于 YouTube JS 运行时） | yt-dlp-ejs 运行时（`libqjs.so`） | MIT | M2 起按需引入 |
| JUnit 4 | 仅单元测试 | EPL-1.0（仅测试） | 不随 APK 分发 |

## 参考思路（未复制代码）

- **BBDown**（nilaoda/BBDown，MIT，已归档）：B 站接口链路与清晰度选流思路。
- 其他 GPL-3.0 项目（Seal、BiliDownload 等）仅参考交互与工程思路，不复制任何代码或资源。

## 说明

- 本项目为 clean-room 重写，不包含任何 GPL 许可的源代码或派生代码。
- 各平台名称与图标为其各自商标，仅用于标识对应平台；本项目与各平台无关联。
- 仅供个人学习、研究与备份本人依法享有权利或已获授权的内容；请遵守平台条款与当地法律，不支持 DRM 内容。
