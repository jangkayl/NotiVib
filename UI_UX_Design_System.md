# NotiVib — UI/UX Design System & Guidelines

This document serves as the single source of truth for NotiVib's user interface and user experience design.

---

## 1. Core Visual Identity

### 1.1 Color Palette
The app follows the system light/dark theme (`NotiVibTheme`) with a vibrant lime accent (`#D9FF0B`) and danger red (`#FF5043`). Alarm screens always use fixed mode-specific colours regardless of system theme. **Violet (`#7B4DFF`) is reserved for the mascot Vib only** (plus Big face's Off-duty background); no purple buttons, chips, or tinted UI chrome.

| Token | Light | Dark | Usage |
|---|---|---|---|
| **Background** | `#F0E8D9` | `#12110F` | Main app scaffolding |
| **Surface (Cards)** | `#FFFFFF` | `#1C1A17` | Rule cards, settings cards, dialogs, log cards |
| **Surface Variant** | `#E8DFCE` | `#282521` | Chips, segmented track, input fields |
| **Text Primary** | `#171412` | `#F5F0E8` | Headings, labels, primary text |
| **Text Muted** | `#6B635A` | `#A39D93` | Body descriptions, placeholders, package names |
| **Primary Fill** | `#171412` | `#F5F0E8` | Primary action buttons (`onPrimary`: `#FFF9F0` / `#141118`) |
| **Lime Accent** | `#D9FF0B` | `#D9FF0B` | Engine status card, selected tabs, active switches, Protected badge |
| **Danger** | `#FF5043` | `#FF5043` | Add `+` FAB, delete actions, intercept alarm background |
| **Bottom Bar** | `#171412` | `#1C1A17` | Floating navigation pill bar |

### 1.2 Typography
Two font families are used throughout the app:

| Font | Usage |
|------|-------|
| **Bricolage Grotesque** (`Bricolage`, Bold/ExtraBold) | Display, headlines, screen titles, rule names, alarm titles |
| **Instrument Sans** (`InstrumentSans`, Regular/SemiBold/Bold) | Body text, form labels, descriptions, chips, buttons |

### 1.3 Iconography
Icons sourced from Material Symbols and custom vector icons:

| Icon | Usage |
|------|-------|
| `mop` | Clear history |
| `list_alt_add` | Add to log/history |
| `ecg_heart` | Engine diagnostics |
| `arrow_back_ios_new` | Back navigation |
| `Icons.Outlined.Delete` | Delete rule (red tint) |
| `Icons.Outlined.Search` | App search in selector |
| `Icons.Outlined.Apps` | "Any App" target |
| `Icons.Outlined.ArrowDropDown` | App selector expand |
| `Icons.Outlined.Settings` | Navigate to settings |
| `Icons.Outlined.Security` | Permissions screen icon |

**App icon** (adaptive, `ic_launcher_foreground.xml` on `#141118`): Vib peeking from the bottom edge, wide-eyed with a round mouth, under a hand-drawn lime (`#D9FF0B`) "notivib". The 72dp visible area holds the whole drawing, so round masks do not clip it. The notification small icon stays the one-colour Vib silhouette (`ic_stat_vib`).

### 1.4 Shape System
| Element | Corner Radius |
|---------|--------------|
| Cards | `24dp` rounded |
| Text fields | `12dp` rounded |
| Buttons (primary) | Pill (`99dp`) |
| Settings buttons | `24dp` rounded |
| Day circles | `CircleShape` |
| Confirm dialogs | `28dp` rounded |
| App selector dialog | `24dp` rounded |

---

## 2. Screen & Component Architecture

### 2.1 Permissions Screen (Onboarding)
Shown when required permissions are missing. Blocks access to the main app until granted.
- Centered layout with security icon, welcome text, and description.
- Permission cards for: System Notifications, Battery Optimization, Notification Interception.
- Each card has icon, title, description, and forward arrow. Tapping opens the relevant system settings.

### 2.2 Rules List Screen (Homepage)
- **Top App Bar**: Engine indicator and brand text on left (indicator is green only when notification access, the engine switch and the listener connection are all up). Protected-messages shield with count badge (badge sits on the shield icon inside the button, "99+" above 99), Diagnostics (`ecg_heart`) and Settings (`gear`) icons on right.
- **Tab Navigation**: Full-width segmented control with "Active (n)" and "Inactive (n)" tabs. Selected tab uses primary accent color.
- **Rule Cards**:
  - Display: App icon, app name, package name, rule name, "Protected" badge (oblong pill when `protectNotification` is enabled), trigger keywords (displayed as oblong chip pills, max 3 + "+N more" overflow pill), active days as three-letter names ("Mon • Tue • Sat", or "Everyday"), status indicators.
  - Active rules: Bright accent background with dark text.
  - Inactive rules: Dark surface (`#444444`) background with light text.
  - Tap to navigate to EditRuleScreen.
  - Toggle switch to enable/disable without opening editor.
  - Dropdown menu (⋮) options: "Edit Rule", "Copy Rule" (copies rule payload to clipboard as JSON), and "Delete Rule". Pasting a copied rule opens the editor as a new, unsaved rule (title "New Rule", no Delete, Back warns); invalid pasted content shows a toast with the reason.
- **FAB**: Large circular floating action button (`#D9FF0B`) with a `+` icon, bottom-right. When clicked, it animates (rotates 45 degrees) and expands an upward menu with two mini-FAB options: "Create Manually" and "Paste Copied Rule".
- **Empty State**: Centered message when no rules exist in the current tab.

### 2.3 Edit / Create Rule Screen
- **Top App Bar**: Back arrow, "Edit Rule" or "New Rule" title, red Delete icon (edit mode only).
- **Form Fields** (scrollable):
  1. **Rule Name** — Text field with placeholder "e.g. Work Rule"
  2. **Intercept All Notifications** — Switch toggle. Defaults ON for new rules, OFF when editing an existing rule that already has trigger keywords. When ON, matches every notification from the target app and hides the Trigger Keywords group (its chips are kept in memory so toggling back OFF restores them). Ignored Keywords stay visible and are saved in both modes. A rule can be saved with an empty keyword when this is enabled.
  3. **Trigger Keywords** — Dynamic chip/tag input. Type text & tap `+` (or press keyboard Done) to add chip. Each chip features an `✕` remove button. Hidden while "Intercept All Notifications" is ON.
  4. **Ignored Keywords** — Dynamic chip/tag input for exclusion keywords. Helper text: "Notifications containing these words will be skipped even if they match trigger keywords." Always visible. Below it, a "Match whole words only" checkbox (shown when trigger keywords are in use or ignored keywords exist; off by default) stops "art" matching "party".
  5. **Target Application** — Card-style selector showing app icon, name, and package. Tapping opens full-screen dialog with search bar and scrollable app list. "ALL APPLICATIONS" option at top.
  6. **Active Days** — Row of 7 circular toggles (Mo, Tu, We, Th, Fr, Sa, Su; two-letter labels so Tuesday and Thursday, Saturday and Sunday cannot be confused). Active: `#D9FF0B` with black text. Inactive: `#5B5B5B` with white text. Minimum 1 day must remain selected.
  7. **Custom Schedule Per Day** — Checkbox to enable per-day time windows. When disabled: single global Start/End time picker. When enabled: per-day rows with individual start/end time buttons. A day without its own window shows the global window (what the engine uses). An end time of 24:00 opens the picker at 23:59.
  8. **Ring Alarm** — Switch toggle. Enables audio/vibration alarm when rule matches.
  9. **Protect Notification** — Switch toggle ("Protect notification (stays until you acknowledge)"). Adds each new message as its own row (one entry per message, so two alerts with the same title both appear) in a single un-swipeable grouped summary notification ("N protected messages") that remains until "Acknowledge all" is tapped. Keeps up to 200 messages; when the oldest is dropped the notification says "N oldest dropped (limit 200)". Ongoing, progress, media and active-call notifications are not collected by Any-app intercept-all rules.
  - **Stop after 10 minutes** — Switch in the same card, shown when Ring Alarm or schedule reminders are on. Off by default: the alarm rings until acknowledged.
  10. **Remind When Schedule Starts/Ends** — Checkbox option.
  11. **Mute Notifications Outside Schedule** — Checkbox option. Silently deletes notifications from the target app outside the active window. Hidden for Any-app rules (muting never applies to them) and not counted as an action there.
  12. **Vibration Only Mode** — Switch toggle. Disables audio alarm.
- **Guardrail**: Saving is blocked with a validation message if Ring Alarm, Protect Notification, and Mute Notifications Outside Schedule are all disabled (the rule would do nothing; for Any app, mute does not count).
- **Ring-for-everything confirmation**: Saving a rule with Any app + Intercept All + Ring Alarm asks "Ring for everything?" ("Keep Editing" accent / "Save Anyway" grey).
- **State**: Editor fields survive rotation. A protected-notification tap while editing opens the Unsaved Changes dialog instead of discarding. System Back on the editor behaves like the Back arrow.
- **Bottom Bar**: "Cancel" text button + "Save Rule" filled button (`#D9FF0B`).
- **Unsaved Changes Dialog**: Warns before navigating away with unsaved edits. "Keep Editing" (accent) / "Discard" (red) buttons.
- **Delete Confirmation Dialog**: "Delete Rule?" with warning text. "Cancel" (accent) / "Delete" (red) buttons.
- **Time Picker Dialogs**: 24-hour clock dial by default with a keyboard toggle, titled "Select start time" / "Select end time", lime "OK" button.

### 2.4 Settings Screen
- **Top App Bar**: Back arrow, "Settings" title.
- **Engine Status Card**: Status indicator dot (green=active, red=suspended), "Engine active"/"Engine suspended" text, toggle switch. While active, Vib sits still and gives a short buzz-like wiggle every 3 to 6 seconds (no running animation in between, to save battery) (`idleTick`). The mascot in confirm dialogs and in Engine diagnostics instead breathes very slightly for as long as the pop-up is open (`idleBreath`).
- **Persistent Notification Card**: Toggle to keep foreground notification visible.
- The screen scrolls, so every card stays reachable on small screens.
- **Permission Cards** (shown conditionally when permissions are missing):
  - Display Over Other Apps — Full-width "Grant Permission" button.
  - Full-Screen Alarms (Android 14+, when not allowed) — Button opens the system full-screen-intent setting.
  - Battery Optimization — Shown from the real system state (even if onboarding was skipped); "Allow Usage" button.
- **Backup & Restore Rules**: Import first shows a preview dialog (new / replaced counts; rules that mute outside their schedule are listed in a red-tinted box) before anything is saved.
- **App Storage & Maintenance**: Clears cache, system, connection and intercept logs; protected messages are kept.

### 2.4b Protected Messages Screen
- **Header**: Back arrow, "Protected Messages" title (up to 2 lines) and "N pending" below it, then an "Acknowledge all" icon button. The header is a growing row, not a fixed-height app bar, so nothing clips at large font scales.
- A notice box above the list says "N oldest messages were dropped (limit 200)" when the cap evicted messages.
- Cards: one per message with app, rule chip, time, text, "Open App" and "Acknowledge".

### 2.5 Notification History Screen
- **Top App Bar**: Back arrow, "Notification History" title. Action icons: `list_alt_add` (toggle tracked apps) and `mop` (clear history) on right.
- **No tabs**: this screen shows only the intercept log, with a search field. System logs are in the Engine Diagnostics dialog opened from the home screen (`ecg_heart`).
- **List Items**: Rounded cards (`#444444`) showing app name, title, text, timestamp, and matched rule info. Tap a card to reveal "Delete Log" (there is no swipe-to-delete).

### 2.6 Alarm Activity (Full-Screen)
- Full-screen edge-to-edge overlay supporting two looks selected in Settings: **Buddy** (`VibMascot` + `#FFF9F0` card) and **Big face** (`BigFace` top illustration). The message or teaser area scrolls and fades at any cut-off edge, so the button stays reachable on short screens. No keyboard is used. Back is ignored. The screen is its own task, hidden from Recents, and closes itself as soon as no alarm is ringing.
- **Vib Moods & Animations** (`animated = true`, disabled when `ANIMATOR_DURATION_SCALE == 0f`, stops when screen leaves):
  - **Buddy**: `ALERT` (intercept, `#FF5043`, shake + jump), `CALM` (schedule start, `#D9FF0B`, breath + glance + hop), `SLEEP` (schedule end, `#FFC93C`, slow breath + floating `Zz`), `DOUBT` (follow-ups, `#FF63A1` / `#0F766E`, tilt + scanning pupils + brow lift), `HAPPY` (swaps in when the teaser is solved, with a hop).
  - **Big face**: `ALERT` (intercept, `#FF5043`, brow drop + shake), `ON` (start, `#D9FF0B`, Vib's own calm face at full size: glinting eyes, arched brows, small smile; eye open + pupil drift), `OFF` (end, `#7B4DFF` white text, floating lids/mouth + `Zz`), `DOUBT` (follow-up start, `#FFDD12`, scanning pupils + brow lift), `SUSPICIOUS` (follow-up end, `#FF63A1`, squint + scan; closed smiling eyes and a smile when the teaser is solved).
- **Follow-up teasers** (drag only, deliberately easy, one picked at random): *Finish Vib* (six loose pieces under a faint picture), *Sums* (drag each answer onto its sum), *Order* (six two-digit numbers, smallest to largest), *Slide* (jigsaw gap filled with a slider), *Tower of Hanoi* (3 discs, lime foot on the goal peg). A wrong drop goes back.

---

## 3. Interaction & UX Guidelines

- **Contrast**: Text on neon green (`#D9FF0B`) background must be dark.
- **Feedback**: All interactive elements have ripple effects and clear visual state changes.
- **Switching the engine off**: the Settings card fades from lime over 600 ms while Vib slumps flat, settles back and falls asleep.
- **Engine off**: every rule card is drawn gray and faded (`GrayedOut.kt`); cards stay tappable so rules can still be edited.
- **Explain before enabling** (`ExplainFirst.kt`): persistent notification, unrestricted battery, notification access, display over apps, full-screen alarms, autostart and pop-up permissions, Mute outside schedule and Stop after 10 minutes open a pop-up saying what it does; nothing changes until it is confirmed. Turning them off is immediate.
- **Clearing a list** (Notification History, Engine diagnostics): rows slide off to the right one after another (`SweepOut.kt`), then the list is cleared.
- **Destructive Actions**: Protected behind confirmation dialogs. Final action styled in red (`#FF5043`).
- **Unsaved Changes**: Back navigation from edit screen warns if there are unsaved changes.
- **Back**: System Back returns Settings, History and Protected Messages to the home screen.
- **Minimum Constraints**: At least 1 active day must remain selected when toggling day circles.
- **Consistent Spacing**: `24dp` between major sections, `8dp` between labels and their fields, `16dp` between option rows.
- **Clickable Rows**: Checkbox/switch rows are fully clickable (not just the control itself).
