# Roadmap

No dates or release versions are set. The milestone names are unchanged from the original plan.

| Milestone | Goal | Status |
| --- | --- | --- |
| APK-01 | Inspect and install a single APK | In progress |
| APK-02 | App bundles and split APKs | In progress: one app per file installs |
| APK-03 | Signatures, permissions and device matching | In progress: signature, permission and device checks are in the app |
| APK-04 | Library, history and diagnostics | In progress: history, saved copies and failure help |
| APK-05 | Optional advanced modes | Planned |
| APK-06 | GoreeCloud integrations | Planned |
| APK-07 | Release qualification | Planned |

## Next steps

1. Decide how to handle the Play Protect warning, without the Play Store and without an appeal to Google. The likely cause is the install permission. No APK is shared before that.
2. Test the approved icon and screens on a phone.
3. Design home screen widgets for approval, and test an app whose key changed.
4. Choose the right version from APK sets made for many devices.

## Solved

The emulator job failed now and then, first on December 12, 2026. Android's own home screen froze while a slow test emulator started, and its "not responding" window covered the app. The job now restarts that home screen first, uses a faster emulator, and fails if APK Installer itself freezes or crashes.

## Release gates

A release needs passing checks on the exact commit, signature checks, tests on several real devices, an accessibility and visual review, a security review, a decision on the Play Protect warning, a signed APK with recorded provenance, and my approval.
