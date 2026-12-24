# Implemented features

Android only. Development preview 0.1.5-dev.

**Current evidence:** every check passed in the [first run in this repository](https://github.com/GoreeCloud/apk-installer/actions/runs/51594348372) on December 24, 2026, at commit `1053bf1`. That covers the unit tests, lint, the APK permission check, 8 app tests on an Android 15 (API 35) emulator, and signature verifier tests on API 26 and 35. The emulator tests include refusing, canceling and completing an install, and opening the installed app.

The table also lists results recorded in the deleted `android-defaults` repository. Those runs can no longer be opened, and no phone test has been repeated since the move.

| Feature | Evidence | Known limits |
| --- | --- | --- |
| Choose an APK, or receive one through Open with or Share | Unit tests; Android 15 (API 35) emulator | APK files only from other apps |
| Private copy, structure check and SHA-256 | Unit tests | Not a malware check |
| Install through Android with confirmation, cancel and status | API 35 emulator; one real install recorded on a phone | Recovery after the app is killed is not proven |
| Installed version comparison | Unit tests; emulator | Only when Android lets the app see the installed version |
| Requested permission comparison | Unit tests; emulator | Requested does not mean granted |
| Android version and processor type review | Unit tests | A hint, not a guarantee that the app will run |
| List the contents of APKS, XAPK, APKM, AAB and ZIP files | Unit tests; emulator | Read only |
| Open the installed app after success | Unit tests; API 35 emulator | Not tested on a phone |
| Refuse unexpected permissions or exposed components in a build | Script tests | Covers the debug build only |

## Built but not connected to the app

- Private staging of split APK sets, with size, count, checksum and path limits
- Reading package identity from a compiled manifest
- Checking that a split set has one base, one version and complete dependencies
- Comparing signer evidence across a split set

None of these can start an installation. They do not verify signatures.

## Open problem

Google Play Protect blocked a debug build as harmful on December 11, 2026. A limited review of the permissions, first-party source and dependencies found no cause. That is not a clearance.
