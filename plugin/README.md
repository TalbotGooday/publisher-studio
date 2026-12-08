# Firebase Publisher — Android Studio plugin

Build an Android app and upload the APK to Firebase App Distribution, or install and launch it on a
device. Everything is done from a panel in Android Studio.

## Requirements

- Android Studio 2024.2 or newer.
- Firebase CLI, installed and logged in:
  ```bash
  npm install -g firebase-tools
  firebase login
  ```
  The Firebase CLI needs Node 20 or newer. If the plugin can't run it, it shows a warning with a
  link to the [installation guide](https://firebase.google.com/docs/cli#install_the_firebase_cli)
  when the tool window opens.
- For **Run on Device**: the Android SDK (`adb`) and a connected device or emulator.

## Install

1. Get `plugin-1.0.0.zip`. Ask the team for it, or build it yourself from this repo:
   ```bash
   ./gradlew :plugin:buildPlugin   # → plugin/build/distributions/plugin-1.0.0.zip
   ```
2. In Android Studio, open **Settings → Plugins → ⚙ → Install Plugin from Disk…** and pick the zip.
3. Restart Android Studio.

## Where to find it

The plugin is a tool window, not an entry in the **Tools** menu. Open it in either of these ways:

- **View → Tool Windows → Firebase Publisher**.
- Click the **Firebase Publisher** icon (an upload arrow) on the right-hand sidebar.

The toolbar has these controls, from left to right:

| Control | What it does |
|---|---|
| **Distribute** | Build the APK and upload it to Firebase App Distribution |
| **Run on Device** | Build the APK, install it and launch it via `adb` |
| **Clean** | `gradlew clean` plus stopping idle Gradle daemons, so the next build starts from scratch — use after changing `local.properties` |
| **Stop** | Cancel the running task |
| Project picker | Choose which configured project to build |
| App picker | Choose the Firebase app (applicationId) to upload to |
| Groups | Choose the tester groups, loaded from Firebase |
| **+** / ✎ / **−** | Add, rename or remove a project |
| 🌐 **Webhooks…** | Per-event webhooks (POST JSON) for the project; shared with the app and CLI |
| **Rescan** | Re-read the flavors and Firebase apps from disk |

Below the toolbar:

- **Flavor**, **Build type** and **Release notes** for the next build.
- **Published builds**: the releases already in App Distribution for the selected flavor's Firebase
  app, newest first. Double-click one to open it in the Firebase console.

Build and upload output goes to the standard **Run** tool window; its Stop button cancels the task.
Messages outside a run (project added, groups reloaded) show up as IDE notifications.

The choices you distributed with last (project, flavor, build type, groups, release notes) are
remembered and preselected next time.

## Add your first project

Choose either of these:

- **Automatic.** Open the Android project in Android Studio and press **Distribute**. If the
  project isn't configured yet, the plugin analyzes the open folder and adds it.
- **Manual.** Click **+ (Add Project)** and select the project's root folder, the one that
  contains `gradlew`.

Either way, the plugin reads every `google-services.json` in the project. From those files it picks
up the Firebase apps (one per applicationId) and the product flavors.

Optional: click ✎ to give the project a friendlier name.

## Your first build

1. In the toolbar, pick the **Project** and the **App** (applicationId).
2. Below, pick the **Flavor** and the **Build type**, and optionally enter **Release notes**.
3. Open **Groups** and tick the tester groups that should receive the build.
4. Click **Distribute**.
5. Follow the Gradle build and the upload in the **Run** tool window. When it succeeds, the new
   release appears under **Published builds**.

To try a build on your own device instead, click **Run on Device**.

## Good to know

- Project settings live in `~/.firebase-publisher/projects.json`. The desktop app and the `fbpub`
  CLI use the same file, so a project configured in one is available in the others.
- If you added a flavor or a Firebase app, click **Rescan**.
- **"Failed to exec spawn helper"** / **"Could not connect to Kotlin compile daemon"**: the JDK was
  updated while a Gradle daemon was still running on the old one. Run `./gradlew --stop` in the
  Android project and build again.
