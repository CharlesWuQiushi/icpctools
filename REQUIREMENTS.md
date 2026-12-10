# 校赛气球工具依赖

## Windows 运行环境

- **Windows x64**。校赛启动器使用 Windows x64 的 SWT 库。
- **64 位 Java 17 或更新版本**。命令行应能运行 `java -version`。校赛版在 Java 25 上验证过。
- **思源黑体 Medium**。预览和打印使用版式指定的字体。可以安装字体，也可以把 `SourceHanSansSC-Medium.otf` 放在 `custom-label/assets/`，然后在 `custom-label/local.properties` 中写入 `font.file=assets/SourceHanSansSC-Medium.otf`。

## 从源码构建

1. 安装 64 位 JDK 17 或更新版本，让命令行可以运行 `java -version` 和 `javac -version`。
2. 从 [ICPC Tools v2.7.1470](https://github.com/icpctools/icpctools/releases/tag/v2.7.1470) 下载 `balloonUtil-2.7.1470.zip`，解压到仓库根目录的 `v2.7.1470/`，确认存在 `v2.7.1470/lib/contestModel.jar`。
3. 在仓库根目录用 PowerShell 执行以下命令。构建产物会写入 `custom-output/lib/`。

   ```powershell
   .\build-custom.ps1
   .\run-custom.bat
   ```

可运行 `./test-custom.ps1` 做离线检查，或运行 `./preview-label.ps1` 生成样张预览。

## 连接比赛和打印

- **比赛数据**。在连接窗口填写可访问的 Contest API 地址和有比赛读取权限的账号。连接 DOMjudge 时，队伍的 `Location` 用于打印座位号。也可以选择本地 Event Feed 做离线演练。
- **实机打印**。安装标签机的 Windows 驱动，将纸张设为宽 40 mm、长 60 mm，按实际标签间隙测纸，再在 **Print → Configure Printer** 选择打印队列。
- **分发运行包**。保留 `run-custom.bat`、`custom-output/lib/`、`custom-label/layout.properties` 和 `custom-label/logo.png` 的目录结构，并附上 `LICENSE` 和本说明。收件人配置自己的字体、打印机和比赛连接。自定义图片可以在 **Print → Choose Label Image…** 中选择。

详细用法见 [校赛气球标签说明](custom-label/README.md)。
