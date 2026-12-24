# Integrations

The app works alone and offline. Only GoreeCloud UI is in use today. No other integration exists yet.

| Integration | Use | Status |
| --- | --- | --- |
| GoreeCloud UI | Colors, theme and navigation, copied from a [recorded commit](../gc-ui-compose/UPSTREAM.md) | In use; visual review not finished |
| GoreeShield | Privacy controls and consent | Planned |
| Wardveil | Optional security assessment; never an automatic upload | Planned |
| GoreeCloud Mesh | Approved actions from other devices; Android still confirms | Planned |
| GoreeCloud Identity | Only for optional connected features | Planned |
| Open Sync | Non-sensitive preferences only; never APKs, history or trust decisions | Planned |
| App Store, Uninstaller, Files and Drive | Hand over or open APKs you choose | Planned |
| GoreeCloud AI | Optional explanations; never decides an install | Planned |
| Android Toolkit | Shared file and integrity code | To be assessed |

## Third-party parts

| Part | Use | License |
| --- | --- | --- |
| Android PackageInstaller | Installs and confirmation | Android platform API |
| AndroidX and Jetpack Compose | App interface | Apache-2.0 |
| Kotlin | Language and Compose compiler | Apache-2.0 |
| JUnit 4 | Tests only | EPL-1.0 |
| Google apksig 9.5.0 | Tested in CI as a possible signature verifier; not in the app | Apache-2.0 |
