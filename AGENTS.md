# Gasta

## Write detailed Conventional Commits

Follow the Priva style used in Gasta commits `40ecb64` and `dfa7fb3`.
Use `git show -s --format=%B <commit>` to see the full examples.

- Start with `type(scope): imperative summary`. Name the affected feature
  and the actual change. Avoid phase numbers and generic update titles.
- After a blank line, explain the problem, the reason for the change and
  its effect on users or maintainers. Include a body even for small fixes.
- Group specifics under short descriptive headings with hyphen bullets.
  Cover relevant behavior, edge cases, data compatibility and trade-offs.
  Wrap body text near 72 columns. Keep detail proportional to the diff.
- Use a **Testing and verification** section for checks performed, results,
  devices and limitations. Distinguish added coverage from tests actually
  run. Never claim an unverified result.
- For release commits, summarize the changes since the previous build and
  end with `Release: X.Y.Z (versionCode N)` using the actual Gradle values.
  Review the staged diff and the full commit message before finishing.

## Maintain the release history

Use `documents/Gasta-Changelog.docx` as the editable source and export
`documents/Gasta-Changelog.pdf` from it. Keep both files in sync in Git.

- Record user-visible changes as work lands. Group pending changes under
  **Unreleased** if the next build is unknown. Fold them into one dated
  entry per release when the official APK is archived.
- Follow the existing chronological Priva layout. Give each version a short
  descriptive heading, Manila archive date and Android build number. Check
  the version and code against Gradle and the signed APK.
- Describe what changed for users, including any effects on existing data,
  backups or upgrades. Include relevant verified results and project notes.
  Keep private data, signing details and device identifiers out of the files.
- Refresh the introduction, date range and footer. Export the PDF, inspect
  each page and check that both files match before finishing the release.
  Documentation-only changes do not require a new app version.

## Install after implementation

After implementing and verifying an app change, build and sign the official
Gasta release APK and install it on the connected Android phone before
finishing. The owner has authorized this as the default workflow. Do not
wait for a separate installation request. Follow any more specific device
or deployment instructions in the current request.

- Discover authorized physical phones with `adb devices -l` over USB or
  wireless debugging. Select by serial at runtime. Any connected phone is
  eligible, regardless of model. Exclude emulators and deduplicate multiple
  connections to the same phone. If the user names a target, use only that
  phone. Otherwise install on each connected, authorized phone.
- Build `:app:assembleRelease` using the normal release configuration.
  Use the existing owner signing helper at
  `~/.local/share/gasta-signing/sign-release`. Verify the release signature,
  package `com.ggervzsss.gasta.app`, and version. Keep the signed APK in
  `dist/` and archive its matching R8 mapping privately.
- Use `adb -s <serial> install --user <current-user> -r <signed-apk>` to
  preserve existing app data. Never clear data, uninstall an existing app,
  downgrade, substitute a debug build or replace the signing key to force
  installation. Keep automated UI tests on an isolated test package.
- Verify the installed version on each target and report the device, version
  and APK path. If no phone is connected or deployment fails, keep the APK
  when available and explain what prevented installation.

This workflow applies to app changes. Documentation-only work and design
exploration do not require a deployment.

## Keep changes small

- Keep Android screens and state in app, financial rules in ledger and
  Room, migration and backup code in storage. Match Kotlin packages to
  feature directories. Reuse existing controls and typed screen states.
- Review files around 200–250 lines for separate responsibilities. Split
  where a boundary helps testing or reuse. Keep related code together
  and retain comments explaining money, recovery and lifecycle rules.
- Check callers in production and tests before removing code. Preserve
  persisted names and verify old data, replay and rollback when changing
  storage. Exercise large records as well as long histories.
- Check the signed APK size against the previous release. Explain new
  dependencies or duplicated resources and preserve supported devices.
