# Planned features

Nothing here is finished. Parts that already exist are in [implemented features](IMPLEMENTED%20FEATURES.md).

| Priority | Feature | Done when |
| --- | --- | --- |
| 1 | **The app's own signing key** | The release build has it, a recovery copy opens, and the owner's phone moves to it without losing settings |
| 1 | **One to five home screen widgets** | The drawings are approved, and the real widgets match them in every state |
| 1 | **Rotated keys** | An app whose key changed with proof is reported correctly on an emulator |
| 2 | **Signer check for every part** | Each part's signer is shown before installing. Depends on approving a verifier |
| 2 | **Sets for many devices** | The right version is chosen from a full APKS set, using its own index |
| 2 | **Recovery** | An installation is picked up correctly after the app is killed |
| 3 | **Full inspection:** manifest, components, libraries and known trackers | Results match reference tools on test APKs, with coverage limits stated |
| 3 | **A local library** of APKs you choose | Tags, duplicates and export work, and deletion affects only chosen files |
| 3 | **Queues** | Several files are reviewed in turn, and Android still confirms each one |
| 3 | **OBB game data** | Data files are copied where Android allows it, or the reason is explained |
| 4 | **Publishers you trust and your own checks** | Trust is explicit and removable, and rules never skip Android's confirmation |
| 4 | **Optional advanced modes:** Shizuku, ADB and root | Off by default, each with its own consent, denial and removal tests |

A release also needs tests on real phones and with a screen reader, update information, and a signed APK.

The app will not promise silent installs, backup of other apps' private data, or unrestricted downgrades.
