# Gasta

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
