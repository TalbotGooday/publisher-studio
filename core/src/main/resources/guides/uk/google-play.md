# Публікація в Google Play

Білди потрапляють у **вашу власну** Play Console за допомогою ключа, який зберігається на вашому
комп’ютері. Налаштувати це треба один раз, приблизно за 15 хвилин.

## Перш ніж почати

- Застосунок уже є в [Play Console](https://play.google.com/console), і його перший bundle завантажено
  туди вручну. Найперший bundle Google не приймає через API.
- Release-білд підписано вашим upload key: у Gradle для `release` задано `signingConfig`.
  Як це зробити, описано в інструкції **Підпис release-білдів**.

## 1. Створіть ключ у Google Cloud

1. Відкрийте [Google Cloud Console](https://console.cloud.google.com/projectcreate) і створіть проєкт
   або виберіть наявний.
2. Увімкніть для нього [Google Play Android Developer API](https://console.cloud.google.com/apis/library/androidpublisher.googleapis.com).
3. Відкрийте [Service accounts](https://console.cloud.google.com/iam-admin/serviceaccounts) і натисніть
   **Create service account**. Назва може бути будь-яка, ролі Google Cloud не потрібні.
4. Відкрийте новий акаунт, далі **Keys → Add key → Create new key → JSON**. Завантажиться файл.
5. Перемістіть файл у безпечне місце поза репозиторіями. Кожен, хто його має, може публікувати
   ваш застосунок.

Якщо створити ключ не вдається, це забороняє політика вашої організації. Попросіть її адміністратора
Google Cloud зробити виняток.

## 2. Надайте доступ у Play Console

1. Скопіюйте email сервісного акаунта. Він закінчується на `gserviceaccount.com`.
2. У Play Console відкрийте **Users and permissions → Invite new users** і вставте email.
3. У розділі **App permissions** додайте свій застосунок і дозвольте випуск у тестові треки. Випуск
   у production дозволяйте, лише якщо він потрібен.
4. Надішліть запрошення. Нові дозволи можуть запрацювати не одразу.

## 3. Підключіть ключ тут

1. У блоці **Google Play** виберіть JSON-ключ.
2. Перевірте назву пакета. Вона має збігатися із застосунком у Play Console.
3. Натисніть **Перевірити доступ**. Заразом завантажаться ваші власні тестові треки.

## Опублікуйте

1. Збільште `versionCode` у Gradle. Google Play ніколи не приймає той самий двічі.
2. Виберіть трек і напишіть, що нового.
3. Натисніть **Зібрати й опублікувати**.

Треки: `internal` для внутрішнього тестування, `alpha` для закритого, `beta` для відкритого, а
`production` для всіх. Реліз у production зберігається як чернетка, доки ви не підтвердите випуск.

## Якщо щось пішло не так

- **The caller does not have permission**: акаунт не запрошено, він не має прав на цей застосунок чи
  трек, або запрошення ще не набуло чинності.
- **Package not found**: назва пакета неправильна, або перший bundle ще не завантажено вручну.
- **Version code has already been used**: збільште `versionCode` і опублікуйте ще раз.
- **Only releases with status draft may be created on draft app**: увімкніть **Створити як чернетку**,
  доки не вийде перший реліз застосунку.
