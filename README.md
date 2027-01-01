# ZeMedalBook · 荣誉册

[English](README.en.md)　·　**Android 8.0+**　·　**离线 OCR**　·　**免注册**　·　**[MITNC-1.0](LICENSE)**

在 Android 手机上整理奖状、证书和个人证件。拍照或导入 PDF 后，在本机识别并校对内容。需要交材料时，选好顺序就能导出一份清单或一套证明。

[已发布的 v4.4.0 安装包](https://github.com/xulinze-zyf/ZeMedalBook/releases/tag/v4.4.0)　·　[使用指南](docs/guide.md)　·　[隐私政策](PRIVACY.md)　·　[使用须知](DISCLAIMER.md)　·　[版本记录](CHANGELOG.md)

> **4.4.0 使用体验优化版** 支持按导入顺序连续校对，跳过的草稿可以稍后接着填。在材料包里搜索、筛选、连续添加，选择文件时可左右滑动预览。导出前能放大调整遮挡框，Word 采用 A4 版面。升级前请在旧版导出并校验一份加密备份。[查看验证记录](docs/verification-4.4.0.md)

| 档案首页 | 荣誉墙 | 求职材料包 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/home.png" width="252" alt="首页按奖状、证书和证件分类，显示到期提醒"> | <img src="docs/screenshots/wall.png" width="252" alt="按年份查看已校对的奖状"> | <img src="docs/screenshots/pack.png" width="252" alt="选择并调整求职材料的导出顺序"> |

截图来自应用界面测试，使用虚构档案和模拟的手机接口。

## 从收录到使用

- **找文件**　相册可切换每行 3 到 6 张，长按照片后左右滑动，边看边选。授权常用文件夹后，在应用内搜索 PDF，预览首页并多选。
- **核对信息**　在「待校对」中按顺序核对姓名、编号、颁发单位和日期。有疑问先点「稍后处理」。选择「保存并校对下一份」，本份保存成功后才会切换。
- **整理经历**　按年份、成长阶段或标签查找档案，也能查看同一关键词匹配的归档记录。把喜欢的奖状放到荣誉墙，导出年度回顾长图。证件可设置到期提醒。
- **准备材料**　按名称、单位、标签、年份或类型找齐材料，保存常用组合。按顺序导出 A4 Word、Excel 台账、图片版 PDF 或图片压缩包。可为图片副本加水印，逐页放大遮挡隐私信息。

## 第一次使用

1. 从 [Releases](https://github.com/xulinze-zyf/ZeMedalBook/releases) 下载所需版本的 APK。若已安装旧版，请先导出并校验加密备份，再直接覆盖安装。请勿卸载或清除旧版数据。
2. 在首页点「添加」。选照片可用「从相册选择」。选 PDF 可用「选择 PDF → 添加文件夹」，也可以用「系统选文件」临时导入。
3. 核对识别结果并保存。打开「我的」设置应用锁和备份提醒。OCR 可能识别错字或漏字，请重点核对姓名、编号和有效期。

## 隐私与备份

应用未声明联网权限。识别模型和推理库随安装包提供，档案在本机加密存储。换机前请将 `.hbk` 备份另存到设备外，单独保管密码并检查备份能否读取。恢复时可以选择带回外观、学期和常用水印。应用锁、授权与备份提醒需在新设备单独设置。

在「我的 → 关于荣誉册」可离线阅读隐私政策、使用须知和软件许可。选择网盘、输入法或外部分享应用时，相关数据处理也受相应服务设置影响。

**导出的原件、Word、Excel、PDF、长图和图片压缩包没有备份加密保护。** 分享前请检查文件内的文字、图片和水印。个人证件的副本需从详情页单独制作。

## 使用反馈

[提交故障或功能建议](https://github.com/xulinze-zyf/ZeMedalBook/issues/new/choose) 时，请用虚构样本描述步骤。请勿上传真实证件、备份、密码或带个人信息的截图。涉及安全或隐私问题时请走[私密反馈流程](SECURITY.md)。

## 开发

使用 Java、Android 系统 WebView 和本地网页资源。仓库包含四种 ABI 的 ONNX Runtime 和中文识别模型。Windows 下准备好 JDK 17、Android SDK Platform 34 和 Build Tools 34.0.0，设置 `JAVA_HOME` 与 `ANDROID_HOME` 后，在 PowerShell 中运行 `.\build.ps1`。

构建产物为 `build/MedalBook.apk`。首次本机构建会生成独立签名，不能直接覆盖发布版。发布签名及密码不在仓库中。

[构建与测试说明](docs/development.md) · [4.4.0 验证记录和真机待测项](docs/verification-4.4.0.md) · [4.3.3 验证记录](docs/verification-4.3.3.md) · [4.3.2 验证记录](docs/verification-4.3.2.md) · [第三方组件](THIRD_PARTY_NOTICES.md)

## 许可 / License

Copyright © 2026 Ze

项目原创部分采用 [MIT + NO CLAUDE License 1.0](LICENSE)（`LicenseRef-MITNC-1.0`）。除协议列明的 Anthropic 及相关主体外，其他使用者可按条款使用、修改、分发和商用。再分发时请保留版权声明和许可条款，继续遵守第 2 条。独立开发者的工具选择适用第 2(c) 条。第三方组件各自沿用[原许可](THIRD_PARTY_NOTICES.md)。

Original work is source-available under [MITNC-1.0](LICENSE). Anthropic and the other parties defined in Section 2 are excluded. Independent use of tools is addressed in Section 2(c). Third-party software and models retain their upstream licenses.
