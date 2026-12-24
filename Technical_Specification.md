# Technical Specification: NotiVib — Notification Alarm Interceptor

## Executive Summary
NotiVib is a persistent Android application that continuously monitors incoming device notifications and triggers a robust, un-ignorable hardware alarm (audio and vibration) when user-defined conditions are met. It supports schedule-based interception, per-app rules with keyword filtering, ignored keywords for fine-grained exclusions, focus-mode muting outside active schedules, and schedule reminders. The UI follows the system light or dark theme and is built with Jetpack Compose and Material 3.

## Architecture
The application strictly adheres to **Clean Architecture** combined with **MVVM** (Model-View-ViewModel).

### 1. Presentation (UI) Layer
- Built entirely with **Jetpack Compose** and **Material 3**.
- **Theme**: Follows system light/dark theme (`NotiVibTheme`: `#F0E8D9` warm sand light background with white cards, `#12110F` dark background, `#D9FF0B` lime accent, `#FF5043` danger). Alarm screens use fixed high-contrast colours independent of system theme.
- **Typography**: `Bricolage` (Bricolage Grotesque Bold/ExtraBold) for display/headline/titleLarge, `InstrumentSans` (Regular/SemiBold/Bold) for body and labels.
- **ViewModels**: Manage state via Kotlin `StateFlow`. `RulesListViewModel` handles all rule CRUD operations.
- **Navigation**: State-driven navigation via `AppNavigation` composable with `Destination` enum (RulesList, Logs, Settings, EditRule, ProtectedNotices). Destination, the editor target (`EditorTarget`: rule JSON via `RuleSerialization` plus an `isNew` flag, so a pasted rule is "new with content") and the editor's fields use `rememberSaveable`, so rotation keeps edits. `MainActivity` reads its intent destination only when `savedInstanceState == null`. A protected-notification tap while editing goes through the editor's unsaved-changes dialog (`leaveRequest` / `pendingDestination`). `BackHandler` returns Settings, History and Protected Messages to the list; the editor always handles Back. If the notification permission is permanently denied (no rationale after a request), onboarding opens the app's notification settings (`shouldOpenNotificationSettings`).
- **Screens**:
  - `EditRuleScreen` — Full rule editor (keywords, ignored keywords, whole-word toggle, app selector, schedule, options). Pure helpers live in `EditorLogic.kt` (`editorWindowFor` falls back to the global window like the engine, `shouldWarnRingForEverything`, `hasRuleAction`, picker clamp to 23:59, saved-state encoders). Ignored keywords are always editable and saved, also with intercept-all. Mute is hidden for Any-app rules and does not count as an action. Saving Any app + intercept-all + ring asks for confirmation. Pasted rules (`parsePastedRule`: `parseRule` + `validationError`, fresh id) open as new and unsaved, without Delete.
  - `SettingsScreen` — Scrollable. Engine toggle (lime card with `VibMascot`), persistent notification toggle, **Interception look** selector (`Buddy` / `Big face`, persisted via `EngineState.getAlarmLook`/`setAlarmLook`), permission cards (overlay, full-screen intent on Android 14+ via `canUseFullScreenIntent`, real battery-optimization state from `isReallyIgnoring` even if onboarding was skipped, Xiaomi), rules backup/restore with an import preview dialog (`previewImport` then `commitImport`; counts of new/replaced rules, muting rules highlighted), and "Clear Cache & All Logs" using the ViewModel's log repository (also clears connection logs; protected messages are kept). Logic in `SettingsLogic.kt`.
  - `NotificationLogScreen` — Intercepted notification history and system logs
  - `RulesListScreen` — Active/Inactive tabs, rule cards (days as "Mon • Tue"), FAB for new rules; the home engine indicator is active only when notification access, the engine switch and `InterceptorService.connectionState` are all true. The protected-messages badge is a `BadgedBox` around the `Icon` inside its `IconButton` (shows "99+" above 99).
  - `ProtectedNoticesScreen` — Dedicated in-app inbox displaying protected notifications with full unclipped text, direct app launching, and individual or bulk acknowledgment. Its header is a plain growing `Row` (not a fixed-height `TopAppBar`) so the title and "N pending" never clip at large font scales; "Acknowledge all" is an icon button with a content description. A notice shows the persisted dropped counter (`ProtectedNoticeRepository.dropped`) when the 200 cap evicted messages.
  - `AlarmActivity` — Full-screen alarm display (not exported; own task via `singleInstance`, empty `taskAffinity`, `excludeFromRecents`, `adjustResize`). It holds no data of its own: it renders `AlarmState.snapshot` (`AlarmEntry` carries optional `packageName`, `messageText`, `messageSender`, `boundaryMinute`, `endMinute`, `ruleKeywords`) in either **Buddy** (`VibMascot`) or **Big face** (`BigFace`) look via `AlarmContent.kt`, and calls `finishAndRemoveTask()` whenever no alarm is ringing (on creation, on restore, and when the state clears), so acknowledging from the screen or the notification can never leave a stale alarm screen behind. Scrollable. Follow-ups stay locked until a drag teaser is solved; one of five is picked per alarm (`PuzzleContent.kt`, seeded by the alarm start time: Vib picture pieces, answers onto sums, numbers into order, slide jigsaw, 3-disc Tower of Hanoi), and progress survives recreation.
  - Backup: rules (`rules_prefs`) are backed up; notification logs, protected notices and engine/reminder SharedPreferences are excluded from cloud backup and device transfer via `backup_rules.xml` / `data_extraction_rules.xml`
  - `PermissionsScreen` — Onboarding flow for required permissions

### 2. Domain Layer
Pure Kotlin modules containing core business logic. No Android framework dependencies.

- **Models**:
  - `AlarmRule` — Complete rule definition with 18 fields including schedule, keywords, ignored keywords, mute mode, ring alarm flag, protect notification flag, `matchWholeWord` (per-rule whole-word keyword matching, default off, absent in old JSON), `autoStop` (per rule, default off, absent in old JSON: the alarm rings until acknowledged), and custom time windows per day. `joinKeywords` is the inverse of `parseKeywords`: a lone keyword containing a comma is saved with a trailing `|||` so it is not re-split.
  - `TimeWindow` — Per-day custom start/end time (minute-of-day).

- **Use Cases**:
  - `EvaluateNotificationUseCase` — Core evaluation engine. Checks incoming notifications against all active rules. Returns `TriggerAlarm`, `Mute`, or `Ignore`. `TriggerAlarm` carries every matching rule (`matches: List<RuleMatch>`), so a protect-only rule listed before a ring rule no longer hides the ring rule. The interceptor performs `protectRule` (first match with protect on) and `ringRule` (an audible rule beats a vibration-only one) independently; `rule` and `matchedKeywords` are the first match. Supports:
    - Per-app or "ANY" app targeting
    - Trigger keyword chip/tag matching (title + text) with delimiter-aware parsing (`|||` delimiter, `,` legacy fallback)
    - Ignored keyword chip/tag exclusion (`|||` delimiter, `,` legacy fallback)
    - Unicode-insensitive comparison: title, text and keywords are NFKC-normalized and lowercased for matching only (`TextNormalizer.kt`); stored and displayed text is unchanged. Substring matching by default; with `matchWholeWord` a match must sit at a text edge or next to a non-letter/digit character. Before comparing, invisible format characters are dropped, runs of whitespace and line breaks become one space, and curly quotes become straight. When an update carries several new messages, each rule's keywords and ignored keywords are checked within one message at a time (an ignored word in the title or conversation name still suppresses all of them).
    - `isNoise` flag: intercept-all rules (no trigger keywords) skip noise notifications and a noise notification is never muted; keyword rules still match it. The history log names the ringing rule (`loggedRule`), not the first match. An ongoing status notification is evaluated again when its words change (digits are disregarded, so timers and counters do not repeat); progress, media and group-summary notifications are evaluated once per key.
    - Schedule evaluation via the single shared definition in `RuleSchedule.kt` (`isActiveAt`: windows belong to their start day, overnight windows spill into the next day, end minute inclusive, start == end or 0-1440 = all day; custom per-day windows via `windowFor`). The clock comes from an injected `NowProvider`.
    - Focus-mode muting outside schedules (`muteOutsideSchedule`). Any match beats mute; only an app-specific rule currently inside its schedule suppresses muting ("Any app" rules never do).
  - `SaveRuleUseCase` — Persists a rule to DataStore
  - `DeleteRuleUseCase` — Removes a rule by ID
  - `GetRulesUseCase` — Returns reactive Flow of all rules

- **Managers**:
  - `ScheduleManager` — Evaluates all rules (using `isActiveAt` and `occurrences`, offsets -1..7) to determine if interception should be active. Schedules `AlarmManager` exact alarms for the next schedule state transition. Returns `true` if any rule is currently active OR any rule has `muteOutsideSchedule` enabled.
  - `ScheduleReminderManager` — Schedules start/end reminder notifications for rules with `remindSchedule` enabled. Boundaries come from `nextReminderBoundaries` (an END is skipped if the rule is still active a minute later, a START if it was active a minute earlier, so back-to-back windows and all-day-everyday rules do not ring). Uses per-rule request codes derived from rule ID hash. Falls back to inexact alarms when `canScheduleExactAlarms()` is false. Tracks each armed reminder's expected trigger time via `ReminderStateStore` and exposes `rescheduleAll(context, rules)`, which detects reminders that silently failed to fire (logged as `MISSED` once 10 minutes overdue) before re-arming every rule. A sweep leaves a reminder that came due within the last 10 minutes and has not fired untouched (`shouldRearm`, Doze or inexact delivery can be late); a direct rule save or Restart Engine still re-arms immediately. `cancelAlarm` cancels request codes 1-4 (reminders and follow-ups). Pure rules live in `ReminderPolicy.kt`. All reminder lifecycle events (`Armed`/`Fired`/`FAILED`/`DROPPED`/`MISSED`) are written to the system log via `ReminderDiagnostics`, prefixed `[Reminder]`.
  - `ProtectedNoticeManager` — Manages a single ongoing native status notification (fixed id 3, `IMPORTANCE_DEFAULT` channel, no sound/vibration) summarizing pending protected messages newest-first via `NotificationCompat.InboxStyle` (bold app name via spans, not HTML, so text containing `<` survives). Collapsed it reads "N protected messages" / "<apps>. Stays until acknowledged.". Tapping it opens NotiVib into `ProtectedNoticesScreen`. "Acknowledge all" clears all pending notices. `suspend refresh(context)` re-reads storage and posts or cancels the notification under a `Mutex`, so a stale refresh cannot bring it back after an acknowledge; it also shows "N oldest dropped (limit 200)" when the cap evicted notices. `restoreAll` additionally cancels legacy per-notice notifications. `acknowledgeSingle(context, key)` removes one notice and refreshes.

### 3. Data & Framework Layer

- **Data Persistence**:
  - `RulesDataStore` — Preferences DataStore with manual JSON serialization/deserialization of `AlarmRule` list. Supports atomic read-modify-write operations. All fields are backward-compatible using `optString`/`optBoolean`/`optInt` for graceful migration.
  - `RuleRepositoryImpl` — Thin wrapper exposing DataStore as `RuleRepository` interface. `saveRules(rules)` merges a whole import by id in one DataStore edit.
  - **Corruption handling** — Unreadable stored rules JSON reads as "no rules", but the raw text is copied to the `rules_unreadable_backup` key before any write replaces it. A corrupt rules file is replaced with preferences that already carry the ISO-days-migrated flag (otherwise `migrateIfNeeded` would shift newly created rules' days). The logs and protected-notices stores are replaced with empty preferences. Log writes run on a `SupervisorJob` scope with an exception handler, and the startup migration is guarded, so I/O failures cannot crash the app. Stored rules are never validated on load.
  - **Rule validation / import** — `AlarmRule.validationError()` (`domain/model/RuleValidation.kt`): non-blank id, start/end 0..1440 (1440 = end of day), non-empty `activeDays` within 1..7, custom window keys 1..7 with minutes 0..1440. `RuleSerialization.parseRule`/`serializeRule` handle a single rule. `ImportRulesUseCase` has `preview(json)` (parse + validate, counts of new/replaced/muting rules, no writes), `commit(preview)` (one `saveRules` call) and `invoke(json)` (both). Any invalid rule rejects the whole file with a reason; duplicate ids in a file: last wins.
  - `ProtectedNoticeRepository` — Preferences DataStore (`protected_notices_prefs`) storing up to 200 protected messages (`MAX_PROTECTED_NOTICES`), one notice per message. Notice key = system notification key (includes user id, so work-profile and cloned copies differ) + message time + content hash (`protectedNoticeKey`); older stored notices keep their `package|title` key and still parse. `upsertAll` adds a batch in one write; each eviction at the cap increments a persisted dropped counter (cleared on acknowledge all or when the list empties) shown in the status notification.

- **Services**:
  - `InterceptorService` (NotificationListenerService) — Every posted notification is read by `NotificationInputReader` (all extras reads guarded; titles read as `CharSequence`) and pushed to one unlimited `Channel` with a single consumer, so messages are handled in arrival order. The consumer asks `NotificationTracker` (in-memory, per notification key, capped at 500 keys) what is new: chat (MessagingStyle) updates only evaluate messages absent from the previous snapshot (first sight: the newest message plus any newer than `lastProcessedAt`), InboxStyle diffs lines, and an unchanged repost does nothing. Rules match the conversation title, sub text, EXTRA_TEXT and only the new messages (sender included), never the whole history. Noise (ongoing, foreground-service, progress, media/transport, or a group summary with an active child) is evaluated once per key until removed; intercept-all rules ignore it and it is never muted (`isNoise` on `EvaluateNotificationUseCase.evaluate`). The alarm is started before anything is written to protect storage, and a protect failure is logged, never blocks the alarm, and makes the next post of that key count as new. `onNotificationRemoved` clears per-key state. System logs record lengths only, never message text. `connectionState: StateFlow<Boolean>` exposes listener connection (`isConnected` reads it). On `onListenerConnected`, active notifications posted after `EngineState.lastProcessedAt` are enqueued; the first ever connect only records "now". `lastProcessedAt` (engine prefs, excluded from backup) advances after a notification is handled, or when the engine is suspended.
  - `ActiveAlarmService` (Foreground Service) — Plays alarm sound and/or vibration pattern. Runs as `FOREGROUND_SERVICE_MEDIA_PLAYBACK`. Displays full-screen notification that launches `AlarmActivity`; while that screen is showing the notification moves to a low-importance channel so no banner covers it, and leaving with Home or Recents brings the banner back. The interceptor always sends START; a match arriving while an intercept alarm rings is added to it ("+N more" on the notification and screen), a schedule reminder is retried in one minute. Rings until acknowledged unless the rule has `autoStop`; then it stops after 10 minutes and posts a "Missed alarm" notification. With several matching rules, one without `autoStop` keeps the alarm ringing. Returns `START_REDELIVER_INTENT` for START (a ringing alarm survives process death) and `START_NOT_STICKY` for STOP, which ends with `stopSelfResult(startId)` so an alarm that lands during dismissal is not lost. Below Android 9 the tone is replayed manually. During a call the tone is skipped (vibration and screen only, D8); a missing tone or zero alarm volume leaves vibration and logs it. Follow-up alarms get an "Open" action instead of "Acknowledge". Shared state and pure helpers (mode handling, screen-close rule, output plan) live in `framework/utils/AlarmState.kt`. If the user swipes the notification away while the alarm rings, it is posted again. `MainActivity` also opens `AlarmActivity` on resume while an alarm is ringing, so it can be stopped when notifications are blocked.
  - `AlarmFallbackNotifier` — If starting `ActiveAlarmService` is refused (Android 12+ background limits), a plain high-priority alarm notification with a full-screen intent is posted instead, on a sound or a vibration-only channel (a channel's sound is fixed), with an Acknowledge action that goes through the service. It also posts the "Missed alarm" notification (id 1002; fallback alarm id 1003). The fallback alarm is also ended without an answer when it is swiped away (delete intent) or, for `autoStop` rules only, after 10 minutes (an `AlarmManager` timer, since a notification timeout is silent): both go to `ActiveAlarmService` `ACTION_FALLBACK_EXPIRED`, which clears `AlarmState`, posts "Missed alarm" and schedules the follow-up like an auto-stop.
  - Notification ids: 1001 alarm, 1002 missed alarm, 1003 fallback alarm, 2 engine status, 3 protected messages, 4 "Engine Interrupted" banner.
  - `EngineForegroundService` — Optional persistent notification showing "NotiVib active" status. Uses `FOREGROUND_SERVICE_TYPE_SPECIAL_USE`. The "Engine interrupted" banner is posted directly as a plain notification (id 4, Restart action) and never by starting a service, because that start can be refused in the background.

- **Receivers**:
  - `ScheduleReceiver` — Triggered by `AlarmManager` or manual broadcast. Re-evaluates all rules via `ScheduleManager`, updates `EngineState`, starts/stops `EngineForegroundService`, and calls `ScheduleReminderManager.rescheduleAll` to re-arm all reminder alarms. Uses `goAsync()` so the work can finish even if the process is about to be killed, and catches all `Throwable`s so it can never crash. After each sweep, if the engine is on, notification access is granted and the listener has been disconnected for over 60 seconds (`listenerDownTooLong`, measured from process start until the first disconnect), it shows the "Engine Interrupted" banner.
  - `ScheduleReminderReceiver` — Handles start/end schedule reminder notifications with follow-up rescheduling. Uses `goAsync()`. Loads the rule first and rings only if it still exists, is active, has reminders on and the engine is on (D9: a suspended engine keeps reminders silent, but the chain is still re-armed); passes `VIBRATION_ONLY` from the rule. If starting `ActiveAlarmService` is refused it posts the `AlarmFallbackNotifier` alarm instead. Then clears the fired reminder's expected-time marker and re-arms the next occurrence.
  - `ProtectedNoticeReceiver` — Handles `ACTION_ACK_ALL` (clears all pending notices and cancels the summary), `ACTION_ACK_SINGLE` (clears a single notice and updates the summary), and `ACTION_REPOST` (re-refreshes the summary from the repository, used as the summary's delete intent).
  - `BootReceiver` — Re-arms schedule + reminder alarms on `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED` (app update), `TIMEZONE_CHANGED`, `TIME_SET`, and `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` (exact-alarm re-grant), by rebroadcasting to `ScheduleReceiver`. `LOCKED_BOOT_COMPLETED` is declared but does nothing useful: no component is direct-boot aware and the stored rules are credential-encrypted, so **nothing runs after a reboot until the user unlocks the phone for the first time** (no re-armed alarms, no restored protected notices, no alarms from the listener). This is a known, accepted limitation. Also restores all active protected notifications via `ProtectedNoticeManager.restoreAll` on boot and app update, regardless of `EngineState.isGloballyEnabled`.

- **Reminder re-arming triggers**: reminders are (re)armed whenever a rule is saved, whenever a reminder fires (chaining to the next occurrence), on every `ScheduleReceiver` sweep (boot, app update, timezone/time change, and the periodic schedule-transition alarm), and every time `MainActivity.onResume()` runs (idempotent — alarms use `FLAG_UPDATE_CURRENT` with fixed request codes). This removes the single points of failure that previously let the reminder chain die permanently.

- **Engine State** (`EngineState` singleton via SharedPreferences):
  - `isGloballyEnabled` — Master on/off switch
  - `isScheduleActive` — Whether any rule window is currently active (or any mute rule exists)
  - `showForegroundNotification` — Whether to display the persistent notification
  - `trackedApps` — Set of packages to log (for notification history)
  - `shouldIntercept()` — Returns `isGloballyEnabled` only; schedules are evaluated per rule by the evaluator, so `isScheduleActive` is not part of this check
  - `getAlarmLook` / `setAlarmLook` — Selected interception screen look (`LOOK_BUDDY` default, `LOOK_BIG_FACE`)

- **Dependency Injection**: Hilt (`@AndroidEntryPoint`, `@HiltViewModel`, `@Module`/`@InstallIn`). `ReminderDiagnostics` exposes a Hilt `@EntryPoint` so plain objects/services that aren't constructor-injected (`ScheduleReminderManager`, `ScheduleManager`, `ActiveAlarmService`) can still resolve `NotificationLogRepository` from an application `Context`.

- **Engine Restart**: `EngineRestarter.restart(context)` is the single code path for "Restart Engine", used by both the Restart Engine button in `RulesListScreen` and `EngineForegroundService`'s notification action. It toggles the `InterceptorService` component (disable/enable) to force a rebind, calls `NotificationListenerService.requestRebind`, rebroadcasts to `ScheduleReceiver` to re-arm schedule/reminder alarms, and logs `[Engine Diagnostic] Engine restarted by user` followed ~3s later by the resulting listener-connected state.

- **Protected Notifications Diagnostics**: All protected notification lifecycle events are written to the system log via `ReminderDiagnostics` with the `[Protect]` prefix:
  - `Stored N message(s) (rule)` — Logged when new messages are stored for a rule with `protectNotification` enabled (counts only, no text).
  - `Acknowledged all` — Logged when the user taps the "Acknowledge all" action.
  - `Re-posted after swipe` — Logged when the summary's delete intent triggers and the summary is refreshed.
  - `Restored N after reboot` — Logged when `BootReceiver` restores persisted protected notices on device boot or app update.
  - `Dropped N oldest (limit 200)` — Logged when `ProtectedNoticeRepository` exceeds 200 entries and evicts the oldest.
  - `FAILED ...` — Logged when notification posting (`POST_NOTIFICATIONS` denied), receiver handling, or restore encounters an exception.

## System Requirements & Permissions
- `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE` — Read incoming notifications
- `android.permission.FOREGROUND_SERVICE` — Base foreground service requirement
- `android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK` — Alarm audio playback
- `android.permission.FOREGROUND_SERVICE_SPECIAL_USE` — Engine status notification
- `android.permission.POST_NOTIFICATIONS` (Android 13+) — Display notifications
- `android.permission.VIBRATE` — Trigger vibration
- `android.permission.SCHEDULE_EXACT_ALARM` — Schedule precise rule transitions (user-revocable on Android 12-13; the app falls back to inexact alarms when not granted)
- `android.permission.USE_EXACT_ALARM` — Exact alarms on Android 13+ without a user grant
- `android.permission.SYSTEM_ALERT_WINDOW` — Full-screen alarm overlay
- **Battery Optimization Exemption** — User prompted via `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`

## Data Flow
1. **DataStore → Domain**: Rule changes emit via Kotlin `Flow`.
2. **Domain → UI**: ViewModel collects `Flow` and exposes `StateFlow` to Compose.
3. **Unidirectional Data Flow**: UI observes state → User interaction → ViewModel → UseCase → DataStore → Flow emits → UI updates.
4. **Service Synchronization**: `InterceptorService` and `ScheduleReceiver` read rules from the same repository `Flow`, ensuring real-time rule updates without service restart.
5. **Schedule Transitions**: `ScheduleManager` sets exact `AlarmManager` alarms for the next rule start/end time. `ScheduleReceiver` re-evaluates and reschedules on each trigger.

## Notification Evaluation Pipeline
```
Notification arrives
    → EngineState.shouldIntercept()? No → pass through
    → Yes → InterceptorService queue → NotificationTracker.plan() (nothing new → stop) → EvaluateNotificationUseCase.evaluate(isNoise)
        → For each active rule:
            → matchApp? No → skip
            → rule.isActiveAt(now)? (RuleSchedule.kt: day-of-start window, plus yesterday's overnight spill-over)
                → Yes → (app-specific rule? mark app as active) keyword match?
                    → Yes → ignored keyword match?
                        → No → add to matches ✓ (continue with remaining rules)
                        → Yes → skip (ignored)
                    → No → skip
                → No → set pendingMute if muteOutsideSchedule (app-specific rules only)
        → Any matches → return TriggerAlarm(matches)
        → App-specific rule active → Ignore
        → Return pendingMute or Ignore
```
