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

1. Find out why Play Protect blocked the debug build. No APK is shared before that.
2. Approve the icon and the new screens, then test them on a phone.
3. Design home screen widgets for approval, and test an app whose key changed.
4. Choose the right version from APK sets made for many devices.

## Watch

The emulator install job failed on December 12, 2026, before the move, and passed on December 24 with the same app code. The cause of the failure was not found, so it may come back.

## Release gates

A release needs passing checks on the exact commit, signature checks, tests on several real devices, an accessibility and visual review, a security review, a resolved Play Protect finding, a signed APK with recorded provenance, and my approval.
