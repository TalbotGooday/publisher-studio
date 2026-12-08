# Webhooks

Send a message to Telegram, Slack or your own server when a build starts, finishes or fails. Each
webhook is a `POST` request with JSON, sent on one event. For two events, add two webhooks.

## Events

- `build_started`, `build_succeeded`, `build_failed`
- `upload_succeeded`, `upload_failed`: Firebase and Google Play
- `launched`, `launch_failed`: running on a device

## Telegram

1. Create a bot with [BotFather](https://t.me/BotFather) and copy its token.
2. Add the bot to your chat and find the chat's ID.
3. Set the URL, with your token after `bot`:

```
https://api.telegram.org/bot<TOKEN>/sendMessage
```

4. Set the JSON body, with your chat ID:

```
{"chat_id": "-1001234567890", "text": "{project}: {message}"}
```

## Slack

1. Create an [incoming webhook](https://api.slack.com/messaging/webhooks) and use its address as the URL.
2. Set the JSON body:

```
{"text": "{project}: {message}"}
```

## Your own server

Leave the body empty to send every value as JSON. Add headers one per line:

```
Authorization: Bearer my-token
```

## Values for the body

- `{event}`: the event name from the list above
- `{project}`: the project name
- `{task}`: the Gradle task
- `{appId}`: the Firebase App ID
- `{message}`: the result, for example "Build succeeded"
- `{apk}`: the APK or bundle file name, for upload and launch events
- `{timestamp}`: the time in UTC

Keep them inside quotes, as in the examples.

## Good to know

- A failed webhook never fails the build. The output shows the response: `HTTP 200` means it worked.
- URLs and headers are stored unencrypted in `~/.firebase-publisher/projects.json`. Don't share that
  file if it holds tokens.
