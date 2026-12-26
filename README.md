# GoreeCloud APK Installer

**Inspect first. Install on your terms.**

APK Installer is a native Android app that shows you what is inside an APK before you install it. It is written in Kotlin and Jetpack Compose, works offline, and has no internet permission, ads, tracking or account.

This is a development preview (0.4.0-dev), not a release. No APK is published here.

## What it does today

- **Opens an app file** from Android's file picker, or from another app through Open with or Share: APK, APKS, XAPK, APKM, and ZIP files that hold one app.
- **Installs apps that come in several parts.** It picks the parts your device needs, lets you add languages and optional parts, and says when a part is missing.
- **Sums up what to check** in plain words, such as a different signer, new permissions, powerful access, a debug build or an older version.
- **Checks the signature through Android**, compares the signer with the app you already have, and names any part that doesn't match (Android 11 to 14, and 16 and later).
- **Explains permissions**, device requirements and what's inside, and compares the file with a published SHA-256 fingerprint.
- **Hands the app to Android to install.** Android always asks you to confirm. If it refuses, APK Installer says why and what to try.
- **Has two home screen widgets**, Waiting install and Last installs, which hide app names until you allow them.
- **Keeps an install history** on the device, with search, export and an off switch.
- **Saves a copy of an app you have**, then reads the copy back to check it.
- **Includes** a first-run introduction, light and dark themes, a screenshot setting, help, and problem reports that you review before sending.

## Limits

- **Play Protect blocked an earlier debug build** of this app as harmful on December 11, 2026. The most likely reason is the permission to install other apps, which an installer needs. Google has not confirmed it. Expect the warning on any phone. There is no download, and builds are not shared. The owner has chosen to use signed builds on his own phone, with Play Protect on. See [what we found](docs/IMPLEMENTED%20FEATURES.md#open-problem).
- It does not scan for malware. A valid signature does not prove who made an app or that it is safe.
- APK sets that hold versions for many kinds of device at once can't be installed. OBB game data isn't copied. Encrypted APKM files and app bundles (AAB) can't be opened.
- Saved copies contain the app only, never its data.
- Android hides some installed apps, so comparisons and the app list can be incomplete.
- On a real phone, only the update, the first start and one screen have been checked since the redesign.

See [implemented features](docs/IMPLEMENTED%20FEATURES.md), [planned features](docs/PLANNED%20FEATURES.md) and the [roadmap](docs/ROADMAP.md). [Technical notes](docs/TECHNICAL%20NOTES.md) explain each part and its boundaries.

## Privacy and security

Files you choose are copied to the app's private storage and checked there. Nothing is uploaded, and links open in your browser. The app requests Android's permission to install packages and does not ask to see your full app list. Android or Google Play Protect may run their own checks, and sending an app to Google for a scan is your choice.

Report a security problem privately through the repository's **Security** tab. Do not attach private APKs to public issues.

## Build

You need JDK 21, Gradle 9.5.0, Android SDK 37.1 and Build Tools 36.0.0. The app supports Android 8.0 (API 26) and later.

```sh
gradle :app:testDebugUnitTest :gc-ui-compose:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

The device tests run only on disposable emulators in hosted CI. They refuse to run on a real phone.

## History

This source came from `GoreeCloud/android-defaults`, which was deleted. It was recovered from local copies on December 24, 2026, with 53 commits of history. The commits have new IDs because only this app's files were kept and one private computer name was removed from an author address. Commit IDs and pull request numbers in older documents refer to the deleted repository.

## License

Original code is under the [MIT License](LICENSE). The bundled [GoreeCloud UI module](gc-ui-compose/UPSTREAM.md) has its own [MIT license](gc-ui-compose/LICENSE). AndroidX, Kotlin, Gradle and other dependencies keep their own licenses.
