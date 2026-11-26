package com.moyue.reader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moyue.reader.BuildConfig
import com.moyue.reader.data.Book
import com.moyue.reader.data.ImportedFont
import com.moyue.reader.data.ReaderSettings
import com.moyue.reader.util.FileUtils

@Composable
fun SettingsScreen(
    settings: ReaderSettings,
    fonts: List<ImportedFont>,
    books: List<Book>,
    storageBytes: Long,
    onSettingsChange: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onImportFont: () -> Unit,
    onDeleteFont: (ImportedFont) -> Unit,
) {
    var pendingDeleteFont by remember { mutableStateOf<ImportedFont?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("设置", style = MaterialTheme.typography.displaySmall)
            Text(
                "把阅读调成你喜欢的样子",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
        }
        item {
            SettingsSectionLabel("阅读外观")
            SettingsCard {
                ReaderPreview(settings)
                Spacer(Modifier.height(18.dp))
                ThemeModeControl(settings, onSettingsChange)
                Spacer(Modifier.height(16.dp))
                BackgroundControl(settings, onSettingsChange)
                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                Spacer(Modifier.height(12.dp))
                EyeCareControl(settings, onSettingsChange)
            }
        }
        item {
            SettingsSectionLabel("排版")
            SettingsCard {
                FontSizeControl(settings, onSettingsChange)
                Spacer(Modifier.height(10.dp))
                LineHeightControl(settings, onSettingsChange)
                Spacer(Modifier.height(4.dp))
                MarginControl(settings, onSettingsChange)
                Spacer(Modifier.height(2.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                Spacer(Modifier.height(12.dp))
                IndentControl(settings, onSettingsChange)
            }
        }
        item {
            SettingsSectionLabel("字体")
            SettingsCard {
                FontFamilyControl(
                    settings = settings,
                    fonts = fonts,
                    onChange = onSettingsChange,
                    onImportFont = onImportFont,
                    showImportedManageHint = false,
                )
                if (fonts.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    fonts.forEach { font ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(font.displayName, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    if (settings.fontId == "custom:${font.fileName}") "正在使用" else "自定义字体",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (settings.fontId == "custom:${font.fileName}")
                                        MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { pendingDeleteFont = font }) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "删除字体",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            SettingsSectionLabel("本机存储")
            SettingsCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StorageMetric("书籍", "${books.size} 本", Modifier.weight(1f))
                    StorageMetric("占用", FileUtils.formatBytes(storageBytes), Modifier.weight(1f))
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "书籍、封面、字体都保存在应用私有目录。卸载应用会一并删除，建议保留原始电子书文件。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 19.sp,
                )
            }
        }
        item {
            SettingsSectionLabel("关于Dokusho")
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(48.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text("墨", fontFamily = FontFamily.Serif, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Dokusho", style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Serif)
                        Text(
                            "版本 ${BuildConfig.VERSION_NAME} · Kotlin",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "完全离线：应用没有申请网络权限，也不包含任何联网功能。你的书和阅读记录只留在这台设备上。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 20.sp,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "支持格式：EPUB、PDF、TXT、MOBI、AZW3、FB2、DOCX、HTML、Markdown、CBZ、CBR。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                )
            }
        }
    }

    pendingDeleteFont?.let { font ->
        AlertDialog(
            onDismissRequest = { pendingDeleteFont = null },
            title = { Text("删除字体「${font.displayName}」？") },
            text = { Text("只删除导入的字体文件，不会影响书库。") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteFont(font)
                    pendingDeleteFont = null
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteFont = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        letterSpacing = 1.2.sp,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun StorageMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier,
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(3.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Serif)
        }
    }
}
