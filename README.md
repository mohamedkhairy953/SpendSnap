# SpendSnap — Local-First KMP Spending Tracker (Android & iOS)

**SpendSnap** is a fast, local-first personal spending tracker built with **Kotlin Multiplatform (KMP)**, **Compose Multiplatform**, and **SQLDelight**. Open the app, type or speak what you bought, and SpendSnap automatically parses the item, amount, category, and exact timestamp—saving everything safely in your local on-device SQLite database with one-tap **Google Drive / iCloud Drive backup & safe merge-restore**.

## Key Features

- **2-Second Quick Entry (Type or Voice — Currency-Free)**
  - Type naturally (`"Coffee 65"`, `"Uber to airport 180"`, `"اشتريت قهوة ب ٤٥"`). Clean numeric amounts with no currency clutter.
  - Tap the **Voice Mic button** to speak your purchase using native speech recognition (`SpeechRecognizer` on Android, `SFSpeechRecognizer` + `AVAudioEngine` on iOS) with live transcription and optional **Auto-Save**.
  - **One-Tap Quick Presets**: tap a preset to prefill, or type an amount first and tap a preset to save in a single tap.
- **Smart Auto-Categories & Live Suggestions**
  - **Auto-Create on Matching Lowercased Names**: When you log an item whose trimmed lowercased name matches a previously saved expense (e.g., `"Coffee"` then `"coffee"`), SpendSnap automatically creates a dedicated case-insensitive category (`"Coffee"`) and links matching entries together—never creating duplicates (`"Coffee"`, `"coffee"`, `"COFFEE"` all map to one category).
  - **Live Category Suggestions While Typing**: As you type, matching built-in, custom, and auto-create category suggestions appear right below the input bar for instant selection.
- **Sorting, Grouping & Custom Date Range Filtering**
  - **Sort by**: Newest, Oldest, Highest amount, Lowest amount, or Name (A–Z).
  - **Group by**: Date, Category, Item (lowercased item totals), or No Grouping.
  - **Filter by Date Range**: Material 3 Calendar Date Range Picker available on both Quick Add history and Reports.
- **Spending Reports & Analytics Page**
  - Period selector (**Today**, **7 Days**, **Month**, **All**, or **Custom Date Range**) with period-over-period comparison, daily average, and average per entry.
  - **Monthly Budget Tracker**, interactive **Spending Trend Bar Chart**, **Category Breakdown Donut Chart**, **Key Insights**, and **CSV Export**.
- **Protected Local Data & Drive Backup / Restore**
  - **Never Cleared**: No clear-all wipe button, and non-destructive SQLite schema migrations (`1.sqm`) preserve 100% of existing data across app updates.
  - **Backup to Drive**: Exports a portable JSON snapshot of all expenses, categories, and preferences directly to **Google Drive** (Android Storage Access Framework) or **Google Drive / iCloud Drive** (iOS Files Document Picker).
  - **Safe Merge Restore**: Restoring a Drive backup merges missing entries and categories without deleting existing data or creating duplicates.

## Tech Stack & Architecture

```text
SpendSnap/
├── composeApp/
│   └── src/
│       ├── commonMain/
│       │   ├── sqldelight/com/spendsnap/app/db/
│       │   │   ├── SpendSnap.sq       # Local SQLite schema (ExpenseEntity, CategoryEntity, AppSettingEntity)
│       │   │   └── 1.sqm              # Non-destructive v1 -> v2 schema migration
│       │   └── kotlin/com/spendsnap/app/
│       │       ├── backup/            # DriveBackupController & pure-KMP JSON backup serializer
│       │       ├── data/              # DatabaseDriverFactory (expect) & SqlDelightExpenseRepository
│       │       ├── domain/
│       │       │   ├── model/         # Dynamic ExpenseCategory, Sort/Group/DateRange models
│       │       │   ├── parser/        # SmartExpenseParser (EN + AR + live category suggestions)
│       │       │   └── analytics/     # SpendingAnalytics (date ranges, sorting, grouping, CSV)
│       │       ├── voice/             # VoiceInputController interface & VoiceState
│       │       ├── presentation/      # SpendSnapStateHolder (StateFlow MVI)
│       │       └── ui/                # Material 3 theme, Canvas charts, DateRangePicker, SortGroupBar, Screens
│       ├── androidMain/               # MainActivity, AndroidSqliteDriver, AndroidVoiceInputController, AndroidDriveBackupController
│       ├── iosMain/                   # MainViewController, NativeSqliteDriver, IosVoiceInputController, IosDriveBackupController
│       ├── commonTest/                # Parser, Suggestions, Analytics, Sorting & Grouping unit tests
│       └── androidUnitTest/           # Real SQLite auto-category, v1->v2 migration & Drive merge-restore tests
└── iosApp/                            # SwiftUI + Xcode project embedding ComposeApp.framework
```

## Running the Project

### Android
```bash
./gradlew :composeApp:assembleDebug
./gradlew :composeApp:installDebug
```

### iOS (macOS + Xcode 15+)
1. Open `iosApp/iosApp.xcodeproj` in **Xcode**.
2. Select an iOS Simulator or iPhone and press **Run**.

### Run Tests
```bash
./gradlew :composeApp:testDebugUnitTest
```

## License

MIT
