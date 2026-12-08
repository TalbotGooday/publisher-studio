# Get started with Firebase

Build an Android app and send the APK to your testers through Firebase App Distribution.

## 1. Install the Firebase CLI

1. Install [Node.js](https://nodejs.org) 20 or newer.
2. Install the CLI and sign in with the Google account that has access to your Firebase project:

```
npm install -g firebase-tools
firebase login
```

3. Restart the app or the IDE, so it finds the new tools.

## 2. Prepare the Firebase project

1. Open [Firebase console](https://console.firebase.google.com) and add your Android app, if it isn't
   there yet.
2. Download `google-services.json` and put it into the app module, usually `app/`.
3. Open **App Distribution** for that app and click **Get started**. Uploads fail until you do.
4. On the **Testers & Groups** tab, create a group and add testers' emails.

## 3. Add the project here

Add the project's root folder, the one with `gradlew`. In the desktop app, drop it onto the window.
In the IDE, click **+** in the **Build, Launch & Firebase** tab. The Firebase apps and flavors are read from the project.

## 4. Send a build

1. Choose the flavor and the build type. Debug builds work too.
2. Check the application ID and select the tester groups.
3. Write release notes. Testers see them with the build.
4. Click **Build & Distribute** in the desktop app, or **Distribute** in the IDE.

The new build then appears under **Published builds**.
