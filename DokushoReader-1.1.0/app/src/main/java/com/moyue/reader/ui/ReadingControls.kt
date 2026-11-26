package com.moyue.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyue.reader.data.FontOption
import com.moyue.reader.data.ImportedFont
import com.moyue.reader.data.ReadingBackground
import com.moyue.reader.data.ReaderSettings
import com.moyue.reader.data.ThemeMode
import com.moyue.reader.data.ReaderSettings as Settings

@Composable
fun ThemeModeControl(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    Column {
        Text("夜间模式", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = settings.themeMode == mode,
                    onClick = { onChange { it.copy(themeMode = mode) } },
                    label = { Text(mode.label, fontSize = 13.sp) },
                    shape = RoundedCornerShape(9.dp),
                )
            }
        }
    }
}

@Composable
fun BackgroundControl(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    Column {
        Text("阅读背景", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ReadingBackground.entries.forEach { background ->
                val selected = settings.background == background
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .then(
                                if (background == ReadingBackground.SYSTEM) {
                                    Modifier.background(
                                        Brush.linearGradient(
                                            listOf(
                                                Color(background.lightColor),
                                                Color(background.darkColor),
                                            )
                                        )
                                    )
                                } else {
                                    Modifier.background(Color(background.lightColor))
                                }
                            )
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                shape = CircleShape,
                            )
                            .clickable { onChange { it.copy(background = background) } },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = if (background == ReadingBackground.NIGHT || background == ReadingBackground.BLACK)
                                    Color.White else Color(0xFF2F5D50),
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        background.label,
                        fontSize = 10.sp,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun EyeCareControl(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("护眼模式", style = MaterialTheme.typography.titleSmall)
            Text(
                "降低蓝光、柔化纸张颜色",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = settings.eyeCare,
            onCheckedChange = { value -> onChange { it.copy(eyeCare = value) } },
        )
    }
}

@Composable
fun FontSizeControl(settings: Settings, onChange: ((Settings) -> Settings) -> Unit, compact: Boolean = false) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("字号", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("${settings.fontSize}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text("字", fontSize = (settings.fontSize).sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif)
        }
        Slider(
            value = settings.fontSize.toFloat(),
            onValueChange = { value -> onChange { it.copy(fontSize = value.toInt()) } },
            valueRange = 14f..34f,
            steps = 19,
            colors = readerSliderColors(),
        )
        if (!compact) {
            Text(
                "在正文中双指缩放不会改变字号，请在这里调整。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun LineHeightControl(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("行距", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(String.format("%.1f", settings.lineHeight), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = settings.lineHeight,
            onValueChange = { value -> onChange { it.copy(lineHeight = (value * 10).toInt() / 10f) } },
            valueRange = 1.2f..2.4f,
            steps = 11,
            colors = readerSliderColors(),
        )
    }
}

@Composable
fun MarginControl(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("页边距", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("${settings.margin} dp", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = settings.margin.toFloat(),
            onValueChange = { value -> onChange { it.copy(margin = value.toInt()) } },
            valueRange = 8f..48f,
            steps = 39,
            colors = readerSliderColors(),
        )
    }
}

@Composable
fun IndentControl(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("首行缩进", style = MaterialTheme.typography.titleSmall)
            Text(
                "中文正文每段空两格",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = settings.paragraphIndent,
            onCheckedChange = { value -> onChange { it.copy(paragraphIndent = value) } },
        )
    }
}

@Composable
fun FontFamilyControl(
    settings: Settings,
    fonts: List<ImportedFont>,
    onChange: ((Settings) -> Settings) -> Unit,
    onImportFont: () -> Unit,
    showImportedManageHint: Boolean = true,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("字体", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(
                "已导入 ${fonts.size} 个",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        val options = buildList {
            add(FontOption("serif", "宋体 / 衬线"))
            add(FontOption("sans", "黑体 / 无衬线"))
            add(FontOption("mono", "等宽"))
            fonts.forEach { add(FontOption("custom:${it.fileName}", it.displayName)) }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { option ->
                FilterChip(
                    selected = settings.fontId == option.id,
                    onClick = { onChange { it.copy(fontId = option.id) } },
                    label = { Text(option.label, fontSize = 13.sp) },
                    shape = RoundedCornerShape(9.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(onClick = onImportFont, shape = RoundedCornerShape(10.dp)) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text("导入字体")
        }
        if (showImportedManageHint && fonts.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                "自定义字体可在「设置 → 字体」中删除。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
fun ReaderPreview(settings: Settings) {
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val palette = readerPalette(settings, systemDark)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.background)
            .padding(16.dp)
    ) {
        Column {
            Text(
                "读书之乐，乐在静心。",
                color = palette.text,
                fontSize = (settings.fontSize * 0.78f).sp,
                lineHeight = (settings.fontSize * 0.78f * settings.lineHeight).sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                "纸上得来终觉浅，绝知此事要躬行。",
                color = palette.text.copy(alpha = 0.72f),
                fontSize = (settings.fontSize * 0.7f).sp,
                lineHeight = (settings.fontSize * 0.7f * settings.lineHeight).sp,
            )
        }
        if (settings.eyeCare) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(Color(0xFFFFB35C).copy(alpha = if (palette.isDark) 0.035f else 0.07f))
            )
        }
    }
}

@Composable
private fun readerSliderColors() = SliderDefaults.colors(
    thumbColor = MaterialTheme.colorScheme.primary,
    activeTrackColor = MaterialTheme.colorScheme.primary,
    inactiveTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
)
