<p align="center"><img src="download/icon.svg" width="128" alt="NotiVib icon: Vib peeking under the word notivib"></p>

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

You can install NotiVib directly on your Android device or build it from source.

### Option 1: Direct APK Download
Download the latest APK directly from our official Google Drive folder:
👉 **[Download NotiVib APK here](https://drive.google.com/drive/folders/1MkSZoYEB-yaJ9XSat125DIVbM10n1UHB?usp=sharing)**

### Option 2: Build from Source
1. Clone the repository.
2. Open in Android Studio Iguana (or newer).
3. Let Gradle sync and resolve Dagger Hilt dependencies (`ksp` plugin).
4. Build the APK via `./gradlew assembleDebug` or click the green **Run** arrow.
5. *Note: The app requires a physical device or an emulator with Google Play Services to simulate real incoming notifications.*

---

## 🛡️ Setup & Bypassing Google Play Protect

Because NotiVib is an aggressive system-level interceptor that you are side-loading outside of the Google Play Store, Android's Play Protect will flag it as an "Unsafe App". This is expected behavior for custom background services. 

To successfully install the app, follow these steps to temporarily disable Play Protect:

1. Open the **Google Play Store** app on your device.
2. Tap your profile icon in the top right and select **Play Protect**.
3. Tap the **Settings (gear icon)** in the top right corner.
4. Toggle off **Scan apps with Play Protect** (and tap **Turn off** to confirm).
5. Install the NotiVib APK. 
6. Once installed, grant the permissions the onboarding screen asks for; Settings shows cards for any that are still missing (overlay, full-screen alarms, battery).

*(Images demonstrating the bypass process)*

![Example Installation Error](download/0.jpg)
*If you see an "App not installed" or "Blocked by Play Protect" error like this, you must disable the protection first.*

![Step 1](download/1.jpg)
*Step 1: Open the Google Play Store, tap your profile picture, and navigate to the **Play Protect** menu.*

![Step 2](download/2.jpg)
*Step 2: Tap the **Settings (gear icon)** located in the top right corner of the Play Protect screen.*

![Step 3](download/3.jpg)
*Step 3: Toggle off **Scan apps with Play Protect**. You can now successfully install the APK!*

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
