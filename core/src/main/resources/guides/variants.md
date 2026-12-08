# Flavors and several apps

How the app decides what to build and which Firebase app receives it.

## Where the values come from

- **Firebase apps** come from every `google-services.json` in the project.
- **Flavors** come from `productFlavors` in the `build.gradle` or `build.gradle.kts` next to those files.
- **The Gradle task** is put together from the flavor and the build type: `free` and Debug give
  `assembleFreeDebug`.

Added a flavor or a Firebase app? Click **Rescan variants** in the desktop app or **Rescan** in the IDE.

## Give each flavor its own Firebase app

With this in the module's `build.gradle.kts`, choosing a flavor also chooses its Firebase app. The
groups are filled in if you haven't selected any. The block needs the Firebase App Distribution
Gradle plugin.

```
productFlavors {
    create("free") {
        firebaseAppDistribution {
            appId = "1:1234567890:android:abcdef"
            groups = "qa"
        }
    }
}
```

Without it, choose the application ID yourself after switching the flavor.

## Special cases

- **Several flavor dimensions**: type the combined task in the desktop app, for example
  `assembleFreeProdDebug`.
- **Several app modules**: name the module in the desktop app's **Gradle task** field, for example
  `:us:app:assembleRelease`. Choosing a flavor or build type afterwards removes the module, and so do
  builds started from the IDE.
- **Several APKs from one task**: set **APK name filter** under **Advanced build options** to a part
  of the file name, for example `universal`.
- **Google Play**: the same flavor is used, but always as a release bundle.
