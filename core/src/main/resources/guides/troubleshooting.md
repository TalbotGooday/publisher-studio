# Fix common problems

Look at the last red line in the output, then find it here.

## Quick fixes

- **Check setup**: checks the project folder, Firebase CLI and sign-in, Android SDK and
  connected devices. It changes nothing.
- **Clean**: deletes build outputs and stops idle Gradle processes. Use it when a build keeps old
  values or behaves oddly. The next build takes longer.
- **Restart adb**: use it when a connected device is missing or shown as `offline`.

## Build

- **gradlew not found**: the project path must be the folder that contains `gradlew`.
- **SDK location not found**: add `sdk.dir=/path/to/Android/Sdk` to the project's `local.properties`,
  or open the project in Android Studio once.
- **Old values after changing local.properties**: run **Clean**, then build again.
- **Failed to exec spawn helper** or **Could not connect to Kotlin compile daemon**: Java was updated
  while Gradle was running. Run `./gradlew --stop` in the Android project. This also stops other
  Gradle builds that are running.
- **No APK found under build/outputs**: check the Gradle task, and clear **APK name filter** if it's set.

## Firebase

- **Firebase CLI not found**: install it with `npm install -g firebase-tools`. It needs Node.js 20 or newer.
- **Not logged in**, or an authentication error: run `firebase login` in a terminal.
- **Permission denied (403)**: the signed-in account has no access to this Firebase project. Check it
  with `firebase login:list`.
- **App not found (404)**: check the Firebase App ID, then open **App Distribution** in Firebase
  console and click **Get started**.

## Device

- **No device/emulator connected**: start an emulator, or connect a phone with USB debugging turned on
  and accept the prompt on its screen. `adb devices` must list it as `device`.
- **Device unauthorized**: unlock the phone and accept the USB debugging prompt. No prompt? Choose
  **Revoke USB debugging authorizations** in Developer options, then reconnect the cable.
- **INSTALL_FAILED_UPDATE_INCOMPATIBLE**: the installed app was signed with another key. Uninstall it
  first. This deletes the app's data on the device.
- **INSTALL_FAILED_VERSION_DOWNGRADE**: the device has a newer version. Raise `versionCode` or
  uninstall the app.
- **aapt not found**: install **Android SDK Build-Tools** in Android Studio's SDK Manager.

## Google Play

See the end of the **Publish to Google Play** guide.
