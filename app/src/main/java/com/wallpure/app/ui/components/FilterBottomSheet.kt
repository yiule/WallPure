package com.wallpure.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.wallpure.app.data.model.SearchFilter
import com.wallpure.app.data.model.SortOrder
import com.wallpure.app.data.model.TopRange
import com.wallpure.app.data.model.WallhavenColors
import com.wallpure.app.data.model.WallhavenRatios
import com.wallpure.app.data.model.WallhavenResolutions
import com.wallpure.app.data.model.WallpaperSorting
import com.wallpure.app.util.Formatters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterBottomSheet(
    currentFilter: SearchFilter,
    hasApiKey: Boolean,
    onApply: (SearchFilter) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val dm = context.resources.displayMetrics
    val deviceResolution = remember(dm.widthPixels, dm.heightPixels) {
        "${dm.widthPixels}x${dm.heightPixels}"
    }

    var draft by remember(currentFilter) { mutableStateOf(currentFilter) }
    var exactMode by remember(currentFilter) { mutableStateOf(currentFilter.resolutions.isNotBlank()) }
    var customResText by remember(currentFilter) {
        mutableStateOf(currentFilter.resolutions.ifBlank { currentFilter.atleast })
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Fixed header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "筛选条件",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(
                    onClick = {
                        draft = SearchFilter(query = currentFilter.query, sorting = draft.sorting)
                        customResText = ""
                        exactMode = false
                    }
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("重置")
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Scrollable middle content
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
            // Categories
            SectionTitle("分类")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = draft.general,
                    onClick = { draft = draft.copy(general = !draft.general) },
                    label = { Text("常规") }
                )
                FilterChip(
                    selected = draft.anime,
                    onClick = { draft = draft.copy(anime = !draft.anime) },
                    label = { Text("动漫") }
                )
                FilterChip(
                    selected = draft.people,
                    onClick = { draft = draft.copy(people = !draft.people) },
                    label = { Text("人物") }
                )
            }

            // Purity
            SectionTitle("内容分级")
            val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = draft.sfw,
                    onClick = { draft = draft.copy(sfw = !draft.sfw) },
                    label = { Text("SFW") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF22C55E).copy(alpha = if (isDarkSurface) 0.24f else 0.16f),
                        selectedLabelColor = if (isDarkSurface) Color(0xFF86EFAC) else Color(0xFF15803D)
                    )
                )
                FilterChip(
                    selected = draft.sketchy,
                    onClick = { draft = draft.copy(sketchy = !draft.sketchy) },
                    label = { Text("Sketchy") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFFF59E0B).copy(alpha = if (isDarkSurface) 0.24f else 0.16f),
                        selectedLabelColor = if (isDarkSurface) Color(0xFFFCD34D) else Color(0xFFB45309)
                    )
                )
                FilterChip(
                    selected = draft.nsfw && hasApiKey,
                    enabled = hasApiKey,
                    onClick = { draft = draft.copy(nsfw = !draft.nsfw) },
                    leadingIcon = if (!hasApiKey) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    } else null,
                    label = { Text("NSFW") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFFEF4444).copy(alpha = if (isDarkSurface) 0.24f else 0.16f),
                        selectedLabelColor = if (isDarkSurface) Color(0xFFFCA5A5) else Color(0xFFB91C1C)
                    )
                )
            }
            if (!hasApiKey) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "在「设置」中配置 API Key 后可启用 NSFW",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // AI Art Filter
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .clickable { draft = draft.copy(aiArtFilter = !draft.aiArtFilter) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("过滤 AI 生成图片", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(
                        "隐藏标记为 AI 创作的壁纸",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = draft.aiArtFilter,
                    onCheckedChange = { draft = draft.copy(aiArtFilter = it) }
                )
            }

            // Sorting & order
            SectionTitle("排序方式")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                WallpaperSorting.entries.forEach { sort ->
                    FilterChip(
                        selected = draft.sorting == sort,
                        onClick = { draft = draft.copy(sorting = sort) },
                        label = { Text(sort.label) }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SortOrder.entries.forEachIndexed { index, order ->
                    SegmentedButton(
                        selected = draft.order == order,
                        onClick = { draft = draft.copy(order = order) },
                        shape = SegmentedButtonDefaults.itemShape(index, SortOrder.entries.size)
                    ) {
                        Text(order.label)
                    }
                }
            }

            if (draft.sorting == WallpaperSorting.TOPLIST) {
                SectionTitle("榜单时间范围")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TopRange.entries.forEach { range ->
                        FilterChip(
                            selected = draft.topRange == range,
                            onClick = { draft = draft.copy(topRange = range) },
                            label = { Text(range.label) }
                        )
                    }
                }
            }

            // Aspect ratios
            SectionTitle("长宽比")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                WallhavenRatios.PRESETS.forEach { (value, label) ->
                    val selected = value in draft.ratios
                    FilterChip(
                        selected = selected,
                        onClick = {
                            val next = if (selected) draft.ratios - value else draft.ratios + value
                            draft = draft.copy(ratios = next)
                        },
                        label = { Text(label) }
                    )
                }
            }

            // Resolution filter
            SectionTitle("分辨率")
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !exactMode,
                    onClick = { exactMode = false },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) {
                    Text("最小分辨率 (≥)")
                }
                SegmentedButton(
                    selected = exactMode,
                    onClick = { exactMode = true },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) {
                    Text("精确分辨率 (=)")
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = customResText,
                onValueChange = { customResText = it.replace(" ", "") },
                label = { Text("自定义分辨率，例如 1080x2400") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                trailingIcon = {
                    if (customResText.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "清空",
                            modifier = Modifier.clickable { customResText = "" }
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { customResText = deviceResolution },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("一键匹配本机分辨率（$deviceResolution）")
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                (WallhavenResolutions.MOBILE_PRESETS + WallhavenResolutions.DESKTOP_PRESETS).forEach { res ->
                    FilterChip(
                        selected = customResText == res,
                        onClick = { customResText = if (customResText == res) "" else res },
                        label = { Text(res) }
                    )
                }
            }

            // 29-color palette
            SectionTitle("主色调筛选（29 色）")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Clear color chip
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(
                            width = if (draft.colorHex.isNullOrBlank()) 2.dp else 1.dp,
                            color = if (draft.colorHex.isNullOrBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                        .clickable { draft = draft.copy(colorHex = null) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "不限颜色",
                        modifier = Modifier.size(16.dp)
                    )
                }
                WallhavenColors.ALL.forEach { hex ->
                    val isSelected = draft.colorHex.equals(hex, ignoreCase = true)
                    val swatch = Formatters.parseHexColor(hex)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f),
                                shape = CircleShape
                            )
                            .clickable { draft = draft.copy(colorHex = if (isSelected) null else hex) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            val checkTint = if (hex in listOf("ffffff", "cccccc", "ffff00", "ffcc33")) Color.Black else Color.White
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "已选颜色",
                                tint = checkTint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            }

            // Pinned footer CTA
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Button(
                    onClick = {
                        val cleanedRes = customResText.trim()
                        val finalized = if (exactMode) {
                            draft.copy(resolutions = cleanedRes, atleast = "")
                        } else {
                            draft.copy(atleast = cleanedRes, resolutions = "")
                        }
                        onApply(finalized)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("应用筛选")
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Spacer(Modifier.height(16.dp))
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold
    )
    Spacer(Modifier.height(8.dp))
}
