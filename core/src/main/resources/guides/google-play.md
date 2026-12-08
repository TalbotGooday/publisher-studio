# Publish to Google Play

Builds go to **your own** Play Console, using a key that stays on your computer. You set this up
once, in about 15 minutes.

## Before you start

- The app exists in [Play Console](https://play.google.com/console), and its first bundle was
  uploaded there by hand. Google doesn't accept the very first one through the API.
- The release build is signed with your upload key: `signingConfig` is set for `release` in Gradle.
  The **Sign release builds** guide shows how.

## 1. Create a key in Google Cloud

1. Open [Google Cloud Console](https://console.cloud.google.com/projectcreate) and create a project,
   or pick an existing one.
2. Enable the [Google Play Android Developer API](https://console.cloud.google.com/apis/library/androidpublisher.googleapis.com)
   for that project.
3. Open [Service accounts](https://console.cloud.google.com/iam-admin/serviceaccounts) and click
   **Create service account**. Any name works, and it needs no Google Cloud roles.
4. Open the new account, then **Keys → Add key → Create new key → JSON**. A file is downloaded.
5. Move the file somewhere safe outside your repositories. Anyone who has it can publish your app.

If key creation is blocked, your organization's policy forbids it. Ask its Google Cloud
administrator for an exception.

## 2. Give it access in Play Console

1. Copy the service account's email. It ends with `gserviceaccount.com`.
2. In Play Console open **Users and permissions → Invite new users** and paste the email.
3. Under **App permissions** add your app and allow releasing to testing tracks. Allow production
   releases only if you need them.
4. Send the invitation. New permissions can take a while to start working.

## 3. Connect it here

1. In the **Google Play** block, choose the JSON key.
2. Check the package name. It must match the app in Play Console.
3. Click **Check access**. It also loads your custom testing tracks.

## Publish

1. Raise `versionCode` in Gradle. Google Play never accepts the same one twice.
2. Choose a track and write what's new.
3. Click **Build & Publish**.

The tracks are `internal` for internal testing, `alpha` for closed testing, `beta` for open testing
and `production` for everyone. Production releases are saved as a draft unless you confirm the rollout.

## If something goes wrong

- **The caller does not have permission**: the account isn't invited, lacks rights for this app or
  track, or the invitation hasn't taken effect yet.
- **Package not found**: the package name is wrong, or the first bundle hasn't been uploaded by hand.
- **Version code has already been used**: raise `versionCode` and publish again.
- **Only releases with status draft may be created on draft app**: turn on **Create as draft** until
  the app's first release is live.
