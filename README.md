# Cookbook (Android)

A native Android cookbook app built with Kotlin and Jetpack Compose. It stores recipes, scales servings, runs a hands-free cooking mode with timers, keeps a shopping list, plans a week of meals, and can suggest recipes and meal plans with Claude (Anthropic Messages API) using your own API key.

Everything except the AI features works fully offline.

## Features

| Area | What it does |
|---|---|
| Recipes | Search by title, ingredient, or tag. Filter by tag/category and favorites. Add, edit, and delete recipes, with a photo from the camera or the Photo Picker (no storage permission). |
| Recipe detail | Photo, servings, prep/cook time, ingredients, and numbered steps. A servings scaler adjusts amounts and shows kitchen fractions (1 1/2, 3/4…). |
| Cooking mode | One step per screen with large text, and the screen stays awake. Per-step timers send a notification when done, even if you leave the app. |
| Shopping list | Add ingredients from a recipe or a whole week's plan. Duplicates are merged, with unit conversion such as g↔kg and tsp↔tbsp↔cup. Check items off, clear completed items, or share the list. |
| Meal planner | Weekly Mon–Sun view with breakfast, lunch, dinner, and snack slots. Assign, move, or remove meals and change their servings. Copy a day forward or a week to the next week. "Add week to shopping list" scales and combines everything. There is an optional daily reminder (WorkManager plus POST_NOTIFICATIONS). |
| AI ideas | Enter ingredients on hand, dietary preferences, a time limit, and servings to get 3 recipe cards. Preview one and save it to the cookbook. "Suggest a meal plan for the week" builds a plan from your saved recipes. |
| Import/export | JSON export through the share sheet or to a file, and import from a file. |
| Theming | Light and dark themes follow the system. Dynamic color is used on Android 12+. |

Five sample recipes are added on first launch.

## Tech stack

Kotlin 2.1, Jetpack Compose + Material 3, Navigation Compose (type-safe routes), Room, Hilt, Coroutines/Flow, Coil, Ktor client + kotlinx.serialization, WorkManager, and DataStore + Android Keystore.

- minSdk 26, targetSdk/compileSdk 35, package `com.example.cookbook`
- Gradle wrapper (8.14.3) and version catalog (`gradle/libs.versions.toml`)

### Architecture

The app follows clean architecture and MVVM with unidirectional data flow. Each screen's ViewModel exposes a single `StateFlow<UiState>` and handles UI events. One-off effects such as snackbars and navigation go through a `Channel`.

```
app/src/main/java/com/example/cookbook/
├── domain/        Pure Kotlin: models, repository interfaces, use cases
│   ├── model/        Recipe, Ingredient, Step, ShoppingItem, MealPlanEntry, AiError…
│   ├── repository/   RecipeRepository, ShoppingRepository, MealPlanRepository, SettingsRepository, AiRepository
│   ├── usecase/      ServingsScaler, IngredientMerger, RecipeValidator, add-to-shopping-list use cases
│   └── util/         Units (conversion), AmountFormatter (fractions), Dates
├── data/
│   ├── local/        Room entities, DAOs, database, mappers
│   ├── remote/       Anthropic Messages API client (Ktor), DTOs, JSON schemas, response parser
│   ├── prefs/        DataStore settings + Keystore-encrypted API key
│   ├── io/           JSON import/export codec, file/photo storage
│   ├── repository/   Repository implementations
│   └── seed/         Sample recipes
├── di/            Hilt modules
├── work/          Notification channels, timer worker, daily reminder worker
└── ui/            Compose screens + ViewModels (recipes, cooking, shopping, planner, ai, settings)
```

## Setup

### Requirements

- **JDK 17 or newer.** The build compiles to Java 17 bytecode. It was tested with OpenJDK 21. AGP 8.9 needs a JDK of at least 17 to run Gradle.
- **Android SDK** with `platforms;android-35` and `build-tools;35.0.0`.

If you don't have the SDK, install the command-line tools:

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
mkdir -p "$ANDROID_HOME/cmdline-tools"
# Download "Command line tools only" from https://developer.android.com/studio#command-line-tools-only
unzip commandlinetools-linux-*_latest.zip -d "$ANDROID_HOME/cmdline-tools"
mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"

yes | sdkmanager --licenses
sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools"
```

Then point the project at the SDK. Either keep `ANDROID_HOME` exported or create `local.properties`, which git ignores:

```properties
sdk.dir=/home/you/Android/Sdk
```

You can also open the project in Android Studio (Ladybug or newer), which handles the SDK for you.

## Build and test

```bash
./gradlew lintDebug testDebugUnitTest   # lint + all unit tests (incl. Robolectric Room tests)
./gradlew assembleDebug                 # builds the APK
```

The debug APK is written to:

```
app/build/outputs/apk/debug/app-debug.apk
```

Install it on a device or emulator with `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

### Tests

Unit tests live in `app/src/test/`:

| Test | Covers |
|---|---|
| `ServingsScalerTest`, `AmountFormatterTest` | Scaling math, fraction formatting/parsing |
| `IngredientMergerTest` | Duplicate merging, plurals, unit conversion, unquantified items |
| `RecipeJsonCodecTest` | Export/import round trip, sanitising, invalid files |
| `AiResponseParserTest` | Structured-output parsing, code fences, invalid/malformed JSON, refusals, truncation, meal-plan validation |
| `AiRepositoryTest` | AI repository with a **fake API client**: no key, offline, rate limits, timeouts, malformed output, request contents |
| `KtorAnthropicApiTest` | HTTP layer with Ktor `MockEngine`: headers, body, 401/404/429/529/5xx mapping, timeouts, network errors |
| `DatabaseTest` | Room DAO tests (Robolectric, in-memory DB): save/update/search/delete cascade, shopping-list merging, meal plan move/copy, "add week to shopping list" |
| `DatesTest` | Week calculation and reminder scheduling |

## Adding your Anthropic API key

The AI features need your own Anthropic API key. **The app doesn't include a key, and you should never commit one.**

1. Create a key at [console.anthropic.com](https://console.anthropic.com/) → *API Keys*.
2. In the app, open **Settings** → *Anthropic API key*, paste the key, and tap **Save key**.
3. Optionally change the **Model**. The default is `claude-opus-5-5`, and any Messages API model id works.
4. Optionally set default **dietary preferences**, which pre-fill the AI forms.

How the key is stored:

- The key is encrypted with AES-256-GCM using a non-exportable key in the **Android Keystore**. The ciphertext is kept in Jetpack **DataStore**. Only the last 4 characters are stored in clear text, so Settings can show which key is set.
- App backup is disabled (`android:allowBackup="false"`), so the encrypted key never leaves the device.
- The key is only sent to `https://api.anthropic.com/v1/messages`, in the `x-api-key` header.

### How the AI request works

- `POST /v1/messages` with `anthropic-version: 2026-10-21`.
- The app uses **structured outputs** (`output_config.format` with a `json_schema`). The schema maps directly to the `Recipe` model, or to meal-plan entries that reference saved recipe ids. The parser still validates everything and drops unusable items.
- For models that support it, the request sets `fallbacks: "default"` (beta `server-side-fallback-2026-07-01`). If the model declines a request on safety grounds, the API retries it on a fallback model. If it still declines, the app shows a clear message.
- Errors produce clear messages:
  - missing key
  - offline (checked before sending)
  - timeout (180 s)
  - 401 invalid key
  - 404 unknown model
  - 429 rate limit (uses `retry-after`)
  - 529 overloaded
  - other 4xx/5xx
  - refusals
  - truncated or malformed JSON

## Permissions

| Permission | Why |
|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | AI suggestions only, plus an offline check before sending |
| `POST_NOTIFICATIONS` | Requested at runtime (Android 13+) when you start a cooking timer or turn on the daily reminder |

The app requests no camera or storage permissions. Photos come from the system Photo Picker or the system camera app, and are copied into private app storage.

## Import/export format

```json
{
  "format": "com.example.cookbook.recipes",
  "version": 1,
  "recipes": [
    {
      "title": "Greek Salad",
      "description": "…",
      "servings": 2, "prepMinutes": 15, "cookMinutes": 0,
      "tags": ["Lunch", "Vegetarian"], "isFavorite": false,
      "ingredients": [{ "name": "feta", "amount": 150, "unit": "g" }],
      "steps": [{ "text": "Chop…", "timerSeconds": 300 }]
    }
  ]
}
```

Import also accepts a bare array of recipes or a single recipe object. Unknown fields are ignored. Local photo paths are not exported, because they only exist on the original device.

## Pain Tracker app

This repository also contains a separate **Pain Tracker** Android app in the `paintracker/` module.
See [paintracker/README.md](paintracker/README.md).
