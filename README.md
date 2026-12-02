# Focuser

A personal Android app that alternates **Focus** and **Break** periods (Pomodoro-style) inside a daily time window, and keeps track of what each focus block was spent on.

Built with Kotlin and Jetpack Compose. It is a personal project, sideloaded on one phone (Samsung Galaxy S23 Ultra) and not published on the Play Store.

## Features

- Focus / Break / Long break cycle within a daily window (start and end time, active weekdays), with automatic start.
- Reliable timing with exact alarms: the cycle keeps going with the app closed, after a reboot or a time change.
- End-of-phase alert: system sound, vibration patterns, full-screen screen and heads-up notification, with a silent mode.
- Ongoing notification and home-screen widget with the countdown.
- Each completed focus block can be assigned to a task, from the notification, the full-screen alert or the History screen.
- XP: 1 XP per focus minute, scaled by a per-task **weight** (0–10). The Dashboard shows a daily summary (XP, assigned blocks, productivity) and a task ranking with one colored tile per block.
- Break ideas shown during breaks, editable in their own screen.
- Backup and restore as JSON, export of focus blocks as CSV.
- UI in English and Italian, switchable in the app.

## Build

Requirements: Android Studio (its bundled JDK is enough) and the Android SDK. `minSdk` is 34.

```
./gradlew testDebugUnitTest assembleDebug
./gradlew installDebug
```

A signed release build reads its keystore settings from Gradle properties (`FOCUSER_STORE_FILE`, `FOCUSER_STORE_PASSWORD`, `FOCUSER_KEY_ALIAS`, `FOCUSER_KEY_PASSWORD`), for example in `~/.gradle/gradle.properties`; without them the release build is unsigned.

```
./gradlew assembleRelease
```

## Architecture in short

- `domain/`: pure cycle logic (`CycleEngine`, no Android dependencies) and the `CycleController` that orchestrates it; XP and daily-summary maths as pure functions.
- `data/`: Room database (tasks, focus blocks, break ideas), DataStore settings, backup format.
- `system/`: alarms, receivers, notifications, alert service and activity, widget.
- `ui/`: Compose screens (Dashboard, History, Tasks, Break ideas, Settings, onboarding).
- Manual dependency injection through `AppContainer`; time is always read from an injectable `Clock`.
