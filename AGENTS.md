# SpendAndSettle — Agent Guide

## What This App Does

SpendAndSettle is an Android notification-listener app that captures payment notifications (e.g. from banking apps), lets the user confirm or edit the amount, and posts the transaction to a Firebase-backed expense-sharing group (SettleUp). Core flow:

1. `SpendwiseNotificationListener` intercepts system notifications from whitelisted apps
2. `NotificationActivity` shows a dialog for the user to confirm amount + description
3. `NotificationProcessWorker` (WorkManager) authenticates with Firebase and POSTs the transaction

## Project Layout

```
app/src/main/java/se/schoel/spendandsettle/
  MainActivity.java               — Main screen: permission status, test trigger, settings nav
  SettingsActivity.java           — Config: email, group name, auth method, Firebase URL/key
  NotificationActivity.java       — Dialog to confirm/edit amount before submitting
  NotificationProcessWorker.java  — Background worker: Firebase auth + transaction POST
  SpendwiseNotificationListener.java — NotificationListenerService: captures notifications
  BootCompletedReceiver.java      — Ensures service is available after boot
  RetryReceiver.java              — Handles retry taps from failure notifications

app/src/main/res/
  layout/activity_main.xml
  layout/activity_settings.xml
  layout/activitiy_notification.xml   ← typo in filename, do not rename (manifest-bound)
```

## Build System

- **AGP:** 8.10.0 | **Kotlin:** 2.0.21 | **Gradle:** 8.11.1
- **minSdk:** 26 | **targetSdk/compileSdk:** 35 | **JVM target:** 11
- Centralized dependency versions in `gradle/libs.versions.toml`
- Build: `./gradlew assembleDebug`

## Key Dependencies

| Library | Purpose |
|---|---|
| `androidx.work:work-runtime` | WorkManager for background transaction submission |
| `androidx.credentials` | Android Credential Manager (Google OAuth) |
| `com.google.android.libraries.identity.googleid` | Google Sign-In token |
| `net.objecthunter:exp4j:0.4.8` | Math expression evaluation in amount field |

## Authentication

Two modes, selected in Settings:

- **Email/Password** — Firebase email+password auth, credentials cached in SharedPreferences
- **Google OAuth** — Credential Manager → Google ID token → Firebase IDP exchange → refresh token stored in SharedPreferences

Token refresh is handled inside `NotificationProcessWorker` on every submission.

## Firebase Backend

REST calls to a configurable base URL (default: `https://settle-up-sandbox.firebaseio.com`):

| Endpoint | Purpose |
|---|---|
| `/userGroups/{uid}.json` | Fetch user's group memberships |
| `/groups/{groupId}.json` | Get group details (name match) |
| `/members/{groupId}.json` | Fetch member list for transaction |
| `/transactions/{groupId}.json` | POST new transaction |

Group is matched by name (case-insensitive) against the value stored in Settings.

## Important Quirks

- `activitiy_notification.xml` has a deliberate typo — do **not** rename it; the manifest and activity reference this exact name.
- `SpendwiseNotificationListener` currently whitelists two package sources: the app itself (`se.schoel.spendandsettle`) and `com.sebkort.multibrand` (SEB bank).
- Amount regex: `(\d[\d\s]*,\d{2})\s*kr` — Swedish decimal format (comma separator).
- The amount field supports expression input (`100+50` evaluates to `150`) via exp4j.
- The notification listener service requires the user to manually grant access in system settings; `MainActivity` links there.

## Conventions

- Language: Java (not Kotlin) for all source files
- No dependency injection framework — direct `SharedPreferences` and `WorkManager` calls
- HTTP: plain `HttpURLConnection` (no OkHttp/Retrofit)
- Logging: `android.util.Log` with tag `SpendAndSettle`

## Common Tasks

**Add a new notification source:** Add the package name to the filter list in `SpendwiseNotificationListener.java`.

**Change the amount regex:** Update the pattern in `NotificationActivity.java`.

**Add a new setting:** Add a field to `SettingsActivity.java`, store/retrieve from SharedPreferences, pass to `NotificationProcessWorker` via WorkManager input data.

**Test without a real notification:** Use the "Send test notification" button in `MainActivity` — it fires a self-notification that the listener will pick up.
