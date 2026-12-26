# Glimmer · 拾光

> 把喜欢的视频，好好收起来。

**Glimmer（拾光）** 是一个免费、无广告、不收集数据、MIT 开源的小白友好视频下载器：
粘贴分享链接（B站、抖音、快手、小红书、微博、YouTube 等上千个 yt-dlp 支持的网站）→ 自动识别 → 自动最高画质 → 自动下载 → 存进相册 / 音乐。

这是 **clean-room 重写版**：全部代码为原创并以 MIT 开源，不包含任何 GPL 许可的上游源码（原 `link-downloader` 的 GPL 版另库存档，不在本仓库）。

- **安卓（主力）**：Kotlin + Jetpack Compose（Material3）+ Python 3.13 薄引擎（Chaquopy，MIT）+ yt-dlp（Unlicense）+ FFmpeg 9.0.3（LGPL-2.1+，独立可执行，仅换封装/合并）
- **Windows（规划中，辅）**：原生 C#/.NET + WPF，复用同一个 Python 引擎（见 `docs/` 调研）
- 许可：**MIT**（见 [LICENSE](LICENSE)；第三方组件见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)）

## 现在能做什么（v0.1.0，MVP）

- 粘贴 / 从别的 App「分享 → 拾光」→ 自动解析 → 自动选最高画质（`bv*+ba/b`）→ 下载并由 FFmpeg 合并成 MP4
- 「只要声音」：只下最佳音频原样保存（m4a 等）
- 下载进度：前台服务（`dataSync`）+ 低打扰通知（约 0.7s 刷新）；任务卡支持取消、重试、打开、分享、清除
- 保存：Android 10+ 免存储权限，视频 → `Movies/Glimmer`（相册），音频 → `Music/Glimmer`，其它 → `Download/Glimmer`；暂存 → `IS_PENDING` 发布 → 删暂存
- 文件库：SQLite 记录，支持收藏筛选、打开、分享、删除（连文件一起删，带确认）
- 首页暖心问候：按 **早上 / 下午 / 傍晚 / 深夜** 四个时段显示不同问候与暖心短句（同一天固定一句）；点一下会上下浮动的汽水泡泡换下一句；设置里填了称呼会带上名字
- 外观：跟随系统 / 浅色 / 深色；**6 套配色**（汽水粉默认、薄荷青、晴空蓝、葡萄汽水、蜜桃橘、柠檬苏打），每套浅/深两版
- 首页剪贴板链接提示：从别的 App 复制链接切回拾光，输入框上方提示「剪贴板里有 xx 的链接」，点一下直接下载（只在本机判断、不上传）
- 多语言：简体中文 / 繁體中文 / English（`values` + `values-b+zh+Hant` + `values-en`，应用名 拾光 / Glimmer）
- 解析引擎显示 yt-dlp 版本；开源许可弹窗（含 FFmpeg LGPL 声明，`assets/licenses/ffmpeg-LGPL.txt`）

### v0.1.0 还没做（后续里程碑）

- B 站增强（扫码登录/Cookie、4K/HDR/杜比/8K、字幕、分 P/合集选择；yt-dlp 已能下 1080P 及以下）
- 抖音图文/实况、小红书图文、微博多视频、合集展开等平台特化
- 通用网页嗅探（WebView 隐藏嗅探 + 反检测 + 过盾，见 `docs/`）、网盘 / Telegram / BT（后续用宽松许可库或自写补）
- 导出关键帧 / 导出音频（自写 Kotlin）
- 应用内更新（GitHub `latest.json` + 国内镜像）、小拾（可选 AI 助手）
- 霞鹜文楷标题字体（OFL，注意 RFN 改名）、开屏动画、背景图、R8 + Baseline Profile、Windows 客户端

## 构建（Android）

需要 JDK 17+（本项目用 JDK 23）、Android SDK（platform 37 / build-tools 36.0.0）、Python 3.13（Chaquopy 打包时用）。

```bat
cd android
gradlew.bat :app:assembleDebug
gradlew.bat :app:testDebugUnitTest
gradlew.bat :app:assembleRelease
```

- AGP 不接受中文工程路径：如果仓库路径含中文，建一个纯英文目录联接再在联接点里构建：
  `mklink /J D:\glimmer-work <仓库路径>` → `cd /d D:\glimmer-work\android`。
- `android/local.properties`（不进 Git）：
  ```properties
  sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk
  chaquopy.buildPython=C\:\\Users\\<you>\\Python313\\python.exe
  ```
- 正式签名：`签名密钥/keystore.properties`（`storeFile` / `storePassword` / `keyAlias` / `keyPassword`）放在仓库根目录，**不入库**。
- 构建镜像：`settings.gradle.kts` 用阿里云 Maven 镜像、Gradle wrapper 用华为云镜像；Chaquopy pip 可用 `PIP_INDEX_URL` 指到腾讯云镜像。

## 目录

```
android/                                    Android 工程（包名 app.glimmer.downloader，minSdk 26 / target 36）
  app/src/main/java/app/glimmer/downloader/
    AppController.kt / Engine.kt            下载队列 + Chaquopy 薄桥（解析/下载/轮询）
    DownloadService.kt                      前台服务（dataSync）进度通知
    MediaStoreSaver.kt / LibraryDb.kt       发布到媒体库 / SQLite 文件库
    Greetings.kt / LinkRules.kt             时段问候 / 链接规则（纯 Kotlin，可单测）
    ui/                                     首页 / 文件 / 设置 / 组件 / 主题（6 套配色）
  app/src/main/python/engine/               自写 Python 薄引擎（MIT）：yt_dlp 封装
  app/src/main/jniLibs/arm64-v8a/libffmpeg.so  FFmpeg 9.0.3 LGPL 独立可执行（仅换封装/合并）
  app/src/test/                             JVM 单测
tools/                                      发版工具（后续）
docs/                                       调研/设计笔记（后续）
update/latest.json                          更新清单（后续，GitHub 托管 + 国内镜像）
```

## 许可与声明

- 本项目整体以 **MIT** 许可开源（见 `LICENSE`）；第三方组件许可见 `THIRD_PARTY_NOTICES.md`。
- FFmpeg 作为独立可执行文件以 LGPL-2.1+ 随包提供（不启用 GPL 组件），声明全文见 `android/app/src/main/assets/licenses/ffmpeg-LGPL.txt`。
- 仅供个人学习、研究与备份本人依法享有权利或已获授权的内容；不支持 DRM 内容；各平台名称与图标为其各自商标，仅用于标识对应平台。
