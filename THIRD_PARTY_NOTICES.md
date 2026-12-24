# 第三方组件与许可

ZeMedalBook 使用以下本地推理组件。根目录的 [MITNC-1.0](LICENSE) 适用于本项目有权授权的原创部分。下列第三方文件遵循各自的上游许可和声明。

## ONNX Runtime Android 1.22.0

Copyright (c) Microsoft Corporation

- 来源为 [Maven Central 的 Android AAR](https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.22.0/)，坐标 `com.microsoft.onnxruntime:onnxruntime-android:1.22.0`。
- 原始 AAR 的 SHA-256 为 `04a4617a9c797cf49225595e45b5546081cb34c86ac817581141577d3b7dbfe2`。
- `libs/ort.jar` 取自 `classes.jar`。`libs/lib/` 下的动态库来自 `jni/`，包含 arm64-v8a、armeabi-v7a、x86 和 x86_64，均按原字节复制。
- [MIT 许可](assets/onnx-license.txt) · [ONNX Runtime 附带的第三方声明](assets/onnx-notices.txt)

## 中文 PP-OCRv4 识别模型

Copyright (c) 2016 PaddlePaddle Authors. All Rights Reserved.

Copyright (c) 2021 RapidAI. All rights reserved.

模型来自 [PaddleOCR](https://github.com/PaddlePaddle/PaddleOCR)，由 RapidOCR 转换、打包为 ONNX 格式。上游模型权利归百度及相应的 PaddleOCR 权利人所有。项目从 [rapidocr-onnxruntime 1.4.4](https://pypi.org/project/rapidocr-onnxruntime/1.4.4/) 提取下列文件，重命名后使用，未修改模型权重。

| 项目文件 | 上游内容 |
| --- | --- |
| `assets/det.onnx` | `ch_PP-OCRv4_det_infer.onnx` |
| `assets/rec.onnx` | `ch_PP-OCRv4_rec_infer.onnx` |
| `assets/characters.txt` | 从识别模型元数据导出的字符表，保留原字符顺序 |

模型的上游许可为 Apache-2.0。字符表来自所附识别模型，未另外引入下载的字典或字体。有关来源和再分发条款请参阅 [RapidOCR 模型说明](https://github.com/RapidAI/RapidOCR/blob/main/python/MODEL_LICENSES.md)、[PaddleOCR 许可](assets/paddle-license.txt)和 [RapidOCR 许可](assets/rapid-license.txt)。

## 测试依赖

桌面测试可另行使用 Android JSON、桌面版 ONNX Runtime、Playwright 和 Chrome。开发者自行安装这些依赖。它们不随 Android 安装包分发。版本和使用方法见[构建与测试](docs/development.md)。
