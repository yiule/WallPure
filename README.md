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

- 无广告、无加壳、无追踪；支持浅色 / 深色 / 跟随系统与 Material You 动态取色，沉浸式边到边适配。
- **Coil 3 + Telephoto** 单一渲染管线：列表采用原始比例缩略图，详情页分块解码 4K/8K 原图缩放。
- 完整对接 Wallhaven API v1：分类、`SFW` / `Sketchy` / `NSFW`、过滤 AI 生成图、长宽比与本机分辨率一键匹配、29 色主色调筛选。
- 支持中文联想词典、高级搜索语法、长按多选批量收藏/下载、锁屏/桌面实时预览、`MediaStore` / SAF 保存、应用内 HTTP/SOCKS5 代理 + DoH、`WorkManager` 定时自动换壁纸。

构建要求：JDK 21 + Android SDK 36 (`compileSdk = 36`, `minSdk = 24`)。

```bash
cd android
./gradlew testDebugUnitTest assembleRelease
```

Release 签名密钥不提交至仓库。本地如需正式签名，请在 `android/keystore.properties` 配置 `storeFile`、`storePassword`、`keyAlias`、`keyPassword`（或使用对应环境变量 `WALLPURE_STORE_FILE` 等）。未配置时自动回退 debug 签名；GitHub Actions 仅在配置 `KEYSTORE_BASE64` 等 Secrets 后才将正式签名 APK 附加至 Release。

## Windows 桌面端 (`desktop/`)

- **Tauri 2 (Rust + React/TS)**：复用系统 WebView2，轻量常驻低占用。
- **多显示器独立壁纸**（Win32 `IDesktopWallpaper` COM 接口）：可视化多屏布局，支持单屏独立设置、全部屏幕统一应用与跨屏拼接（填充 / 适应 / 居中 / 跨屏）。
- **桌面键盘流工作台**：左侧可折叠筛选栏、响应式 2–6 列瀑布流、全屏灯箱预览（`←/→` 切图、滚轮缩放、`W` 设壁纸、`D` 下载、`S` 收藏、`I` 详情、`Space` 隐藏工具栏）。
- **系统托盘与自动轮换**：关闭窗口最小化到托盘、开机自启、定时自动更换壁纸（热门榜 / 本地书签 / 自定义关键词）。
- **网络增强**：默认自动读取 Windows 系统代理，支持手动 HTTP/SOCKS5 覆盖与连通性测试，内置 `429` 自动节流重试。
- **与 Android 互通**：共用 `shared/` 词典与预设，本地书签 JSON 格式与安卓端完全兼容。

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
