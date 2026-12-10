# SUSTech 气球标签

基于 ICPC Tools Balloon Utility，支持 DOMjudge Contest API 接入、过题识别、气球记录、分组过滤和补打。校赛版通过 Windows 打印驱动输出 **40 × 60 mm 单色对折标签**。

## 文件位置

- `BalloonUtility/` 是气球工具的源码和测试。`ContestModel/` 负责读取赛事数据。
- `custom-label/` 保存标签版式、标志和使用说明。`custom-label/tools/` 提供 OD280D 编号压测脚本。
- `custom-output/` 保存构建产物、预览和本地测试文件，Git 会忽略该目录。
- 本机 DOMjudge 部署和往届资料在仓库外。打印机本地设置和字体路径放在 Git 忽略的 `custom-label/local.properties`。

## 本机运行

在仓库根目录执行：

```powershell
.\build-custom.ps1
.\test-custom.ps1
.\preview-label.ps1
.\run-custom.bat
```

构建使用 JDK 17 或更新版本，已在 Java 25 上测试。依赖来自你已有的 `v2.7.1470/lib`；原 release 不会被修改。其他电脑先从官方 release 下载该版本并解压到 `v2.7.1470`，再执行构建脚本。构建产物在 `custom-output/lib`，启动器直接运行新编译的 Balloon Utility，不经过原版自动更新脚本。

`preview-label.ps1` 生成 `custom-output/label-preview.png`，不会提交打印任务。界面中的 Print Preview 使用相同绘制代码，以 300 dpi 显示；实际打印默认 203 dpi。40 × 60 mm 在 203 dpi 下约为 320 × 480 点。

气球工具运行期间，可以用 `./build-custom.ps1 -SideBySide` 在旧版旁构建新版。下次运行 `run-custom.bat` 会选用最新的构建。

要测试 OD280D，运行 `./custom-label/tools/OD280D-test.bat`。它复用最新构建的标签版式，预览保存在 `custom-output/od280d-preview.png`。输入脚本要求的 `PRINT 张数` 后才会提交实际打印任务。

## 字体和 DOMjudge 信息接口

1. 安装思源黑体 Medium。Java 可能看不到 Windows 的用户级字体，这时在 `custom-label/local.properties` 显式指定字体文件，路径使用正斜杠：

   ```properties
   font.file=C:/Users/你的用户名/AppData/Local/Microsoft/Windows/Fonts/SourceHanSansSC-Medium.otf
   ```

2. 在 DOMjudge 中把选手姓名填到队伍名称，学校选 Affiliation，Categories 设为 Official 或 Unofficial。完整座位号独立填写在 Location，默认格式如 `506-02`。列表和小票都保留 Location 原值，`506-02`、`R506-02` 均归到考场 506。有 Display name 时优先用它。题号和颜色取自题目设置。
3. 打开程序，在连接窗口选择 Contest API，填写实际比赛的 URL，例如 `https://judge.example/api/v4/contests/1`，以及有赛事读取权限的账号。也可以选择 Event Feed 回放本地事件流。
4. 连接真实比赛后，确认已有记录和考场筛选。选中需要的小票，再点 Print 手动打印。
5. 用 Print → Configure Printer 选择标签机。样张、预览和正式标签使用同一版式。正式标签缺少 Location 或姓名时会提示补齐。

`local.properties`、本地 assets、日志和下载的驱动/release 已加入 Git 忽略规则，不会随源码推送。不要把 DOMjudge 密码或正式名单写入已跟踪文件。

## 更换小票图片

用 `run-custom.bat` 启动后，选择 **Print → Choose Label Image…**，打开 PNG 或 JPEG 图片。程序会把图片保存到本机的 `custom-label/assets/label-logo.png`，并在下一次预览、样张、正式打印和压测时使用。可用 **Print → Preview Sample Balloon** 查看效果。

**Print → Reset Label Image** 会恢复版式配置的图片。默认图片是 `custom-label/logo.png`，由 `layout.properties` 的 `element.brand.file` 指定。自定义图片沿用原来的位置和旋转角度，等比例放进原图片区域。热敏标签会以黑白输出。

## 修改版式

修改 `layout.properties`；每次预览或打印都会重新加载，不需要重新编译。`local.properties` 的同名设置优先。

- 页面宽、高、偏移使用 mm；文字字号使用 pt。
- `elements` 是按绘制顺序排列的元素名称。
- `element.<名称>.type` 支持 `text`、`image`、`line`。
- `x.mm`、`y.mm` 表示元素中心，`rotation` 是顺时针旋转角度；`width.mm`、`height.mm` 是旋转前的容纳区域。
- 文本支持 `{location}`、`{name}`、`{problem}`、`{color}`。旧版式仍可用 `{region}`（别名 `{room}`）和 `{seat}`，两者都由 Location 拆出。超过区域时缩小字号，低于 `font.min.pt` 则报错。
- 图片通过 `file` 指定 PNG/JPEG 等 ImageIO 支持的格式，等比例适配区域。彩色图按黑白输出，浅色可能消失，建议准备黑白稿。
- `color.red=红` 等映射可按比赛使用的颜色名补充；未知颜色保留原值。
- 字体缺字、赛事字段缺失、未知模板字段或元素超出页面时拒绝该次打印并报错。

Logo 来自用户提供的 `2026校赛/气球标签.docx`，已把灰色改为黑色以适应热敏输出。中线两端为短标记，中央 y=24..36 mm 留白用于包裹气球棒，实际余量需根据棒径调整。下半页显示完整座位号、姓名和题号/颜色，目标字号分别为 24、18 和 14 pt，实际字号随文字长度调整。

## 打印与实机验证

驱动中设置纸宽 40 mm、纸长 60 mm 和实际标签间隙，完成测纸。代码明确选择界面指定的打印队列；若驱动拒绝纸张尺寸，会报错，不缩放到 A4。`offset.x.mm`、`offset.y.mm` 用于实机校准，不改变标签尺寸。

打印任务提交成功后，`Printed` 列显示 `Y`，该条记录完成。提交失败的记录可手动补打。同一气球的待提交任务会防止重复排队。纸张实际输出由打印机和系统队列处理。

测试页使用 `508/#34/吴秋实/A（红）` 示例。无机器时可完成编译、版式预览、字体和赛事字段校验、事件流解析测试。接机后仍需检查：驱动能否正确走纸、尺寸/方向/偏移、字迹和 Logo 清晰度、连续打印及裹棒效果。字体单字缺失会报错，复杂文字的排版仍需预览检查。

## 验证范围

`test-custom.ps1` 验证页面尺寸、黑白输出、折线留白、中文和颜色映射、缺失 Location 的提示，以及 Contest API 到小票的完整座位号读取。测试也检查指定打印机缺失的处理。测试只做离线验证。

上游源码：<https://github.com/icpctools/icpctools>。不传 `-Dballoon.layout=...` 时保留原通知单布局；`run-custom.bat` 显式启用本目录的定制版式。
