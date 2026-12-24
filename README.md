<p align="center">
  <a href="https://notivib.vercel.app"><img src="download/banner.png" width="100%" alt="NotiVib: important pings, loud enough to notice. Three alarm screens starring Vib: On duty, Urgent, and a follow-up puzzle."></a>
</p>

<p align="center">
  <a href="https://notivib.vercel.app"><b>Website</b></a> ·
  <a href="https://notivib.vercel.app/setup.html"><b>Setup guide</b></a> ·
  <a href="https://github.com/jangkayl/NotiVib/releases/latest"><b>Download the APK</b></a>
</p>

# NotiVib

An Android app that reads incoming notifications and rings an alarm when one matches your rules, so an important message is not lost among the rest.

Built with Kotlin, Jetpack Compose, Clean Architecture + MVVM and Hilt. Android 8.0 or newer.

---

## Features

**Rules**
* Target one app or any app, with trigger keywords, ignored keywords and an optional whole-word match.
* Active days, one time window or a different window per day, including overnight windows.
* Per rule: ring the alarm, vibration only, stop after 10 minutes (off by default), keep a protected copy, mute notifications outside the schedule, and ring when the schedule starts or ends.
* Copy a rule, paste it as a new one, and back up or restore all rules.

**Alarm**
* Full-screen alarm that rings until you acknowledge it, in one of two looks: **Buddy** or **Big face**, both starring the mascot Vib.
* Schedule reminders come back as a follow-up that unlocks after a short drag puzzle: finish the picture, drag answers onto sums, put numbers in order, slide the jigsaw piece, or a 3-disc Tower of Hanoi.
* The alarm notification does not drop a banner over the alarm screen.

**Keeping track**
* Protected messages stay in one notification and an in-app inbox until you acknowledge them.
* Notification history for the apps you choose, and engine diagnostics.
* A master engine switch, and a warning when Android disconnects the notification listener.

---

## How it works

1. `InterceptorService` (a `NotificationListenerService`) receives each notification and works out what is new in it.
2. `EvaluateNotificationUseCase` checks it against the active rules: app, schedule, keywords and ignored keywords.
3. A match starts `ActiveAlarmService`, which plays the alarm sound and vibration and opens `AlarmActivity`. A protect rule also stores the message.
4. The alarm ends when you acknowledge it, or after 10 minutes if the rule says so, which leaves a "Missed alarm" notification.

Nothing runs after a reboot until the phone has been unlocked once.

---

## Project layout

```text
app/src/main/java/com/example/notivib/
├── domain/        model, repository interfaces, use cases, schedule and reminder managers
├── data/          DataStore persistence
├── framework/     services, broadcast receivers, platform helpers
├── presentation/  rules list and editor, alarm and puzzles, settings, mascot, theme
├── di/            Hilt module
├── MainActivity.kt
└── NotiVibApp.kt
```

More detail: [Technical Specification](Technical_Specification.md) and [UI/UX Design System](UI_UX_Design_System.md).

---

## Permissions

* **Notification access**: read notifications from other apps.
* **Post notifications** (Android 13+): show the alarm and status notifications.
* **Foreground service**, **vibrate**, **exact alarms**, **run at boot**: ring on time and survive restarts.
* **Display over other apps** and **full-screen notifications**: take over the screen when an alarm rings.
* **Ignore battery optimisation**: stop Android putting the engine to sleep.

---

## 📥 Download & Installation

1. On your Android phone, open the [latest release](https://github.com/jangkayl/NotiVib/releases/latest) and save the APK under **Assets**.
2. Follow the **[setup guide](https://notivib.vercel.app/setup.html)**. It walks you through installing, permissions and your first rule, with screenshots.

The app is not on Google Play, so Play Protect may block the install. The guide shows how to pause it for this APK and switch it back on afterwards. Only do that for the APK from this repository's releases.

### Build from source
1. Clone the repository.
2. Open it in Android Studio and let Gradle sync.
3. Run `./gradlew assembleDebug`, or click **Run**.

---

## Engine switch

The engine switch pauses or resumes all interception without changing your rules. When it is off, incoming notifications pass through untouched and schedule reminders stay silent.

## License

**NotiVib is not open source.** © 2026 Jhon Ryan Ledon and John Kyle Villarazo. All rights reserved.

The source code is published so you can see how the app works. You may read it, and you may install and use the app for your own personal use. Without our written permission, you may not:

- sell the app or any part of it;
- distribute, re-upload or share the APK or the source code;
- publish a modified or renamed version, including on an app store;
- reuse our name, icon, mascot (Vib) or artwork.

Third-party libraries and fonts keep their own licenses. To ask for permission, open an issue on this repository.
