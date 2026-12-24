# Implemented features

Android only. Development preview 0.1.5-dev.

**About the evidence:** emulator and phone results below were recorded in December 2026 in the deleted `android-defaults` repository, so the original runs can no longer be opened. They do not qualify the current commit. Current results are on this repository's [Actions page](https://github.com/GoreeCloud/apk-installer/actions).

| Feature | Evidence before the move | Known limits |
| --- | --- | --- |
| Choose an APK, or receive one through Open with or Share | Unit tests; Android 15 (API 35) emulator | APK files only from other apps |
| Private copy, structure check and SHA-256 | Unit tests | Not a malware check |
| Install through Android with confirmation, cancel and status | API 35 emulator; one real install recorded on a phone | Recovery after the app is killed is not proven |
| Installed version comparison | Unit tests; emulator | Only when Android lets the app see the installed version |
| Requested permission comparison | Unit tests; emulator | Requested does not mean granted |
| Android version and processor type review | Unit tests | A hint, not a guarantee that the app will run |
| List the contents of APKS, XAPK, APKM, AAB and ZIP files | Unit tests; emulator | Read only |
| Open the installed app after success | Unit tests and build | The last recorded hosted run failed in the job that covers this |
| Refuse unexpected permissions or exposed components in a build | Script tests | Covers the debug build only |

## Built but not connected to the app

- Private staging of split APK sets, with size, count, checksum and path limits
- Reading package identity from a compiled manifest
- Checking that a split set has one base, one version and complete dependencies
- Comparing signer evidence across a split set

None of these can start an installation. They do not verify signatures.

## Open problem

Google Play Protect blocked a debug build as harmful on December 11, 2026. A limited review of the permissions, first-party source and dependencies found no cause. That is not a clearance.
