# Planned features

Nothing here is finished. Parts that already exist are in [implemented features](IMPLEMENTED%20FEATURES.md).

| Priority | Feature | Done when |
| --- | --- | --- |
| 1 | **Play Protect finding** | The cause is known and fixed, or Google clears the app |
| 1 | **PackageGuard:** signature and signer checks | Valid, changed, rotated and tampered signatures are each reported correctly; unknown is never shown as verified. Depends on approving a verifier |
| 2 | **SplitEngine:** install apps made of several APKs | A matching set installs on an emulator; missing, mixed and tampered sets are refused. Depends on PackageGuard |
| 2 | **InstallDoctor:** plain explanations when an install fails | Common Android failure codes each have a cause and a next step, with the original status kept |
| 3 | **DeepScan:** full manifest, components, libraries and known trackers | Results match reference tools on test APKs, with coverage limits stated |
| 3 | **PackageVault:** a local library of APKs you choose | Search, tags, duplicates and export work, and deletion affects only chosen files |
| 3 | **PackageTimeline:** install history | Search, export and clearing work, and nothing leaves the phone |
| 3 | **SmartInstall:** queues, batches and recovery | A queue survives the app being closed; Android still confirms each install where required |
| 4 | **TrustProfile and InstallRules:** publishers you trust and your own checks | Trust is explicit and removable, and rules never skip Android's confirmation |
| 4 | **Optional advanced modes:** Shizuku, ADB and root | Off by default, each with its own consent, denial and removal tests |

Every release also needs settings, onboarding, a support center, bug reports, an About page, update information, an approved icon, accessibility checks, and tablet and foldable layouts.

The app will not promise silent installs, backup of other apps' private data, or unrestricted downgrades.
