# Вебхуки

Надсилайте повідомлення в Telegram, Slack або на власний сервер, коли білд починається, завершується чи
падає. Кожен вебхук — це запит `POST` із JSON на одну подію. Для двох подій додайте два вебхуки.

## Події

- `build_started`, `build_succeeded`, `build_failed`
- `upload_succeeded`, `upload_failed`: Firebase і Google Play
- `launched`, `launch_failed`: запуск на пристрої

## Telegram

1. Створіть бота через [BotFather](https://t.me/BotFather) і скопіюйте його токен.
2. Додайте бота в чат і дізнайтеся ID чату.
3. Вкажіть URL зі своїм токеном після `bot`:

```
https://api.telegram.org/bot<TOKEN>/sendMessage
```

4. Вкажіть тіло JSON зі своїм ID чату:

```
{"chat_id": "-1001234567890", "text": "{project}: {message}"}
```

## Slack

1. Створіть [incoming webhook](https://api.slack.com/messaging/webhooks) і вставте його адресу як URL.
2. Вкажіть тіло JSON:

```
{"text": "{project}: {message}"}
```

## Власний сервер

Залиште тіло порожнім, щоб надіслати всі значення як JSON. Заголовки додавайте по одному в рядку:

```
Authorization: Bearer my-token
```

## Значення для тіла

- `{event}`: назва події зі списку вище
- `{project}`: назва проєкту
- `{task}`: задача Gradle
- `{appId}`: Firebase App ID
- `{message}`: результат мовою інтерфейсу, наприклад «Білд успішний»
- `{apk}`: назва файлу APK або bundle, для подій завантаження й запуску
- `{timestamp}`: час в UTC

Пишіть їх у лапках, як у прикладах.

## Варто знати

- Помилка вебхука ніколи не зупиняє білд. Відповідь видно в журналі: `HTTP 200` означає, що все спрацювало.
- URL і заголовки зберігаються незашифрованими в `~/.firebase-publisher/projects.json`. Не діліться цим
  файлом, якщо в ньому є токени.
