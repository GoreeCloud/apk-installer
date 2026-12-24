# Implemented features

Android only. Development preview 0.2.0-dev.

**Evidence:** hosted checks run on every pull request. They cover unit tests, lint, the APK permission check, and tests on an Android 15 (API 35) emulator. See the [Actions page](https://github.com/GoreeCloud/apk-installer/actions) for the exact commit. Nothing in 0.2.0-dev has been tested on a phone.

| Feature | Evidence | Known limits |
| --- | --- | --- |
| Open an app file with the picker, Open with or Share | Unit tests; emulator | File managers name set files differently, so the picker or Share is the most reliable way |
| Private copy, structure check and SHA-256 | Unit tests | Not a malware check |
| Install, cancel and check status through Android | Emulator, with refusal, cancellation and success | Recovery after the app is killed is not proven |
| Install an app in several parts | Unit tests; emulator: only the needed parts were installed | One app and one version for each file. Sets for many devices at once are refused |
| Refuse incomplete or mixed sets | Emulator: a missing part is reported before installing, and Android refused parts from different signers | APK Installer checks the main part's signer. Android checks that all parts match |
| Signature check and signer comparison | Unit tests; emulator for a valid signature, a file changed after signing, the same signer and a different signer | A rotated key is not yet tested in the app |
| Summary of what to check | Unit tests | Shows facts, never a safety verdict |
| Permissions in plain words and comparison | Unit tests; emulator | Permissions without plain words show their Android name |
| Failure explanations | Unit tests; emulator for one refusal and one cancellation | Android sometimes gives no reason |
| Install history, search and export | Unit tests; emulator for recording and clearing | Newest 200 entries |
| Save a copy of an installed app | Unit tests for the file format | Saving through Android's picker is not tested automatically |
| Open the installed app | Emulator | Only apps with a launcher screen |
| Introduction, themes, settings, help, reports and About | Rendered on the emulator in light and dark, with large text and at tablet size | No screen reader test yet |
| Refuse unexpected permissions or components in a build | Script tests; every build | Covers the debug build only |

## Open problem

Google Play Protect blocked a debug build as harmful on December 11, 2026. A limited review of the permissions, first-party source and dependencies found no cause. That is not a clearance.
