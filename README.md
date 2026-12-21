# WallPure

纯净、轻量、无广告的 **Wallhaven** 非官方 Android 客户端，基于 Kotlin、Jetpack Compose 与 Material 3 从零编写，Release 包体约 **2.18 MB**。

## 主要特性

- **纯净现代 UI**：无广告、无加壳、无追踪；支持浅色 / 深色 / 跟随系统与 Material You 动态取色，沉浸式边到边状态栏与导航栏适配，目标系统 `targetSdk 36`。
- **原图分块渲染**：统一使用 **Coil 3 + Telephoto** 图片管线。列表优先加载 `thumbs.original` 保持原始比例不模糊裁切，详情页复用列表缓存秒开，放大浏览 4K/8K 原图时按需分块解码避免 OOM。
- **Wallhaven API v1 深度支持**：
  - 分类（常规 / 动漫 / 人物）与内容分级（`SFW` / `Sketchy` / `NSFW`）
  - 过滤 AI 生成图片（`ai_art_filter`）
  - 服务端长宽比过滤（含一键「仅竖屏」）、最小/精确分辨率与**一键匹配本机分辨率**
  - 29 色主色调筛选
  - 在设置中配置 API Key 后即时生效（无需重启），解锁 `NSFW` 与私密收藏夹
- **高效搜图与批量管理**：内置常用**中文→英文标签离线联想词典**（140 条常用词），支持 `-排除词`、`+必含词`、`@作者`、`type:png`、`like:id` 等高级语法；支持长按多选批量收藏与批量下载。
- **预览、下载与自动化**：
  - 详情页左右滑页、幻灯片播放，**模拟锁屏时钟与桌面图标预览**后设为桌面 / 锁屏
  - 默认通过 `MediaStore` 保存至 `Pictures/WallPure`（Android 10+ 免存储权限），支持 SAF 自定义目录、命名格式与已存在跳过
  - 基于 `WorkManager` 的定时自动换壁纸（周期、仅 Wi-Fi、书签 / 热门 / 自定义关键词）
- **网络增强与限流保护**：内置应用内 **HTTP / SOCKS5 代理**、**DoH**（Cloudflare / 阿里 DNS / Google）、连通性检测，以及 `429` 自动节流重试。

## 环境要求与本地构建

- JDK 21
- Android SDK 36 (`compileSdk = 36`, `minSdk = 24`)

```bash
./gradlew testDebugUnitTest assembleRelease
```

输出 APK 位于：`app/build/outputs/apk/release/app-release.apk`。

### Release 签名配置

仓库不包含任何签名密钥或密码。未配置正式签名时，`assembleRelease` 会自动回退为 debug 签名。

如需使用正式密钥签名，请在项目根目录创建被 `.gitignore` 忽略的 `keystore.properties`：

```properties
storeFile=app/your-release.jks
storePassword=your_store_password
keyAlias=your_key_alias
keyPassword=your_key_password
```

或通过环境变量传入：

- `WALLPURE_STORE_FILE`
- `WALLPURE_STORE_PASSWORD`
- `WALLPURE_KEY_ALIAS`
- `WALLPURE_KEY_PASSWORD`

在 GitHub Actions 中若需自动签名发布，可在仓库 **Settings → Secrets and variables → Actions** 配置：

- `KEYSTORE_BASE64`（密钥文件 Base64 编码）
- `WALLPURE_STORE_PASSWORD`
- `WALLPURE_KEY_ALIAS`
- `WALLPURE_KEY_PASSWORD`

## 免责声明

WallPure 为非官方第三方开源客户端，所有壁纸内容与接口数据均来自 [wallhaven.cc](https://wallhaven.cc) 公开 API v1，本项目不存储或分发任何壁纸资源。

## License

[MIT License](LICENSE)
