# Gasta

## Development workflow

- Read the current request, check `git status -sb` and recent commits,
  then inspect the affected code and tests. Use `README.md` for the user
  experience and the changelog for shipped behavior. Keep lasting workflow
  preferences here. No separate handoff file is needed.
- If asked to audit, discuss or visualize first, stop at that stage. For
  a new flow or substantial redesign, show the proposed interactions in
  light and dark mode before implementation unless asked to proceed
  directly. Use a short motion preview when timing is the decision.
- Keep each independently reviewable change in its own commit. Preserve
  unrelated work. Only amend, rewrite history or push when requested.

## Keep the interface recognizably Gasta

- Start with the current Android app and shared controls in
  `com.ggervzsss.gasta.app.design`. Use Classic and Legacy as references
  when relevant. Preserve native Android navigation and accessibility.
- Keep Gasta's blue, typography, original illustrations and bird consistent
  across both themes. Reuse the existing glass treatment sparingly.
  Give the main amount and primary action visual priority.
- Prefer simple rows, spacing and dividers for lists. Add a card, tint,
  shadow, badge or animation only when it helps someone understand a
  grouping, state or action. Avoid nested cards, arbitrary colors and
  repeated instructions. Keep labels short and familiar.
- Check changed flows with empty and populated data, long names, large
  peso amounts and larger text. Check relevant keyboard, sheet, system
  bar and Back interactions. Compare the result with the approved design.

## Write detailed Conventional Commits

Use Gasta commit `40ecb64` as a documentation example and `dfa7fb3` as a
release example. Read both with `git show -s --format=%B 40ecb64 dfa7fb3`.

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
- Follow the chronological layout of previous Gasta changelog entries.
  Give each version a short descriptive heading, Manila archive date and
  Android build number. Check the version and code against Gradle and
  the signed APK.
- Describe what changed for users, including any effects on existing data,
  backups or upgrades. Include relevant verified results and project notes.
  Keep private data, signing details and device identifiers out of the files.
- Refresh the introduction, date range and footer. Export the PDF, inspect
  each page and check that both files match before finishing the release.
  Documentation-only changes do not require a new app version.

## Test on connected phones

- Discover authorized physical phones with `adb devices -l` over USB or
  wireless debugging. Select by serial at runtime and deduplicate multiple
  connections to the same phone. Use only the named target when specified.
  Otherwise any connected, authorized phone is eligible. Skip emulators.
- **Give a heads-up, then proceed immediately.** Before taking over the
  display, tell the owner which phone and what you will test. An unlocked,
  connected phone is available even when another app is open or the owner
  is actively using it. Do not ask for permission, wait for a reply or
  require the owner to open Gasta or return to the launcher.
- Leave calls running. Open the test target directly and verify the
  foreground before sending input. Never tap call controls or interact
  with unrelated apps. If locked or disconnected, continue other checks
  and request only the unlock or reconnection if still needed.
- Run relevant unit tests and both debug and release lint before shipping.
  Exercise affected flows on the phone in both themes where applicable.
- Build app instrumentation with `-PgastaDeviceFixture=true`, verify the
  target is `com.ggervzsss.gasta.app.verification` and pass the runner
  argument `-e disposable GastaVerification`. Use synthetic records and
  leave the owner's release and permanent debug data untouched. Restore
  temporary test settings afterward.
- After testing, remove only the disposable verification runner and
  verification target from the test phone. Check for remaining widget
  providers and recent tasks. Never remove the release or personal Debug
  app. The fixture needs real widget providers during host tests.

## Install after implementation

After implementing and verifying an app change, build and sign the official
Gasta release APK and install it on the connected Android phone before
finishing. The owner has authorized this as the default workflow. Do not
wait for a separate installation request. Follow any more specific device
or deployment instructions in the current request.

- Install on the named target only, or on each connected, authorized
  physical phone when no target was specified.
- Keep the signed universal APK for general distribution. Build it with
  `:app:assembleRelease` and use it when a phone's architecture is unknown.
- For HOT 70 and NOTE 12, install the signed ARM64 APK by default. Build
  it with `-PgastaArm64=true :app:assembleRelease` and confirm the phone
  supports `arm64-v8a`. Keep the `-arm64-v8a.apk` suffix in `dist/`.
- Sign each build with `~/.local/share/gasta-signing/sign-release`.
  Verify the signature, package `com.ggervzsss.gasta.app`, version and
  included architectures. Save each signed APK in `dist/` and archive
  its matching R8 mapping privately before building the next variant,
  since both builds share the same Gradle output paths.
- Use `adb -s <serial> install --user <current-user> -r <signed-apk>` to
  preserve existing app data. Never clear data, uninstall an existing app,
  downgrade, substitute a debug build or replace the signing key to force
  installation.
- Verify the installed version on each target and report the device, version
  and APK path. If no phone is connected or deployment fails, keep the APK
  when available and explain what prevented installation.

This workflow applies to app changes. Documentation-only work and design
exploration do not require a deployment.

## Keep the app lean and offline

- Keep Android screens and state in app, financial rules in ledger and
  Room, migration and backup code in storage. Match Kotlin packages to
  feature directories. Reuse existing controls and typed screen states.
- Review files around 200–250 lines for separate responsibilities. Split
  where a boundary helps testing or reuse. Keep related code together
  and retain comments explaining money, recovery and lifecycle rules.
- Remove obsolete paths, unused resources, redundant comments and
  duplicate logic in the area being changed. Check production, tests,
  manifests, resource references and saved data before deleting anything.
  Avoid speculative abstractions and unrelated cleanup.
- Preserve the offline manifest check that rejects Internet access.
  Prefer existing native tools and shared assets. Avoid polling and
  unnecessary redraws. Respect reduced motion and battery use. Let an
  active mascot sequence finish when covered, then wait for Home to
  return before starting another.
- Compare signed APK size with the previous release and report the delta.
  Investigate unexpected growth, justify new dependencies or assets and
  keep shrinking enabled. Preserve supported devices and artwork quality.

## Protect financial records

- Preserve persisted names and test old backups, replay and rollback when
  changing storage. Exercise large records as well as long histories.
  Check balances, spending and cash flow for missing or duplicate entries.
- For a requested migration, audit the latest data first. Keep the original
  backup private and intact, verify the converted copy and explain any
  expected changes in totals. Before an authorized restore, export the
  current ledger and check for newer records. Device testing permission
  alone never authorizes replacing personal data.
