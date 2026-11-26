# Dokusho · 离线阅读器

一款用 Kotlin + Jetpack Compose 写的 Android 本地阅读器。没有网络权限，没有账号，没有广告，书籍、字体和阅读记录全部保存在手机应用私有目录。

- 包名：`com.moyue.reader`
- 版本：`1.1.0`
- 最低系统：Android 8.0（API 26）
- 目标系统：Android 15（API 35）
- 安装包：`app/build/outputs/apk/release/app-release.apk`

## 功能

- **书柜**：自适应网格书封、最近阅读、收藏、按最近/导入时间/书名排序、书名与作者筛选。
- **导入**：系统文件选择器多选导入；也支持从文件管理器“用其他应用打开”直接导入。
- **检索**：跨书库搜索书名、作者和正文；结果带上下文摘要，点击跳到对应章节或 PDF 页码。阅读器内还有“本书搜索”。
- **阅读**：
  - EPUB / TXT / HTML / FB2 / DOCX / MOBI / AZW3 / Markdown 流式排版，支持目录、章节切换、阅读进度保存。
  - CBZ / CBR 漫画按页阅读，支持封面、目录、进度和书签。
  - PDF 使用系统 `PdfRenderer` 分页渲染，支持页码滑块、上一页/下一页、夜间反色。
- **书签**：在阅读器顶部一键添加/删除；目录面板中“书签”标签可跳转、删除，位置和滚动比例都会保存。
- **朗读**：调用系统 TTS 朗读当前章节/PDF 页，自动续读下一章；漫画不显示朗读按钮。
- **排版**：字号 14–34、行距、页边距、首行缩进、宋体/黑体/等宽字体、导入自定义字体。
- **外观**：纸白、米黄、豆绿、浅灰、深夜、纯黑，以及“跟随系统”；护眼模式会柔化纸张颜色并叠加暖色滤光。
- **夜间模式**：浅色 / 深色 / 跟随系统；阅读背景也可以单独设为跟随系统。
- **隐私**：Manifest 中没有 `INTERNET` 权限，也没有任何联网代码。

## 支持格式

| 格式 | 支持内容 | 说明 |
| --- | --- | --- |
| EPUB | 元数据、封面、目录、正文、图片、章节内链 | 不支持带 DRM 的 EPUB |
| PDF | 页数、封面、分页阅读、文字检索 | 文字索引最多 250 页；扫描版没有文字层；暂不支持缩放 |
| TXT | UTF-8 / UTF-16 / GB18030 / Big5 自动识别、章节识别 | 无章节标题时按长度分段 |
| HTML | 正文、标题分段 | 单文件 HTML 中的外链图片不会导入 |
| FB2 | 元数据、章节、封面、内嵌图片 | — |
| DOCX | 标题、段落、章节 | 图片和复杂表格暂不渲染 |
| MOBI / AZW3 | 元数据、PalmDOC 压缩或未压缩正文、分页符分章 | 不支持 Huff/CDIC 压缩与 DRM |
| Markdown | 标题、段落、列表、引用、粗体/斜体、代码块 | 图片不导入 |
| CBZ / CBR | 漫画图片、封面、按页目录、进度、书签 | CBR 使用 junrar；加密 RAR 不支持 |

## 构建

需要 JDK 17、Android SDK 35、Gradle 8.9（仓库自带 Wrapper）。

```bash
cd DokushoReader
./gradlew :app:assembleDebug
# 或签名发布包
./gradlew :app:assembleRelease
```

用 Android Studio 打开根目录也可以直接运行。

### ARM64 Linux 构建说明

Android 官方 SDK 的 `aapt2` / `zipalign` 只提供 x86_64 版本。如果在 ARM64 Linux（例如手机上的 Ubuntu proot）构建，需要准备 ARM64 版构建工具，并在 `gradle.properties` 中加入：

```properties
android.aapt2FromMavenOverride=/path/to/arm64/build-tools/aapt2
```

普通 x86_64 电脑不需要这一行。

### 签名

仓库附带自签名发布密钥：

- Keystore：`keystore/moyue-release.jks`
- Alias：`moyue`
- 密码：见 `keystore/keystore.properties`

正式公开源码前请删除或替换这个密钥。后续升级安装必须使用同一签名。

## 源码结构

```text
app/src/main/java/com/moyue/reader/
├── MainActivity.kt             入口
├── MoyueApp.kt                 Application，初始化 PDFBox
├── data/                       模型、SQLite、设置、书库仓库
├── format/                     EPUB/PDF/TXT/MOBI/FB2/DOCX/CBZ/CBR 等解析
├── ui/                         书柜、检索、设置、阅读器、PDF 视图
│   └── theme/                  Material3 主题
└── util/                       文件工具
app/src/test/                   格式解析单元测试与样本
```

## 测试

```bash
./gradlew :app:testDebugUnitTest
```

当前覆盖 EPUB（元数据/目录/封面/图片/内链）、GBK TXT、MOBI（PalmDOC 未压缩/PalmDOC 解压路径）、FB2、DOCX、CBZ。样本位于 `app/src/test/resources/samples/`。

## 已知限制

- 带 DRM 的电子书无法导入。
- 部分 AZW3 使用 Huff/CDIC 压缩，会提示先转换为 EPUB。
- PDF 按页渲染，不支持双指缩放和重排；扫描版 PDF 只能阅读，不能全文检索。
- DOCX 只提取文字和标题层级，不渲染图片、表格样式。
- 漫画按图片逐页纵向显示，不支持双页拼图、右到左翻页或缩放。
- 流式格式采用纵向滚动阅读，没有仿真翻页动画。
- 朗读使用手机里的系统 TTS 引擎；是否完全离线取决于系统语音包，应用本身没有网络权限。
- 所有数据只存在本机；卸载应用会删除书库和字体，请保留原始文件。

## 许可证

MIT。第三方组件许可见 `NOTICE.md`。
