# Implemented features

Android only. Development preview 0.4.0-dev.

**Evidence:** hosted checks run on every pull request. They cover unit tests, lint, the APK permission check, and tests on an Android 15 (API 35) emulator. See the [Actions page](https://github.com/GoreeCloud/apk-installer/actions) for the exact commit. On a phone, only the update, the first start and one screen have been checked since 0.2.0-dev.

| Feature | Evidence | Known limits |
| --- | --- | --- |
| Open an app file with the picker, Open with or Share | Unit tests; emulator | File managers name set files differently, so the picker or Share is the most reliable way |
| Private copy, structure check and SHA-256 | Unit tests | Not a malware check |
| Install, cancel and check status through Android | Emulator, with refusal, cancellation and success | Recovery after the app is killed is not proven |
| Install an app in several parts | Unit tests; emulator: only the needed parts were installed | One app and one version for each file. Sets for many devices at once are refused |
| Refuse incomplete or mixed sets | Emulator: a missing part is reported before installing, and Android refused parts from different signers | |
| Signer check for every part before installing | Unit tests; emulators from Android 8 to 16: matching parts, a part from another signer, a part changed after signing and a changed key. Android's own answers also checked on a phone with Android 17 | Android 16 and later show who signed a wrong part. Android 11 to 14 show only which part is wrong. Android 8 to 10 and Android 15 can't compare before installing, and the review says so. Android still checks every part when it installs |
| Signature check and signer comparison | Unit tests; emulator for a valid signature, a file changed after signing, the same signer, a different signer and a key changed with proof | A changed key was checked in the app on Android 15 only |
| Summary of what to check | Unit tests | Shows facts, never a safety verdict |
| Permissions in plain words and comparison | Unit tests; emulator | Permissions without plain words show their Android name |
| Failure explanations | Unit tests; emulator for one refusal and one cancellation | Android sometimes gives no reason |
| Install history, search and export | Unit tests; emulator for recording and clearing | Newest 200 entries |
| Home screen widgets: Waiting install and Last installs | Unit tests; emulator: every state in light and dark, large text, and use on a widget host | Results show for about an hour. Not yet checked with a screen reader |
| Save a copy of an installed app | Unit tests for the file format | Saving through Android's picker is not tested automatically |
| Open the installed app | Emulator | Only apps with a launcher screen |
| Introduction, themes, settings, help, reports and About | Rendered on the emulator in light and dark, with large text and at tablet size | No screen reader test yet |
| Refuse unexpected permissions or components in a build | Script tests; every build | Covers the debug and the release build |
| Release build without debug, test or unused parts | Script tests; emulator: it starts and reviews an app file | Installing an app with it is not tested |
| Move from the debug signature to the app's own key | Emulator, with a throwaway key; one phone with Android 17 on December 25, 2026, with the real key: its data was kept, and the debug key is refused | Android 9 or later. The signed copy was made for that phone and is not a download |

## Signing key

The app has its own key since December 25, 2026. Certificate SHA-256: `6402c6d742628f7681ff5654611eaa6eefc1621254689b8e26794c2a3ae3272f`. Builds from GitHub are never signed with it.

## Open problem

Google Play Protect blocked a debug build as harmful on December 11, 2026. Google gives no reason. The most likely one is `REQUEST_INSTALL_PACKAGES`, the permission to install other apps:

- Other projects report the same block on apps from outside the Play Store. [One of them](https://github.com/Gr33ndev/OpenAmpere/issues/610) tested copies of its app that differed in their install permissions: every copy with one was blocked, and the copies with none were rated safe.
- Our own launcher has the same debug signature, the same debug switch and the same library code, plus network and contacts permissions. Play Protect only offered to scan it.
- The blocked file has an ordinary archive layout, no hidden files, no network permission, and no code that loads other code or runs commands.

This is not proof, and not a clearance. An installer can't work without this permission. This app will never be on the Google Play Store, and nothing is sent to Google for an appeal, so expect phones with Play Protect to keep showing the warning.

The debug build also carried unused library code that mentions the phone's identity number, screen sharing and network connections. The release build leaves it out and is about 1.5 MB instead of 13 MB.
