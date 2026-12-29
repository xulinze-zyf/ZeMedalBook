# ZeMedalBook · 荣誉册

[简体中文](README.md) · Android 8.0+ · On-device OCR · [MITNC-1.0](LICENSE)

Keep awards, qualifications and personal documents on your Android phone. Find a certificate by name, check the original, and put together a set of supporting documents for a job or school application. The app interface and OCR are designed for Simplified Chinese.

[Download 4.3.3](https://github.com/xulinze-zyf/ZeMedalBook/releases/tag/v4.3.3) · [Privacy](docs/privacy.en.md) · [Usage notice](DISCLAIMER.md#usage-notice) · [Report a bug](https://github.com/xulinze-zyf/ZeMedalBook/issues/new/choose)

> **4.3.3** lets you recover a new camera capture from the trash. When you reorder a PDF, the app clears masks on changed contents pages and asks you to review them again. It also protects unsaved package edits and preview progress, adds an archive shortcut to an otherwise empty home screen and offers help with your first backup. [Test results and upgrade notes in Chinese](docs/verification-4.3.3.md)

| Personal archive | Award gallery | Application pack |
| :---: | :---: | :---: |
| <img src="docs/screenshots/home.png" width="245" alt="Records grouped by category"> | <img src="docs/screenshots/wall.png" width="245" alt="Awards organized by year"> | <img src="docs/screenshots/pack.png" width="245" alt="Reordering supporting documents"> |

These interface tests use fictional records and simulated device responses.

## First use

1. Download the APK from [Releases](https://github.com/xulinze-zyf/ZeMedalBook/releases). When upgrading, verify a separate HBK backup first, then install over the existing app. Keep your old app data intact until you have checked your records.
2. Tap **添加** to add a file. Browse photos in a 3–6 column grid, take a picture, or choose **选择 PDF**. Use **添加文件夹** to grant read access to a folder, or **系统选文件** for a one-time selection. The PDF browser supports search, preview and multi-select.
3. Check the suggested fields against the original, especially the name, number and dates. Save drafts, keep both sides of a card, attach renewals or schedule expiry reminders.
4. Go to **我的** to set up the app lock and backup reminders. From **备份与恢复**, export a password-protected HBK and verify it on a separate device. Store the password separately. There is no password reset.

## Sharing and privacy

No sign-in or internet permission is required. The bundled Chinese OCR models run on the phone. The app encrypts the archive, originals and previews in local storage. Choosing a cloud folder or sharing files through another app may send data off the device.

Organize supporting materials, export Word or Excel files, or produce an image-based PDF or ZIP. Watermarks and masking apply to selected copies. Review all pages before sharing. Ordinary exports do not have backup encryption, and image-based copies lose digital signatures. Personal ID copies are handled separately.

## Build and verification

Use PowerShell on Windows with JDK 17, Android SDK Platform 34 and Build Tools 34.0.0. Set the environment variables for those tools, then run the build script from the repository root.

~~~powershell
.\build.ps1 -JavaHome $env:JAVA_HOME -AndroidHome $env:ANDROID_HOME
~~~

The output is in the build directory as MedalBook.apk. First-time builds create a local signing key under keys/. Keep it private. A new signing identity cannot update a release build. The release key is kept outside the repository.

[Build and test details (Chinese)](docs/development.md) · [4.3.3 verification (Chinese)](docs/verification-4.3.3.md) · [4.3.2 verification (Chinese)](docs/verification-4.3.2.md) · [Security reports](SECURITY.md) · [Third-party notices](THIRD_PARTY_NOTICES.md)

## License

Copyright © 2026 Ze. Original work is source-available under [MIT + NO CLAUDE 1.0](LICENSE). This license excludes Anthropic and related parties defined in Section 2. Section 2(c) covers the choice of tools by independent users. Retain the required notices and restrictions when redistributing. The licenses of third-party software and model files remain in force.
