# APK Installer engineering instructions

- Work through pull requests. `main` is protected.
- Never install, uninstall or change anything on a real phone from a script or test. The device tests are for disposable emulators in hosted CI.
- Android's own confirmation always decides. Never bypass it, Play Protect or developer verification.
- Treat every APK, archive, intent and file name as hostile. Keep the size, count and path limits, and add a test for each refusal.
- Keep these separate in code and wording: a valid signature, a known publisher, a trusted publisher and a safe app. Show unknown as unknown.
- Do not add internet access, broad storage access or `QUERY_ALL_PACKAGES` without a reviewed need. `ci/audit_app_manifest.py` guards this.
- Do not publish or distribute an APK. The owner has approved one exception: a signed release build on his own phone, where Play Protect stays on. See the README for the warning it can show.
- Do not edit `gc-ui-compose/` here. Update it from its source and record the commit in `UPSTREAM.md`.
- Never weaken or skip a test to make a check pass. Record the cause of a failure before fixing it.
- Update the files in `docs/` in the same pull request as the change they describe. Claim only what was tested, on the exact commit.
- No secrets, private host names, personal data or private app lists in code, logs, issues or documents.
