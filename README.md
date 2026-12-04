# Placement Alert

An Android app that rings a loud alarm when an opportunity (like a Google Form link) is posted in your WhatsApp placement groups, so you don't miss time-limited forms.

## The problem

Placement groups often share forms that close within an hour. A normal notification sound is easy to miss. Placement Alert plays a looping alarm at full volume, vibrates, and shows the form link so you can open it with one tap.

## Features

- Choose which WhatsApp groups to watch
- Choose keywords that trigger the alarm (e.g. `forms.gle`, `register`, `deadline`)
- Optional "ring for every message" mode for watched groups
- Custom alarm sound from any audio file on your phone
- Plays on the alarm volume stream, so it works even when the phone is on silent
- Tapping the alert opens the Google Form link (or WhatsApp if there is no link)
- Alerts show on a connected smartwatch because it mirrors phone notifications

## How it works

The app uses Android's `NotificationListenerService` to read WhatsApp notifications. For each new notification it checks:

1. Is it from WhatsApp?
2. Does the chat name contain one of your watched group names?
3. Does the latest message contain one of your keywords?

If all three match, it posts a high-priority alert and plays your alarm sound.

## Privacy

- The app has **no internet permission** and cannot send data anywhere.
- It only reads WhatsApp notifications, in memory.
- Your groups, keywords and sound file are stored locally on your phone.

## Build and install

Requirements: Android Studio, an Android phone (8.0 / API 26 or newer).

1. Clone this repo and open it in Android Studio.
2. Enable USB debugging on your phone and connect it.
3. Press **Run**.
4. In the app, finish the setup checklist: notification access, allow alerts, and disable battery restrictions.
5. Add your group names (or tap them under "Recently seen chats") and your keywords.

## Important notes

- **Do not mute** the placement groups in WhatsApp. Muted groups create no notification, so the app can't see them.
- If you are looking at the chat inside WhatsApp when a message arrives, no notification is created.
- On Xiaomi, Oppo, Vivo, OnePlus and Samsung phones, also enable autostart and set battery to "Unrestricted" for the app.
- WhatsApp may cut off very long messages in notifications, so a link at the end could be missing.
- The app only matches words. It does not understand or rank opportunities.
- Android only. iOS does not allow reading other apps' notifications.

## Project structure

| File | Purpose |
|---|---|
| `PlacementListener.kt` | Watches notifications, matches groups and keywords, plays the alarm |
| `MainActivity.kt` | Settings screen |
| `Prefs.kt` | Saves groups, keywords and sound on the device |
| `AndroidManifest.xml` | Permissions and component declarations |

## Disclaimer

This is a personal project and is not affiliated with or endorsed by WhatsApp or Meta. It does not guarantee that you will never miss a message. Do not rely on it as your only way of tracking important deadlines.

## License

MIT. See `LICENSE`.
