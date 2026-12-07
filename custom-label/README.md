# SUSTech 气球标签

基于 ICPC Tools Balloon Utility，保留 DOMjudge Contest API 接入、过题识别、气球记录、分组过滤、补打和送达标记。定制部分将配送通知单替换为 **40 × 60 mm 单色对折标签**，通过 Windows 打印驱动输出，不需要 Honeywell 专有 SDK。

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

## 字体和 DOMjudge 信息接口

1. 安装思源黑体 Medium。Java 可能看不到 Windows 的用户级字体，这时在 `custom-label/local.properties` 显式指定字体文件，路径使用正斜杠：

   ```properties
   font.file=C:/Users/你的用户名/AppData/Local/Microsoft/Windows/Fonts/SourceHanSansSC-Medium.otf
   ```

2. 所有信息直接取自 Balloon Utility 已维护的 ContestModel：region 使用原版 `getGroupLabel()` 返回的 group 名称，座次使用 `team.getLabel()`，姓名使用 `team.getActualDisplayName()`，题号和颜色使用 problem 字段。**没有另建 webhook、赛事客户端或独立座位表**。请在 DOMjudge 中把考场设为对应 group（例如 508），队伍 label 设为座次（例如 34），个人赛队伍显示名设为选手姓名。如果一个队伍属于多个 group，会沿用原版行为连接全部 group 名称；过长时需在赛事信息中整理为适合标签的名称。
3. 打开程序，在连接窗口选择 REST，填写实际 DOMjudge Contest API contest URL，例如 `https://judge.example/api/v4/contests/1`，在界面填写有赛事读取权限的账号。具体路径以部署版本为准。也可以选择 Disk 回放本地事件流。
4. 先关闭 Automatically print new balloons，再连接真实比赛，确认已有记录及考场过滤。原版保留的自动打印偏好可能来自之前运行。
5. 用 Print → Configure Printer 选择标签机。测试样张、预览与正式标签均使用定制布局；正式标签缺少 group/region、座次或显示名时明确报错，不猜测考场。

`local.properties`、本地 assets、日志和下载的驱动/release 已加入 Git 忽略规则，不会随源码推送。不要把 DOMjudge 密码或正式名单写入已跟踪文件。

## 修改版式

修改 `layout.properties`；每次预览或打印都会重新加载，不需要重新编译。`local.properties` 的同名设置优先。

- 页面宽、高、偏移使用 mm；文字字号使用 pt。
- `elements` 是按绘制顺序排列的元素名称。
- `element.<名称>.type` 支持 `text`、`image`、`line`。
- `x.mm`、`y.mm` 表示元素中心，`rotation` 是顺时针旋转角度；`width.mm`、`height.mm` 是旋转前的容纳区域。
- 文本支持 `{region}`（兼容别名 `{room}`）、`{seat}`、`{name}`、`{problem}`、`{color}`。超过区域时缩小字号，低于 `font.min.pt` 则报错；不默默裁切姓名。
- 图片通过 `file` 指定 PNG/JPEG 等 ImageIO 支持的格式，等比例适配区域。彩色图按黑白输出，浅色可能消失，建议准备黑白稿。
- `color.red=红` 等映射可按比赛使用的颜色名补充；未知颜色保留原值。
- 字体缺字、赛事字段缺失、未知模板字段或元素超出页面时拒绝该次打印并报错。

Logo 来自用户提供的 `2026校赛/气球标签.docx`，已把灰色改为黑色以适应热敏输出。中线两端为短标记，中央 y=24..36 mm 留白用于包裹气球棒；实际余量需根据棒径调整。下半页显示 region、座次、姓名及题号/颜色。region 与座次的目标字号为 26 pt，姓名 18 pt，题号/颜色 14 pt；根据元素区域与文字长度自动适配。

## 打印与实机验证

驱动中设置纸宽 40 mm、纸长 60 mm 和实际标签间隙，完成测纸。代码明确选择界面指定的打印队列；若驱动拒绝纸张尺寸，会报错，不缩放到 A4。`offset.x.mm`、`offset.y.mm` 用于实机校准，不改变标签尺寸。

Printed 表示任务已被系统打印接口接受，**不表示纸张已经输出或送达**。本次修正将标记时间移到任务提交成功之后；失败保持未打印，可手动补打。同一气球的待提交任务会防止重复排队。重判、已打印任务的人工撤回、缺纸后的恢复仍应按原工具流程处理，不能保证跨系统崩溃的 exactly-once 出纸。

测试页使用 `508/#34/吴秋实/A（红）` 示例。无机器时可完成编译、版式预览、字体和赛事字段校验、事件流解析测试。接机后仍需检查：驱动能否正确走纸、尺寸/方向/偏移、字迹和 Logo 清晰度、连续打印及裹棒效果。字体单字缺失会报错，复杂文字的排版仍需预览检查。

## 验证范围

`test-custom.ps1` 验证物理页面尺寸、黑白输出、折线留白、中文/颜色/赛事字段读取、缺字拒绝、长姓名拒绝、缺失 region 拒绝、图像旋转，以及通过上游 Contest API fixture 解析到标签字段的流程；同时确认找不到指定打印机时不会回退到系统默认打印机。不会提交真实打印任务。尚未连接本届真实 DOMjudge 服务，也未验证 OD280D 的实际出纸。

上游源码：<https://github.com/icpctools/icpctools>。不传 `-Dballoon.layout=...` 时保留原通知单布局；`run-custom.bat` 显式启用本目录的定制版式。
