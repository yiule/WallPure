# WallPure

纯净、轻量、无广告的 **Wallhaven** 非官方双端开源客户端（**Android** + **Windows**），采用 Monorepo 管理并共享核心标签词典与预设数据。

## 仓库结构

```text
WallPure/
├── shared/                  # 双端共享数据（中文联想词典、29 色板、比例与分辨率预设）
│   ├── tag-dictionary.json
│   └── wallhaven-presets.json
├── android/                 # Android 客户端（Kotlin + Jetpack Compose + Material 3，约 2.18 MB）
├── desktop/                 # Windows 桌面端（Tauri 2 + Rust + React/TS）
└── .github/workflows/
    ├── android.yml          # Android 自动测试与打包
    └── desktop.yml          # Windows 安装包与绿色便携版自动构建
```

## Android 客户端 (`android/`)

- **现代微沉浸首页**：`4dp` 极窄边距与微圆角瀑布流，单行 `48dp` 半透明顶栏与快捷筛选胶囊条（下滑自动隐藏），3 标签悬浮胶囊底栏（探索 / 搜索 / 收藏）。
- 无广告、无加壳、无追踪；支持浅色 / 深色 / 跟随系统与 Material You 动态取色，沉浸式边到边适配。
- **Coil 3 + Telephoto** 单一渲染管线：列表采用原始比例缩略图，详情页分块解码 4K/8K 原图缩放，支持**下拉手势平滑关闭**。
- 完整对接 Wallhaven API v1：分类、`SFW` / `Sketchy` / `NSFW`、过滤 AI 生成图、长宽比与本机分辨率一键匹配、29 色主色调筛选。
- 支持中文联想词典（约 200 条常见风格/游戏/动漫/摄影词）、高级搜索语法、长按多选批量收藏/下载、锁屏/桌面实时预览、`MediaStore` / SAF 保存、应用内 HTTP/SOCKS5 代理 + DoH、`WorkManager` 定时自动换壁纸（含**仅 Wi-Fi** 开关）、**桌面一键换壁纸小组件**及 GitHub Releases 版本更新检查。

构建要求：JDK 21 + Android SDK 36 (`compileSdk = 36`, `minSdk = 24`)。

```bash
cd android
./gradlew testDebugUnitTest assembleRelease
```

Release 签名密钥不提交至仓库。本地如需正式签名，请在 `android/keystore.properties` 配置 `storeFile`、`storePassword`、`keyAlias`、`keyPassword`（或使用对应环境变量 `WALLPURE_STORE_FILE` 等）。未配置时自动回退 debug 签名；GitHub Actions 仅在配置 `KEYSTORE_BASE64` 等 Secrets 后才将正式签名 APK 附加至 Release。

## Windows 桌面端 (`desktop/`)

- **Tauri 2 (Rust + React/TS)**：复用系统 WebView2，无边框自定义顶栏 + Win11 深色边框与圆角适配，强制单实例运行（重复启动自动唤醒已有窗口）。
- **全屏沉浸画廊**：极细暗色悬浮自动淡出滚动条、默认收起的悬浮毛玻璃筛选抽屉（零重排）、无底边毛玻璃弱化顶栏、纯享模式与空格快速预览、卡片暗角渐变与悬停微放大。
- **高频效率工具**：筛选方案预设一键切换、全局标签/作者屏蔽黑名单（请求层面自动排除）、详情页标签 `Shift` 追加 / `Alt` 排除 / 右键永久屏蔽、**批量下载并发队列与进度浮窗**（支持中途取消）、内置 GitHub Releases 版本更新检测。
- **多显示器独立壁纸**（Win32 `IDesktopWallpaper` COM 接口）：可视化多屏布局，支持单屏独立设置、全部屏幕统一应用与跨屏拼接（填充 / 适应 / 居中 / 跨屏），**按显示器独立规则自动换壁纸**（自动识别横屏/竖屏方向），右键可直接复制原图到剪贴板。
- **WebDAV 零后端云同步**：兼容坚果云、群晖、OpenList 等标准 WebDAV 服务，一键双向合并同步本地书签、筛选预设与全局屏蔽词。
- **系统托盘与自动轮换**：关闭窗口最小化到托盘、开机自启、定时自动更换壁纸（热门榜 / 本地书签 / 自定义关键词）与全局热键 `Ctrl + Alt + N` 一键换图。
- **网络与缓存增强**：`wallimg://` 本地缓存代理（300 MB 上限，设置页可一键清理），默认自动读取 Windows 系统代理，支持手动 HTTP/SOCKS5 覆盖、连通性测试与 `429` 自动节流重试。
- **与 Android 互通**：共用 `shared/` 词典与预设，本地书签 JSON 格式与安卓端完全兼容。

### 桌面端快捷键速查

| 快捷键 | 作用 |
| --- | --- |
| `Ctrl + K` | 聚焦搜索框（支持中文联想与高级语法） |
| `S` | 展开 / 收起左侧悬浮毛玻璃筛选抽屉 |
| `Tab` / `F` | 切换纯享模式（鼠标贴顶 `≤ 8px` 临时唤出顶栏） |
| `Space` | 悬停壁纸卡片时快速预览无 UI 高清大图；灯箱内隐藏/显示工具栏 |
| `Esc` | 逐层关闭快览 / 抽屉 / 退出纯享模式 |
| `Ctrl + Alt + N` | 全局快捷键：后台一键更换下一张壁纸（可在设置中关闭） |
| 灯箱内 `← / →`、`P`、`W`、`C`、`D`、`S`、`I` | 切图 / 幻灯片 / 设壁纸 / 复制原图 / 下载 / 收藏 / 详情 |

构建要求：Node.js 22+、Rust stable（Windows 推荐 MSVC + WebView2）。

```bash
cd desktop
npm install
npm test
npm run build
cargo test --manifest-path src-tauri/Cargo.toml
npx tauri build
```

## 免责声明

WallPure 为非官方第三方开源客户端，所有壁纸内容与接口数据均来自 [wallhaven.cc](https://wallhaven.cc) 公开 API v1，本项目不存储或分发任何壁纸资源。

## License

[MIT License](LICENSE)
