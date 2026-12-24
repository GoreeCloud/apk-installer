# GoreeCloud APK Installer

**Inspect first. Install on your terms.**

APK Installer is a native Android app that shows you what is inside an APK before you install it. It is written in Kotlin and Jetpack Compose, works offline, and has no internet permission, ads, tracking or account.

This is a development preview (0.1.5-dev), not a release. No APK is published here.

## What it does today

- **Opens one APK** from Android's file picker, or from another app through Open with or Share.
- **Shows what you are about to install:** app name, package, version, size, SHA-256 fingerprint, requested permissions, supported Android versions and processor types.
- **Compares it with the installed version** when Android lets the app see that version, including permissions added or removed.
- **Hands the APK to Android to install.** Android always asks you to confirm. You can cancel, check the status, and open the app afterward.
- **Looks inside app bundles** (APKS, XAPK, APKM, AAB, ZIP) and lists what they appear to contain. It cannot install them yet.

## Limits

- **Play Protect blocked a debug build** of this app as harmful on December 11, 2026. The cause is not known. Until it is, do not install or share builds of this app, and keep Play Protect on.
- Apps made of several APK files cannot be installed. The code that reads them is tested but not connected to the app.
- The app does not verify who signed an APK. A fingerprint is not proof that an app is safe.
- There is no history, library, queue, settings or support screen yet.

See [implemented features](docs/IMPLEMENTED%20FEATURES.md), [planned features](docs/PLANNED%20FEATURES.md) and the [roadmap](docs/ROADMAP.md). [Technical notes](docs/TECHNICAL%20NOTES.md) explain each part and its boundaries.

## Privacy and security

Files you choose are copied to the app's private storage and checked there. Nothing is uploaded. The app requests Android's permission to install packages and does not ask to see your full app list. Android or Google Play Protect may run their own checks, and sending an app to Google for a scan is your choice.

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
