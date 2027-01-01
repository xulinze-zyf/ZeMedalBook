# ZeMedalBook privacy policy

[简体中文](../PRIVACY.md) · Android versions 4.3.1, 4.3.2-rc1, 4.3.2-rc2, 4.3.2, 4.3.3 and 4.4.0 · December 2026

ZeMedalBook is maintained by Ze. The app distributed from this repository has no accounts, ads, analytics, remote crash reporting or online OCR. It does not request Android's internet permission. The developer cannot see, recover or erase the records on your phone remotely.

## What stays on the device

- The app stores local copies of files you import, previews, OCR results and the fields you enter. These may include names, certificate numbers, dates, institutions, locations, notes, drafts, attachments and material packs. File digests help detect duplicates.
- The originals, previews and catalog in app storage are encrypted. Local preferences separately store information such as reminder dates and status, backup intervals, the app lock setting and display choices. Device authentication returns a result to the app. The app receives no fingerprint template or screen lock password.
- Processing photos, previews, OCR and restores may create unencrypted temporary files in private storage. The app attempts to remove them after use. On startup it attempts to clear leftover working files and camera files older than one day.

## Permissions and other services

The gallery requests access when you choose to browse photos. Android 8–12L uses a broader storage permission for image queries. Later versions use photo permissions including partial access where available. You can revoke access in Android settings or use the system file picker instead. The system camera receives temporary access to the photo destination.

Starting in 4.3.3, once a new camera capture reaches the review screen, you can keep it as a draft or move it to the trash. Photos in the trash stay on the device until you restore or permanently delete them. The app excludes them from HBK backups.

Selecting a PDF folder gives the app ongoing read access to that folder and its subfolders. Remove the grant from the PDF browser's management screen. Revoking a grant leaves imports and originals intact. Notifications use generic wording, without names or certificate numbers. Boot permission lets scheduled reminders survive restarts. Notifications can be disabled.

Keyboards, cameras, document providers, cloud folders and apps that receive exported files operate under their own policies. A cloud provider may sync a file you choose to save there. Select local storage and check device sync settings if offline handling is important.

## Retention, backup and sharing

Version 4.4.0 keeps an encrypted local record of the most recent batch, current review position and deferred record IDs. This progress stays on the current device.

Archived items remain on the device. Items in the recycle bin remain recoverable until permanently deleted. Removing attachments or permanently deleting a record does not erase external originals, previous backups or shared copies. Clearing app data, uninstalling or losing the device key can make local data unrecoverable.

The app requests exclusion from automatic cloud and device transfers. For migration, export a password-protected HBK backup and verify it on the destination device before retiring the old phone. Backups cover records outside the recycle bin, including pending items, drafts, files, attachments and packs. Configure app lock and permissions again. Keep the password separate. The developer cannot reset it.

From 4.4.0, an encrypted HBK may also contain saved theme and gallery choices, home shortcuts, enrollment years, term start months and watermark text. These settings can be in the file even when you leave the restore option unchecked. Choose **带回个人偏好** and confirm to replace corresponding local preferences. Permissions, app lock and the backup reminder interval stay on the device.

Legacy ZIP backups and exported originals, documents, spreadsheets, PDFs, posters and image archives do not have HBK password protection. Inspect the exported files, filenames, QR codes, metadata and images before sharing.

## Contact

Use [GitHub Issues](https://github.com/xulinze-zyf/ZeMedalBook/issues/new/choose) for ordinary questions. Reports can become public. Use fictional examples and omit personal documents, backups, passwords, keys and unredacted logs. See the [security reporting procedure](../SECURITY.md) and [GitHub's privacy statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement). Changes in data handling will be described in the policy and in-app information for the relevant version.
