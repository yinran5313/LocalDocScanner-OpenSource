# 拾页 V5.2.2

拾页是一款在 Android 手机上处理文档的应用，支持拍照扫描、本地 OCR、PDF 批注，以及 Word、Excel 和 PowerPoint 文件的新建与编辑。

**给扫描 PDF 加上可复制的文字**　打开「工具 → PDF 处理 → PDF 添加文字层」，选好文件和页码，处理后复核并保存副本。即使原文件已经有可复制的页码或标题，拾页也会继续识别扫描正文。

本版为 5.2.2（版本号 24），支持 Android 8.0 及以上的 ARM64 设备。[更新内容与验证范围](LocalDocScanner/docs/V5.2.2.md) 包括阅读选字、书签、OCR 校订、常用方案和文字层修复。

## 构建

JDK17、SDK35、NDK29.0.14206865、CMake3.22.1。保留仓库固定资源分卷；进入LocalDocScanner后运行：

```text
python tools/restore_binary_assets.py
python tools/download_ocr_models.py
python tools/restore_office_runtime.py
python tools/restore_sentencepiece.py
python tools/restore_v51_assets.py
gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Linux使用./gradlew。只内置medium OCR，其它模型按需下载或离线导入；恢复脚本核对来源及SHA，保留已存在且不同的本地文件。手机安装包与源码编译所用签名独立，签名密钥不进公开仓库。

## 许可

自有代码MIT，第三方保留原许可，见 [THIRD_PARTY_NOTICES](LocalDocScanner/THIRD_PARTY_NOTICES.md) 与 [Office来源](LocalDocScanner/office-engine/README.md)。新增图标取自Google Material Design Icons（Apache-2.0）；不复制商业App专有素材。
