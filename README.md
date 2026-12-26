# LiteFile

仿 MT 管理器 / NP 管理器风格的轻量级 Android 左右双栏文件管理器，使用 Kotlin + Jetpack Compose + Material 3 开发，无广告、无多余功能。

## 主要功能

- **左右双栏独立浏览**：50/50 竖向分栏，独立路径、独立列表滚动位置、独立多选状态；顶栏居中显示当前活动栏路径、数量与磁盘空间，右上角 `⋮` 折叠筛选与切换活动栏操作。
- **MT / NP 经典交互**：
  - 顶部 `..` 返回上级目录；
  - 点击条目（含左侧图标区域）直接打开文件夹或预览文件，**左滑逐项切换选择、右滑两次区间多选**（带阻尼回弹与触感反馈），也支持长按选择；返回上级目录时恢复此前的列表滚动位置；
  - 长按条目弹出操作菜单（复制到另一侧 / 移动到另一侧 / 重命名 / 删除 / 多选 / 内置预览 / 系统打开 / 分享 / 属性）；
  - 跨栏一键复制与移动，支持同名冲突处理（自动重命名 / 覆盖或合并文件夹 / 跳过 + 应用到全部）和实时进度条（可取消）。
- **基础管理功能**：新建文件夹/文件、重命名、递归删除（防止符号链接误删）、**ZIP 压缩与解压**（支持多选打包、解压到同名文件夹/当前目录/另一侧目录、中文文件名 UTF-8/GBK 自动回退、防 Zip Slip 越界保护、同名冲突处理与实时进度）、路径跳转与常用目录书签、同步另一栏路径、当前目录即时筛选、排序（名称自然序 / 时间 / 大小 / 类型 + 升降序，文件夹始终置顶）、显示/隐藏点文件、属性统计、通过 `FileProvider` 系统打开和分享。
- **常用文件类型只读预览**（仅预览，不支持编辑）：
  - **图片**（jpg/jpeg/png/gif/webp/bmp/heic/heif/ico）：列表直接显示图片缩略图（异步解码与内存缓存、自动处理 EXIF 方向），点击可全屏大图预览，支持双指缩放、双击放大、拖拽查看、分享与系统打开。
  - **文本 / 代码 / 配置**（txt/log/md/json/xml/yml/ini/kt/java/py/js/html/css 等）：等宽只读浏览、支持划选与一键复制全文（≤ 512 KB）。
  - **PDF**：基于系统 `PdfRenderer` 逐页渲染浏览。
  - **音频**（mp3/flac/wav/aac/ogg/m4a/opus 等）：播放/暂停与进度拖动。
  - **视频**（mp4/mkv/avi/mov/webm 等）：内置播放器预览。
  - **压缩包 / APK**（zip/jar/apk/apks/xapk）：只读查看内部目录与文件列表（最多前 500 项）。
  - 所有预览窗口右上角均提供**分享**与**使用系统应用打开**。
- **外观与适配**：跟随系统 / 浅色 / 深色三档切换；兼容 Android 8.0+（`minSdk = 26`，`targetSdk = 36`，`compileSdk = 37`）。

## 构建与测试

```bash
export JAVA_HOME="D:/AAA-Tools/jdk21"
export ANDROID_HOME="D:/AAA-Tools/android-sdk"
export GRADLE_USER_HOME="D:/AAA-Tools/gradle/.gradle"

# 运行单元测试并构建 Debug APK
gradle testDebugUnitTest assembleDebug

# 构建签名 Release APK（需本地 keystore.properties 与密钥文件，均已被 .gitignore 排除）
gradle assembleRelease
```

产物路径：
- Debug：`app/build/outputs/apk/debug/app-debug.apk`
- Release：`app/build/outputs/apk/release/app-release.apk`

## 说明

- Android 11+ 首次启动需要授予「所有文件访问权限」（`MANAGE_EXTERNAL_STORAGE`）。
- 受 Android 系统沙盒限制，非 Root / Shizuku 环境下 `Android/data`、`Android/obb` 目录可能无法读取，应用会友好提示而非崩溃。

## License

[![License: MITNC-1.1](https://img.shields.io/badge/License-MITNC--1.1-red.svg)](https://github.com/the-shop/mitnc/blob/v1.1/LICENSE)

Licensed under the [MIT + No Capture License (MITNC-1.1)](LICENSE) (`LicenseRef-MITNC-1.1`).
