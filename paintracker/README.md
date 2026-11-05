# Pain Tracker (Android)

A native Android version of the **Pain Tracker** web app (pain-journal-buddy.lovable.app),
built with Kotlin and Jetpack Compose. Everything is stored privately on the phone; nothing is
sent anywhere unless you export it.

## Features

| Tab | What it does |
|---|---|
| **Record** | A 7-step wizard: when + severity (0–10) + how long it lasted → where it hurt → what it felt like → what made it worse → what made it better + medications → relief (pain level after, how long relief lasted, what improved) → notes and a summary. At least one location is required. |
| **History** | Every record as a card with a colour-coded severity badge, outcome summary, tags and notes. Search notes/symptoms/medications, and filter by severity range, location, cause, intervention and duration. Delete with undo. |
| **Reflect** | A daily check-in: date, how the day went (Great → Terrible), ability to function 0–10, and notes. |
| **Reports** | 7 / 30 / 90 days / all time, optionally filtered by cause. Record count, average severity, a pain-over-time chart (before vs. after), and rankings of **biggest pain drop** and **longest lasting relief** per treatment. |
| **Export** | The header button exports records (or just the filtered ones) as CSV via the share sheet, e.g. to email to a doctor or save to Drive. |

## Build & install

The module lives next to the cookbook app and uses the same Gradle setup (JDK 17+, Android SDK 35).

```bash
./gradlew :paintracker:assembleDebug          # build the APK
./gradlew :paintracker:installDebug           # install on a connected phone (USB debugging on)
./gradlew :paintracker:testDebugUnitTest      # unit tests
```

The APK is written to `paintracker/build/outputs/apk/debug/paintracker-debug.apk`.
GitHub Actions also builds it on every push. Download the **pain-tracker-debug-apk** artifact from
the workflow run, copy it to your phone and open it. You may need to allow "Install unknown apps".

## Code layout

```
paintracker/src/main/java/com/example/paintracker/
├── domain/   Options lists, data model, stats/filters/CSV logic (pure Kotlin, unit tested)
├── data/     PainStore – JSON file in app-private storage
├── ui/       PainViewModel, PainTrackerApp (header + bottom tabs + export), theme, components
│   └── screens/  Record, History, Reflect, Reports
└── MainActivity.kt
```
