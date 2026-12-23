package com.wallpure.app.ui.settings

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import com.wallpure.app.AppContainer
import com.wallpure.app.BuildConfig
import com.wallpure.app.data.local.AutoWallpaperSource
import com.wallpure.app.data.local.DohMode
import com.wallpure.app.data.local.DownloadNotificationMode
import com.wallpure.app.data.local.FilenamePattern
import com.wallpure.app.data.local.ProxyType
import com.wallpure.app.data.local.ThemeMode
import com.wallpure.app.data.local.WallpaperTarget
import com.wallpure.app.data.remote.ReleaseUpdateInfo
import com.wallpure.app.service.AutoWallpaperScheduler
import com.wallpure.app.util.Formatters
import com.wallpure.app.widget.NextWallpaperWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onMessage: (String) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var apiKeyDraft by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var showApiKey by remember { mutableStateOf(false) }
    var checkingKey by remember { mutableStateOf(false) }
    var keyStatus by remember { mutableStateOf<String?>(null) }

    var proxyHostDraft by remember(settings.proxyHost) { mutableStateOf(settings.proxyHost) }
    var proxyPortDraft by remember(settings.proxyPort) { mutableStateOf(settings.proxyPort.toString()) }
    var testingNet by remember { mutableStateOf(false) }
    var netStatus by remember { mutableStateOf<String?>(null) }

    var autoQueryDraft by remember(settings.autoWallpaperQuery) { mutableStateOf(settings.autoWallpaperQuery) }
    var cacheBytes by remember { mutableLongStateOf(0L) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<ReleaseUpdateInfo?>(null) }
    var updateError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        cacheBytes = withContext(Dispatchers.IO) { dirSizeBytes(context.cacheDir) }
    }

    val dirPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
            scope.launch {
                container.settingsRepository.update { it.copy(downloadTreeUri = uri.toString()) }
                onMessage("已设置自定义下载目录")
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("设置", fontWeight = FontWeight.Bold) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. API Key card
            SettingsCard(title = "Wallhaven API 密钥", icon = Icons.Rounded.Key) {
                Text(
                    text = "配置后立即生效（无需重启），可解锁 NSFW 分级及查看个人私密收藏夹。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it.trim() },
                    label = { Text("API Key") },
                    singleLine = true,
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "显示或隐藏"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            scope.launch {
                                container.settingsRepository.update { it.copy(apiKey = apiKeyDraft) }
                                if (apiKeyDraft.isBlank()) {
                                    keyStatus = "已移除 API 密钥"
                                    return@launch
                                }
                                checkingKey = true
                                keyStatus = null
                                runCatching {
                                    container.networkProvider.getApi().getUserSettings()
                                }.onSuccess {
                                    keyStatus = "校验成功，密钥有效（每页默认 ${it.data.perPage} 张）"
                                }.onFailure {
                                    keyStatus = "校验失败：${it.localizedMessage ?: "密钥无效"}"
                                }
                                checkingKey = false
                            }
                        },
                        enabled = !checkingKey,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (checkingKey) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("保存并校验")
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wallhaven.cc/settings/account"))
                            context.startActivity(intent)
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("获取")
                    }
                }
                keyStatus?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }

            // 2. Appearance & Display
            SettingsCard(title = "外观与列表显示", icon = Icons.Rounded.Palette) {
                Text("主题模式", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { scope.launch { container.settingsRepository.update { it.copy(themeMode = mode) } } },
                            label = { Text(mode.label) }
                        )
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SwitchRow(
                        title = "动态取色（Material You）",
                        subtitle = "跟随系统壁纸提取强调色",
                        checked = settings.dynamicColor,
                        onCheckedChange = { v -> scope.launch { container.settingsRepository.update { it.copy(dynamicColor = v) } } }
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("竖屏列数", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 3).forEach { col ->
                            FilterChip(
                                selected = settings.portraitColumns == col,
                                onClick = { scope.launch { container.settingsRepository.update { it.copy(portraitColumns = col) } } },
                                label = { Text("${col}列") }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("横屏列数", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(3, 4, 5).forEach { col ->
                            FilterChip(
                                selected = settings.landscapeColumns == col,
                                onClick = { scope.launch { container.settingsRepository.update { it.copy(landscapeColumns = col) } } },
                                label = { Text("${col}列") }
                            )
                        }
                    }
                }
                SwitchRow("卡片左上角显示分辨率", null, settings.showResolutionBadge) { v ->
                    scope.launch { container.settingsRepository.update { it.copy(showResolutionBadge = v) } }
                }
                SwitchRow("卡片左上角显示文件大小", null, settings.showFileSizeBadge) { v ->
                    scope.launch { container.settingsRepository.update { it.copy(showFileSizeBadge = v) } }
                }
                SwitchRow("NSFW / Sketchy 彩色边框标注", null, settings.showNsfwBorder) { v ->
                    scope.launch { container.settingsRepository.update { it.copy(showNsfwBorder = v) } }
                }
                SwitchRow("列表卡片显示快捷下载按钮", null, settings.showQuickDownloadButton) { v ->
                    scope.launch { container.settingsRepository.update { it.copy(showQuickDownloadButton = v) } }
                }
                SwitchRow("默认屏蔽 AI 生成图", "打开列表时默认隐藏 AI 创作壁纸", settings.aiArtFilterDefault) { v ->
                    scope.launch { container.settingsRepository.update { it.copy(aiArtFilterDefault = v) } }
                }
                SwitchRow("默认仅看竖屏壁纸", "打开列表时默认仅显示竖屏壁纸", settings.defaultPortraitOnly) { v ->
                    scope.launch { container.settingsRepository.update { it.copy(defaultPortraitOnly = v) } }
                }
            }

            // 3. Download & Storage
            SettingsCard(title = "下载与存储", icon = Icons.Rounded.FolderOpen) {
                Text(
                    text = if (settings.downloadTreeUri.isBlank()) {
                        "当前目录：系统相册 Pictures/WallPure（Android 10+ 免存储权限）"
                    } else {
                        "当前目录：自定义 SAF 目录（已授权）"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { dirPickerLauncher.launch(null) }) {
                        Text("选择自定义目录")
                    }
                    if (settings.downloadTreeUri.isNotBlank()) {
                        TextButton(onClick = { scope.launch { container.settingsRepository.update { it.copy(downloadTreeUri = "") } } }) {
                            Text("恢复默认相册")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("下载通知", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DownloadNotificationMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.downloadNotificationMode == mode,
                            onClick = { scope.launch { container.settingsRepository.update { it.copy(downloadNotificationMode = mode) } } },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("命名格式", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilenamePattern.entries.forEach { p ->
                        FilterChip(
                            selected = settings.filenamePattern == p,
                            onClick = { scope.launch { container.settingsRepository.update { it.copy(filenamePattern = p) } } },
                            label = { Text(p.label) }
                        )
                    }
                }
                SwitchRow("若文件已存在则跳过下载", null, settings.skipIfExists) { v ->
                    scope.launch { container.settingsRepository.update { it.copy(skipIfExists = v) } }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("图片与分享缓存", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "当前占用：${Formatters.fileSize(cacheBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    SingletonImageLoader.get(context).memoryCache?.clear()
                                    context.cacheDir.resolve("coil_cache").deleteRecursively()
                                    context.cacheDir.resolve("shared").deleteRecursively()
                                    cacheBytes = dirSizeBytes(context.cacheDir)
                                }
                                onMessage("已清理图片缓存")
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("清理")
                    }
                }
            }

            // 4. Auto wallpaper
            SettingsCard(title = "定时自动换壁纸", icon = Icons.Rounded.AutoMode) {
                SwitchRow(
                    title = "启用自动更换",
                    subtitle = "系统后台定时低耗电自动更换",
                    checked = settings.autoWallpaperEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch {
                            container.settingsRepository.update { it.copy(autoWallpaperEnabled = enabled) }
                            AutoWallpaperScheduler.syncSchedule(
                                context,
                                enabled,
                                settings.autoWallpaperIntervalHours,
                                settings.autoWallpaperWifiOnly
                            )
                        }
                    }
                )
                Text("更换周期", style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1 to "1小时", 3 to "3小时", 6 to "6小时", 12 to "12小时", 24 to "每天").forEach { (hrs, label) ->
                        FilterChip(
                            selected = settings.autoWallpaperIntervalHours == hrs,
                            onClick = {
                                scope.launch {
                                    container.settingsRepository.update { it.copy(autoWallpaperIntervalHours = hrs) }
                                    if (settings.autoWallpaperEnabled) {
                                        AutoWallpaperScheduler.syncSchedule(context, true, hrs, settings.autoWallpaperWifiOnly)
                                    }
                                }
                            },
                            label = { Text(label) }
                        )
                    }
                }
                Text("壁纸来源", style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AutoWallpaperSource.entries.forEach { src ->
                        FilterChip(
                            selected = settings.autoWallpaperSource == src,
                            onClick = { scope.launch { container.settingsRepository.update { it.copy(autoWallpaperSource = src) } } },
                            label = { Text(src.label) }
                        )
                    }
                }
                if (settings.autoWallpaperSource == AutoWallpaperSource.CUSTOM_QUERY) {
                    OutlinedTextField(
                        value = autoQueryDraft,
                        onValueChange = { autoQueryDraft = it },
                        label = { Text("自定义英文关键词，如 landscape") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = {
                        scope.launch {
                            container.settingsRepository.update { it.copy(autoWallpaperQuery = autoQueryDraft) }
                            onMessage("已保存自动换壁纸关键词")
                        }
                    }) {
                        Text("保存关键词")
                    }
                }
                Text("应用目标", style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WallpaperTarget.entries.forEach { t ->
                        FilterChip(
                            selected = settings.autoWallpaperTarget == t,
                            onClick = { scope.launch { container.settingsRepository.update { it.copy(autoWallpaperTarget = t) } } },
                            label = { Text(t.label) }
                        )
                    }
                }
                SwitchRow("仅在 Wi-Fi 下更换", null, settings.autoWallpaperWifiOnly) { wifi ->
                    scope.launch {
                        container.settingsRepository.update { it.copy(autoWallpaperWifiOnly = wifi) }
                        if (settings.autoWallpaperEnabled) {
                            AutoWallpaperScheduler.syncSchedule(context, true, settings.autoWallpaperIntervalHours, wifi)
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        AutoWallpaperScheduler.runNow(context)
                        onMessage("已提交立即更换任务")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("立即换一张试试")
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            val manager = AppWidgetManager.getInstance(context)
                            if (manager.isRequestPinAppWidgetSupported) {
                                val provider = ComponentName(context, NextWallpaperWidgetProvider::class.java)
                                val ok = manager.requestPinAppWidget(provider, null, null)
                                if (ok) {
                                    onMessage("请在系统弹窗中确认添加到桌面")
                                } else {
                                    onMessage("请在桌面长按空白处 → 小组件中添加「WallPure 一键换壁纸」")
                                }
                            } else {
                                onMessage("当前桌面不支持快捷添加，请长按桌面空白处从「小组件」添加")
                            }
                        } else {
                            onMessage("请长按桌面空白处从「小组件」中添加「WallPure 一键换壁纸」")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("添加桌面一键换壁纸小组件")
                }
            }

            // 5. Network, Proxy & DoH
            SettingsCard(title = "网络、代理与 DoH", icon = Icons.Rounded.NetworkCheck) {
                SwitchRow("启用自定义代理", "改善国内直连 wallhaven.cc 超时或裂图", settings.proxyEnabled) { v ->
                    scope.launch { container.settingsRepository.update { it.copy(proxyEnabled = v) } }
                }
                if (settings.proxyEnabled) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProxyType.entries.forEach { t ->
                            FilterChip(
                                selected = settings.proxyType == t,
                                onClick = { scope.launch { container.settingsRepository.update { it.copy(proxyType = t) } } },
                                label = { Text(t.label) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = proxyHostDraft,
                            onValueChange = { proxyHostDraft = it.trim() },
                            label = { Text("主机 (如 127.0.0.1)") },
                            singleLine = true,
                            modifier = Modifier.weight(2f)
                        )
                        OutlinedTextField(
                            value = proxyPortDraft,
                            onValueChange = { proxyPortDraft = it.filter(Char::isDigit) },
                            label = { Text("端口") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = {
                            val port = proxyPortDraft.toIntOrNull()?.coerceIn(1, 65535) ?: 7890
                            scope.launch {
                                container.settingsRepository.update {
                                    it.copy(proxyHost = proxyHostDraft, proxyPort = port)
                                }
                                onMessage("代理配置已更新并生效")
                            }
                        }
                    ) {
                        Text("应用代理设置")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("DNS over HTTPS (DoH)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DohMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.dohMode == mode,
                            onClick = { scope.launch { container.settingsRepository.update { it.copy(dohMode = mode) } } },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            testingNet = true
                            netStatus = null
                            val res = container.networkProvider.checkConnectivity()
                            netStatus = res.message
                            testingNet = false
                        }
                    },
                    enabled = !testingNet,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (testingNet) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text("测试 Wallhaven API 连通性")
                }
                netStatus?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }

            // 6. About & Update
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("WallPure v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "无广告 · 无加壳 · 单一 Coil 3 + Telephoto 分块原图渲染引擎 · Material 3 · MediaStore 分区存储。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "壁纸内容均来自 wallhaven.cc 公开 API v1。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    checkingUpdate = true
                                    updateError = null
                                    val res = container.networkProvider.checkLatestRelease(BuildConfig.VERSION_NAME)
                                    res.onSuccess { updateInfo = it }
                                        .onFailure { updateError = it.localizedMessage ?: "检查更新失败" }
                                    checkingUpdate = false
                                }
                            },
                            enabled = !checkingUpdate,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (checkingUpdate) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                            }
                            Text("检查更新")
                        }
                        if (updateInfo?.hasUpdate == true) {
                            Button(
                                onClick = {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(updateInfo!!.releaseUrl))
                                    context.startActivity(intent)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("下载 v${updateInfo!!.latestVersion}")
                            }
                        }
                    }
                    updateError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    updateInfo?.let { info ->
                        Text(
                            text = if (info.hasUpdate) {
                                "发现新版本 v${info.latestVersion}" +
                                    if (info.releaseNotes.isNotBlank()) {
                                        "\n" + info.releaseNotes.lineSequence().take(6).joinToString("\n")
                                    } else ""
                            } else {
                                "当前已是最新版本（v${info.currentVersion}）"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (info.hasUpdate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun dirSizeBytes(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    var total = 0L
    dir.walkTopDown().forEach { f ->
        if (f.isFile) total += f.length()
    }
    return total
}
