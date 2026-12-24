# Roadmap

No dates or release versions are set. The milestone names are unchanged from the original plan.

| Milestone | Goal | Status |
| --- | --- | --- |
| APK-01 | Inspect and install a single APK | In progress |
| APK-02 | App bundles and split APKs | In progress: analysis only |
| APK-03 | Signatures, permissions and device matching | In progress: no signature check in the app |
| APK-04 | Library, history and diagnostics | Planned |
| APK-05 | Optional advanced modes | Planned |
| APK-06 | GoreeCloud integrations | Planned |
| APK-07 | Release qualification | Planned |

## Next steps

1. Find out why Play Protect blocked the debug build. No APK is shared before that.
2. Approve the signature verifier and connect it to the app.
3. Install a split APK set on an emulator, with a refusal test for each bad set.

## Watch

The emulator install job failed on December 12, 2026, before the move, and passed on December 24 with the same app code. The cause of the failure was not found, so it may come back.

## Release gates

A release needs passing checks on the exact commit, signature checks, tests on several real devices, an accessibility and visual review, a security review, a resolved Play Protect finding, a signed APK with recorded provenance, and my approval.
