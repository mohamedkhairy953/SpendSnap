# SpendSnap — Local-First KMP Spending Tracker (Android & iOS)

**SpendSnap** is a fast, local-only personal spending tracker built with **Kotlin Multiplatform (KMP)**, **Compose Multiplatform**, and **SQLDelight**. Open the app, type or speak what you bought, and SpendSnap automatically parses the item, amount, currency, category, and exact timestamp—saving everything privately in your local on-device SQLite database so you can analyze your habits on the Reports page.

## Key Features

- **2-Second Quick Entry (Type or Voice)**
  - Type naturally (`"Coffee 65"`, `"Uber to airport 180"`, `"$18.50 lunch"`, `"اشتريت قهوة ب ٤٥ جنيه"`).
  - Tap the **Voice Mic button** to speak your purchase using native platform speech recognition (`SpeechRecognizer` on Android, `SFSpeechRecognizer` + `AVAudioEngine` on iOS) with live transcription and optional hands-free **Auto-Save**.
  - **One-Tap Quick Presets**: tap a preset to prefill, or type an amount first and tap a preset to save in a single tap.
  - Live parsed preview lets you verify or switch the auto-detected category before saving.
- **100% Local-Only SQLite Storage**
  - Powered by **SQLDelight** (`AndroidSqliteDriver` on Android, `NativeSqliteDriver` on iOS).
  - Every entry is stored with its exact creation timestamp (`created_at_epoch_ms`), input source (`TEXT` / `VOICE` / `QUICK`), raw phrase, and category.
  - Zero cloud dependencies, works completely offline, with one-tap CSV export.
- **Spending Reports & Analytics Page**
  - Filter by **Today**, **7 Days**, **Month**, or **All Time**.
  - Hero summary with period-over-period comparison, daily average, and average per item.
  - **Monthly Budget Tracker** with color-coded progress bar.
  - Interactive **Spending Trend Bar Chart** and **Category Breakdown Donut Chart** (custom Compose Canvas).
  - Tap any category to filter the searchable spending list, plus **Key Insights** (top category, biggest purchase, peak day, voice vs. typed breakdown).

## Tech Stack & Architecture

```text
SpendSnap/
├── composeApp/
│   └── src/
│       ├── commonMain/
│       │   ├── sqldelight/com/spendsnap/app/db/SpendSnap.sq   # Local SQLite schema & queries
│       │   └── kotlin/com/spendsnap/app/
│       │       ├── data/              # DatabaseDriverFactory (expect) & SqlDelightExpenseRepository
│       │       ├── domain/
│       │       │   ├── model/         # Expense, ExpenseCategory, SupportedCurrency, Preferences
│       │       │   ├── parser/        # SmartExpenseParser (EN + AR natural language & numerals)
│       │       │   └── analytics/     # SpendingAnalytics, FormatUtils, CSV exporter
│       │       ├── voice/             # VoiceInputController interface & VoiceState
│       │       ├── presentation/      # SpendSnapStateHolder (StateFlow MVI)
│       │       └── ui/                # Material 3 theme, Canvas charts, QuickAdd, Reports, Settings
│       ├── androidMain/               # MainActivity, AndroidSqliteDriver, AndroidVoiceInputController
│       ├── iosMain/                   # MainViewController, NativeSqliteDriver, IosVoiceInputController
│       ├── commonTest/                # Parser & Analytics unit tests
│       └── androidUnitTest/           # Real SQLite in-memory repository & state holder tests
└── iosApp/                            # SwiftUI + Xcode project embedding ComposeApp.framework
```

## Running the Project

### Android
1. Open the repository in **Android Studio** (Ladybug or newer) or run via CLI:
   ```bash
   ./gradlew :composeApp:assembleDebug
   ```
2. Install on a connected device or emulator:
   ```bash
   ./gradlew :composeApp:installDebug
   ```

### iOS (macOS + Xcode 15+)
1. Open `iosApp/iosApp.xcodeproj` in **Xcode**.
2. Select an iOS Simulator or physical iPhone (voice recognition works best on a real device) and press **Run**.
3. Xcode automatically runs `./gradlew :composeApp:embedAndSignAppleFrameworkForXcode`.

### Run Tests
```bash
./gradlew :composeApp:testDebugUnitTest
```

## License

MIT
