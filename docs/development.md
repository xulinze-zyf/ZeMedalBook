# 构建与测试

## 构建

源码包含应用代码、界面、识别模型、推理库、所需许可和桌面测试。使用 PowerShell、JDK 17、Android SDK Platform 34 或以上与 Build Tools 34 或以上。设置 JAVA_HOME 和 ANDROID_HOME 后在源码目录运行以下命令。

```powershell
.\build.ps1
```

也可以手动指定工具位置。

```powershell
.\build.ps1 -JavaHome 'C:\Tools\jdk-17' -AndroidHome 'C:\Tools\android-sdk'
```

默认输出为 `build/MedalBook.apk`。脚本在首次运行时将独立签名和随机密码保存在 `keys/`。新签名无法覆盖安装发布版。维护者重建发布版时，请通过 `-SigningDir` 指向仓库外的原签名目录。请离线保管签名文件及密码。

## 实现与边界

- MainActivity 管理原生文件选择、系统相机、密钥验证和应用内 WebView。照片访问可选，旧版 Android 的读取权限范围较广，应用仅用来查询图片。未申请网络、相机、管理全部文件或通讯录权限。系统相机只取得临时文件授权。应用锁可选，使用手机支持的系统验证。到期通知由 JobScheduler 定期检查，系统调度会影响实际时间。接收开机完成权限用于重启后保留系统任务。
- Book、DeviceKey 和 Seal 管理原件、预览及加密索引。应用的数据密钥由 [Android Keystore](https://developer.android.com/privacy-and-security/keystore) 中的密钥封装。持久文件使用分块 AES-256-GCM。备份单独使用随机盐、PBKDF2-HMAC-SHA256 和 600000 次迭代。预览、导入和识别过程中会短暂使用私有临时文件，正常结束后删除，异常中断在下次打开清理。提醒调度仅单独记录日期、提醒间隔和状态，无姓名或证件号码。此实现未经过独立安全审计。
- ReaderEngine 实现文字检测、分行和 CTC 解码。Suggest 在手机本地建议字段。Android 15 或更高版本会尝试通过 [PdfRenderer.Page](https://developer.android.com/reference/android/graphics/pdf/PdfRenderer.Page) 取得 PDF 文字，无法读取时回退为图像识别。修正照片会生成预览，保留原始字节。OCR 对阴影、手写字、倾斜或复杂排版有局限。
- Word 以原生表格和段落生成纵向 A4 DOCX，版心宽 9360 twip。逐份证明材料选择附图时只取原件首页。Packet 将经过校正、遮挡、水印和压缩的页面以 JPEG 写入 PDF 或 ZIP，不保留源 PDF 的电子签名、表单或可搜索文本。
- 本地桌面检查、浏览器界面回归、独立设备测试和安装包演练的覆盖范围见 [4.4.0 验证记录](verification-4.4.0.md)。真实手机的相机、指纹、长期后台调度和厂商文件选择器仍需单独验证。应用使用打包资源和系统 WebView。较早版本的测试结果见 [4.3.3 验证记录](verification-4.3.3.md)、 [4.3.2 验证记录](verification-4.3.2.md)和 [4.3.1 验证记录](verification-4.3.1.md)。
- 清单关闭系统自动备份，并在 `res/xml/data_extraction_rules.xml` 中为 Android 12 及以上分别排除云备份和设备迁移。此举是为了避免仅复制本机加密目录却缺少原设备密钥，参见 [Android 备份规则](https://developer.android.com/identity/data/autobackup)。换机请使用可在新设备验证并解密的 HBK。
- 构建时从仓库根目录将 `LICENSE` 和 `THIRD_PARTY_NOTICES.md` 加入 APK。应用只通过固定列表读取本地许可文件，使用纯文本展示。

## 组件

完整的上游许可与文件对应关系见[第三方说明](../THIRD_PARTY_NOTICES.md)。

- [ONNX Runtime Java](https://onnxruntime.ai/docs/get-started/with-java.html) 1.22.0，来自 Maven Central 的 com.microsoft.onnxruntime:onnxruntime-android。AAR 的 SHA-256 为 04a4617a9c797cf49225595e45b5546081cb34c86ac817581141577d3b7dbfe2。MIT 许可与第三方说明见 assets 中的 onnx 文件。
- [RapidOCR](https://pypi.org/project/rapidocr-onnxruntime/1.4.4/) 1.4.4 中的中文 PP-OCRv4 移动版检测与识别 ONNX 模型，字典从识别模型元数据导出。模型来自 [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR)，参见 [模型许可说明](https://github.com/RapidAI/RapidOCR/blob/main/python/MODEL_LICENSES.md)。许可在 assets 中附带。
- 桌面测试另需 Maven 依赖 com.vaadin.external.google:android-json:0.0.20131108.vaadin1 以及 com.microsoft.onnxruntime:onnxruntime:1.22.0，分别命名为 android-json.jar 和 desktop.jar。仅测试使用，不随应用运行。

## 桌面测试

在仓库根目录执行，先将上面提到的两个测试 JAR 放在仓库根目录。BookCheck 使用测试预览回调验证数据层，Example 用 Java 绘制明确标注为虚构的样本进行 OCR 和 Word 验证。

```powershell
New-Item -ItemType Directory -Force -Path work/check,work/qa,work/v3,work/v4,work/v48,build/tests | Out-Null
$src='src/cn/local/medalbook'
$cp='android-json.jar;desktop.jar;build/tests'
javac -encoding UTF-8 -cp $cp -d build/tests "$src/Book.java" "$src/Seal.java" "$src/Word.java" "$src/ReaderEngine.java" "$src/Suggest.java" "$src/Packet.java" "$src/PhotoCheck.java" "$src/Ledger.java" "$src/PhotoIndex.java" "$src/PdfSelection.java" "$src/PdfCatalog.java" tests/PdfCatalogChecks.java tests/PdfSelectionChecks.java tests/PhotoIndexChecks.java tests/FourChecks.java tests/RepairChecks.java tests/ContinuityChecks.java tests/WorkflowChecks.java tests/SafeBackupChecks.java tests/AsyncDataChecks.java tests/BookCheck.java tests/NewChecks.java tests/Example.java
java -cp $cp cn.local.medalbook.BookCheck
java -cp $cp cn.local.medalbook.NewChecks
java -cp $cp cn.local.medalbook.FourChecks
java -cp $cp cn.local.medalbook.RepairChecks
java -cp $cp cn.local.medalbook.ContinuityChecks
java -cp $cp cn.local.medalbook.WorkflowChecks
java -cp $cp cn.local.medalbook.SafeBackupChecks
java -cp $cp cn.local.medalbook.AsyncDataChecks
java -cp $cp cn.local.medalbook.PhotoIndexChecks
java -cp $cp cn.local.medalbook.PdfSelectionChecks
java -cp $cp cn.local.medalbook.PdfCatalogChecks
java -cp $cp cn.local.medalbook.Example ocr
```

NewChecks 可选读取旧版生成的测试夹具地址，校验来自 2.0 的旧目录、旧备份和更新备份。tests/compat/V2.java 仅供与 2.0 的 Book、Seal 一起单独编译，运行后得到 work/v3/fixture.txt。再用当前版本的类路径执行 NewChecks 并传入此文本文件路径。测试使用虚构数据和测试密钥。

安装 Playwright 并具备 Chrome 后，在 Example 生成样本后运行 `node tests/UI.cjs`。脚本拦截网页资源，只使用本地页面与模拟数据，不接触真实档案。界面测试模拟手机原生接口，不能代替真机测试。

FourChecks 支持可选参数 work/v4/fixture3.txt。它由 tests/compat/V3.java 与 3.0 的 Book、Word、Seal 独立编译运行产生，覆盖从 3.0 原目录升级和 HBK 迁移。FourChecks 还检查按字段合并、版本切换、标签撤销和 Excel、PDF 导出结构。无这些外部夹具时，直接运行上述测试即可跳过版本对照部分。

RepairChecks 检查文件损坏、备份修复、草稿、重新导入及文字提取。可选参数 work/v41/fixture4.txt 由 tests/compat/V4.java 与 4.0 版的 BookCheck、FourChecks 及其依赖独立编译运行产生。传入后会额外核实 4.0 本机目录及备份中当前续证版本、原件位置与成长经历的读取。

ContinuityChecks 使用临时目录模拟目录丢失或损坏、应用中断、收藏更新、回收站和个人证件保护。可选参数 work/v42/fixture401.txt 由 tests/compat/V401.java 与 4.0.1 的 BookCheck、FourChecks 及其依赖独立编译运行产生。请在测试副本上操作。

运行 Example 后可执行 `node tests/InteractionChecks.cjs`，验证导出取消、重试、即将到期的档案、校对删除和个人证件保护。模拟文件选择器回调，使用 Chrome 和 Playwright。

WorkflowChecks 覆盖多次背面恢复、续证版本切换、草稿字段合并、多页识别和隐私预览。可选参数 work/v43/fixture402.txt 由 tests/compat/V402.java 和原 4.0.2 的 BookCheck、FourChecks 及其依赖编译运行产生。该测试在临时目录使用模拟数据复现旧版问题，不操作手机资料。使用 JDK 17 运行桌面测试。

在 Example 生成样本后运行 `node tests/PageChecks.cjs`，用 Chrome 模拟切页、迟到的识别结果、大图联动和续证文件的分页面遮挡。

SafeBackupChecks 使用模拟的文件读写接口，覆盖损坏原件、相同副本修复、加密缓存、取消、写入中断、回读异常、备份生成后的新增修改和文字字段识别。可选参数 work/v44/fixture403.txt 由 tests/compat/V403.java 和原版 4.0.3 的 BookCheck、RepairChecks、FourChecks 及其依赖编译运行产生。请使用独立的测试目录。

在 Example 生成样本后可运行 `node tests/SelectionChecks.cjs`，验证批量勾选、归档及材料包编辑、本机副本修复确认。界面测试使用模拟接口。

AsyncDataChecks 检查日期校验失败后的草稿、迟到的识别结果、回收站状态和个人证件原文访问。可选参数 work/v45/fixture404.txt 由 tests/compat/V404.java 与 4.0.4 的测试类和数据层一起单独编译运行生成，用于加载旧版本机目录和 HBK。

生成虚构样本后，用 `node tests/AsyncChecks.cjs` 检查连续点击、旧草稿回执、暂停和恢复信号、预览报错重试与识别原文刷新。页面宽度分别为 320、360 和 412 像素。这里用 Chrome 模拟原生消息，实际应用锁与系统回收进程仍需用 Android 设备验证。

PhotoIndexChecks 使用 100,003 条虚构媒体记录核对分页、组合筛选、月份边界、长编号及单选限制。运行 node tests/GalleryChecks.cjs 可在 320、360、412 像素宽度测试相册选择流程，模拟 12,643 张照片及系统授权消息。该测试沿用 Example 生成的虚构图片。实际的媒体查询、解码、权限弹窗和手机端导入仍需在 Android 设备上验证。

PdfSelectionChecks 检查 PDF 重复选取、大小边界、单选、原始文件头及过期会话。运行 node tests/PdfPickerChecks.cjs 可模拟系统返回的文件列表，检查筛选、预览、补选、取消、单选限制及失败重试。模拟预览使用测试图片，Android 文件提供方和 PdfRenderer 的实际行为仍需在手机上验证。

PdfCatalogChecks 验证递归、同名文件、重叠目录、读取失败、会话切换和单选限制。运行 node tests/FolderChecks.cjs，模拟未连接和已连接两种状态，检查各个 PDF 入口的行为。需先运行 Example 生成虚构样本。

tests/provider 为针对 PdfFolders 的桌面模拟测试，仅供单独编译。以下命令沿用前面设置的类路径和源码路径。构建 APK 时不包含这些模拟类。

~~~powershell
$stubs=(Get-ChildItem tests/provider -Recurse -Filter '*.java').FullName
javac -encoding UTF-8 -cp $cp -d build/providertests @stubs "$src/PdfFolders.java"
java -cp "build/providertests;$cp" cn.local.medalbook.ProviderTest
~~~

## 编辑、导出与备份回归

执行前面的桌面编译和 Example 后，在同一个 PowerShell 窗口中运行。RoundTripChecks 使用 28 份虚构记录、固定种子的编辑序列和 7 轮重开、恢复、逐字节核对。默认种子为 432，命令末尾可以补一个整数来重跑其他序列。ArchiveRegressionChecks 的超长 PDF 使用页数回调模拟，空间不足通过临时目录的可用空间回调模拟。

~~~powershell
javac -encoding UTF-8 -cp $cp -d build/tests tests/FieldRegressionChecks.java tests/ArchiveRegressionChecks.java tests/RoundTripChecks.java tests/CapacityChecks.java tests/ExportSamples.java tests/ExperienceChecks.java
java -cp $cp cn.local.medalbook.FieldRegressionChecks
java -cp $cp cn.local.medalbook.ArchiveRegressionChecks
java -cp $cp cn.local.medalbook.RoundTripChecks
java -Xmx600m -cp $cp cn.local.medalbook.CapacityChecks
java -cp $cp cn.local.medalbook.ExportSamples
java -cp $cp cn.local.medalbook.ExperienceChecks
py -3 tests/check_exports.py
node tests/EditorRegressionChecks.cjs
node tests/ReliabilityChecks.cjs
node tests/ExperienceChecks.cjs
~~~

ExperienceChecks.java 检查重启续校、进度损坏时的草稿保护、原文可见范围、备份进度、可迁移偏好白名单、保留本机设置和偏好单独写入失败。ExperienceChecks.cjs 在三种宽度下模拟 1,000 条档案、30 份混合待校对资料和 40 页预览，检查分段列表、整组选择、校对写入失败与重试、跳过和恢复、键盘焦点、材料候选滚动、精调多框和过期渲染回执。选图、PDF 文件夹和系统 PDF 复选测试分别覆盖跨数据块浏览、筛选结果与文件切换。

ReliabilityChecks 用虚构数据模拟相机退出、材料包保存失败和重试、导出时返回、跨页目录调序、归档检索以及首次备份。目录测试覆盖第 16、17 份互换。目录每页的条数由 Packet.withIndex、Media.contents 和前端的 tocSize 共同确定。修改目录排版时，请同步更新三处和跨页测试。浏览器测试核对交给原生层的参数，APK 演练另行核对最终 PDF。

CapacityChecks 在 work/v48 下生成接近 24 MiB 的合成目录，核验超额编辑、重开、镜像重建、回收站、备份、异机缩略图重建和空库恢复。一次运行需要数百 MiB 本机存储。目录按 UTF-8 字节计量，原件大小另计。本机额外空间只按回收站时间戳的实际长度使用，最多 6 MiB。备份目录仍以 24 MiB 为限。

Python 检查需要 python-docx、openpyxl、Pillow 和 pypdf。它会用独立读取器打开 16 份虚构的 DOCX、XLSX、PDF 和 ZIP，检查字段显示范围、编号、图像、方向及页码。浏览器检查依赖 Playwright 和 Chrome。实际分页需要用阅读器检查，特别是长标题和附图。请见[本次验证记录](verification-4.4.0.md)。

### 在 Android 模拟器验证

使用单独的测试模拟器，将下面的设备序列号替换为这台模拟器在 adb devices 中显示的值。设备测试包仅可测试自身，包名为 cn.local.medalbook.devicechecks。构建脚本在 build 内使用单独的测试签名，不会读取正式签名或已有档案。

~~~powershell
.\tests\android\build-checks.ps1
$serial='emulator-5554'
adb -s $serial install -r -t -g build/ZeMedalBook-DeviceChecks.apk
adb -s $serial shell am instrument -w cn.local.medalbook.devicechecks/cn.local.medalbook.DeviceChecks
~~~

核对结果中是否有 FAILED 0 和 INSTRUMENTATION_CODE: -1。测试使用本机系统服务、测试通知、虚构原件与 OCR 模型，另在 Android 的正则表达式环境中运行 FieldRegressionChecks。应用主体的相册、系统文件选择器、锁屏和覆盖升级仍需独立操作，详见[4.3.3 验证记录](verification-4.3.3.md)。

## 发布前检查

在项目根目录用 Python 3.10 或更新版本执行。脚本只依赖标准库和 Git。请先将本次准备提交的文件加入暂存区，或在干净的检出目录运行。若没有安装包，可以省略最后的 APK 参数。

~~~powershell
py -3 tests/verify_release.py build/MedalBook.apk
~~~

脚本检查 Git 跟踪路径、常见凭据标记、本地文档链接、联网权限、数据迁移排除规则、版本信息以及 APK 内的资产、许可和动态库。签名由构建脚本中的 `apksigner` 验证。自动检查无法判断截图中的内容是否属于真实用户，需逐张目视复核。

1. 只在隔离设备和虚构数据上演练旧版升级、错误密码、只校验、跨设备恢复、重启和原件导出。实际测试和限制随版本记录归档。
2. 检查 Git 历史、分支、标签、发布附件、Issue 和 Actions 日志中是否有个人信息或签名材料。不得将备份、私钥、原件、密码或生产日志放入仓库。
3. 对照上个发布版核验包名、版本代码和签名证书。在 Releases 附上同次构建的 APK、许可和校验值，保留历史发布。
4. 若仓库改为公开，可在仓库的安全设置中启用 [GitHub 私密漏洞报告](https://docs.github.com/en/code-security/how-tos/report-and-fix-vulnerabilities/configure-vulnerability-reporting/configure-for-a-repository)。在入口启用前，按 [SECURITY.md](../SECURITY.md) 的流程联系维护者。
