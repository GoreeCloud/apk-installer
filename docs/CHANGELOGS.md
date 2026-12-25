# Changelog

No version has been released.

## 0.4.0-dev — 2026-12-25, not released

**New**

- Checks who signed every part of an app before you install it, and names a part that doesn't match.
- Recognizes an update whose key changed with proof, now tested in the app with throwaway keys.

## 0.3.0-dev — 2026-12-25, not released

**New**

- Two home screen widgets. Waiting install shows an installation that needs you and continues it. Last installs shows the newest results.
- Widgets hide app names until you allow them for each one.
- History keeps the version that was replaced, for installs from now on.

## 0.2.0-dev — 2026-12-24, not released

**New**

- Installs apps in several parts from APKS, XAPK, APKM and ZIP files, with parts chosen for the device.
- Signature check through Android, with a comparison to the installed app's signer.
- Plain summary of what to check, and plain words for permissions.
- Causes and next steps when Android refuses an app.
- Install history with search, CSV export, removal and an off switch.
- Saved copies of installed apps, read back after saving.
- Fingerprint comparison.
- First-run introduction, settings with search, help, problem reports, About and What's new.
- Screenshot and recent-apps settings.

**Changed**

- A release build without debug, test or unused parts, about 1.5 MB instead of 13 MB. The app has its own signing key.
- Every screen is redesigned in light and dark, with a navigation bar on phones and a rail on wide screens.
- New app icon, See through the parcel, and a matching splash screen.
- Also opens APKM and XAPK files by type, and accepts shared ZIP and general files.
- The manifest reader accepts parts that name an empty target, as Google's build tools write them.

**Known problems**

- Play Protect blocked an earlier debug build on December 11, 2026. The likely reason is the permission to install apps.

## 2026-12-24 — Standalone repository

- Recovered the source from local copies after `GoreeCloud/android-defaults` was deleted, and moved it to the top level of its own repository.
- Kept 53 commits. Removed a private computer name from one author address.
- Added a `build` check for script tests, unit tests, builds, lint and the APK permission check. The two emulator jobs are kept.
- Added a README, contributor instructions and the required documents.
- The app's own code is unchanged from the last recovered commit.
- Every check passed in the [first run in this repository](https://github.com/GoreeCloud/apk-installer/actions/runs/51594348372).

## Before the move

| Version | Date | What changed |
| --- | --- | --- |
| Unversioned work after 0.1.5-dev | 2026-12-10 to 2026-12-12 | Reading of split APK sets for analysis only; Open button after a successful install; refreshed GoreeCloud UI; APK permission check; bounded crash evidence in CI |
| 0.1.5-dev | 2026-12-05 | Shorter success screen, grouped details, expandable limits |
| 0.1.4-dev | 2026-12-05 | Processor type and Android version review |
| 0.1.3-dev | 2026-12-05 | Requested permission review and comparison |
| 0.1.2-dev | 2026-12-05 | Install result shows which app and version it belongs to |
| 0.1.1-dev | 2026-12-05 | Comparison with the installed version |
| 0.1.0-dev | 2026-12-05 | First preview: inspect one APK, then install it through Android |
