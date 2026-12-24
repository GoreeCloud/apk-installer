# Competitive objectives

These are goals. APK Installer does not match or beat these apps today, and their current behavior has not been tested for this document.

| Alternative | Why it matters | Goal for APK Installer | Today |
| --- | --- | --- | --- |
| Android's package installer | It has the final say on every install | Keep that, and explain more before you confirm | Single APK review works |
| [SAI](https://github.com/Aefyr/SAI) | Split APK installs | Pick the right parts for the device and explain what is missing | Cannot install split APKs |
| [InstallerX Revived](https://github.com/wxxsfxyzm/InstallerX-Revived) | Modern design and install methods | Clear native screens and honest limits for each method | Standard Android method only |
| [APKMirror Installer](https://www.apkmirror.com/apk/apkmirror/apkmirror-installer-official/) | Bundle files | Open compatible bundles without ads | Lists contents only |
| [App Manager](https://github.com/MuntashirAkon/AppManager) | Deep app inspection | Clear findings and version changes | Basic details and permissions |

## How progress is measured

- Every refused or failed install gives a cause and a next step.
- Test sets cover valid, incomplete, mixed and tampered bundles.
- Core features work offline, with no account.
- Main tasks work with a screen reader and large text.

No source is copied from these projects. SAI and App Manager use GPL licenses, so reuse would need a license review first.
