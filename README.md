<p align="center">
  <img src="app/src/main/res/drawable/sunkita_logo.png" alt="Sunkita Logo" width="220" />
</p>

<h1 align="center">Sunkita</h1>

<p align="center">
  <strong>Offline-first clinical nutrition workspace for Indian dietitians</strong><br />
  Build, audit, print, and securely back up patient-ready diet plans using verified food composition databases.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-4F6338?style=flat-square&logo=android&logoColor=white" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-607647?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Storage-Offline--First%20Room-3A4A28?style=flat-square" alt="Offline-First Room" />
</p>

---

## Downloads & Releases

Get the latest signed Android APK from either location:

- **GitHub Releases** — Open the **Releases** tab on this repository to download versioned APKs (`Sunkita-v<version>.apk`), read detailed changelogs, and verify checksums (`.sha256`).
- **GitHub Pages Site** — Download the latest build (`Sunkita-latest.apk`) along with rolling release notes and SHA-256 verification.

### Installing on Android

1. Download the APK from the latest release.
2. Open the downloaded `.apk` file on your Android 7.0+ device.
3. If prompted, allow installation from your browser or file manager.
4. *(Optional)* Verify file integrity by comparing `sha256sum Sunkita-v<version>.apk` against the attached `.sha256` file.

---

## Key Features

### Clinical Nutrition Engine
- **Four Real Food Composition Sources** — Sync verified packs for **IFCT 2017**, **Anuvaad INDB 2024**, and **UK CoFID 2021**, search **USDA FoodData Central** live (with local Room caching), or import custom CSV/JSON files offline.
- **Strict RAW vs. COOKED Separation** — Prevents raw-to-cooked nutrient conversion errors across grains, dals, vegetables, and recipes, with household measure scaling.
- **Asian Indian Clinical Guardrails** — Computes Asian Indian BMI cutoffs and supports **ICMR-NIN 2020**, **Mifflin-St Jeor**, and **Adjusted Body Weight** energy equations with customizable sodium and potassium ceilings.
- **Dynamic Lab-Conflict Alerts** — Automatically flags interactions between logged labs (e.g., high K⁺, low eGFR, elevated HbA1c), conditions, and planned meal totals—zero hardcoded warnings.
- **Strict Inline Clinical Validation** — Validates patient demographics, targets, lab ranges, portions, recipes, and template macro splits inline, while allowing clinicians to save incomplete **Draft** plans.
- **Templates & Yield-Adjusted Recipes** — Create reusable condition-tagged diet templates and save home-cooked recipes with persisted raw ingredients and inline gram-weight editing.

### Honest First Launch & Persistence
- **Auto-Loaded USDA Baseline, Empty Patient Records** — Starts with ~315 curated clinical whole-food reference items from USDA FoodData Central loaded automatically offline, while patient plans, templates, and recipes start completely empty.
- **Searchable Lab Master Catalog** — Includes 67+ clinical lab tests across 9 panels with auto-filled units and reference ranges, plus a **Custom Test** option for clinic-specific parameters.
- **Local-Only Room v2 Database** — Instant offline access with unique `(source, externalId)` indexing, dataset sync status metadata, and persisted recipe ingredients.

### Charts, PDF Export & Adaptive UI
- **In-App PDF Preview & Android Print** — Preview multi-page patient diet charts with pinch-to-zoom, share via `FileProvider`, or print through the Android Print Spooler with an optional **Hide Labs on PDF** toggle.
- **Phone, Foldable & Tablet Support** — Automatically switches from bottom navigation on phones to a navigation rail, list-detail view, and dual-pane consultation workspace on tablets.
- **Theme, Widget & Maintenance** — Olive-sage Material 3 theme with Dark Mode and Material You dynamic colors, a resizable home screen widget for recent plans, WorkManager Wi-Fi dataset sync, and an in-app update checker in **Settings**.

---

## Privacy & Security

- **On-Device Records** — Patient plans, labs, templates, and recipes stay strictly on the clinician's device with no mandatory cloud accounts.
- **Biometric / Screen Lock Gate** — Optional AndroidX `BiometricPrompt` lock protects the workspace and widget deep links using fingerprint, face, or device credentials.
- **AES-256-GCM Encrypted Backups** — Export and restore full snapshots via Android's Storage Access Framework using passphrase-derived PBKDF2 keys and integrity verification before restore.
- **HTTPS-Only Sync & Checksums** — Manifest-based dataset packs require HTTPS and pass SHA-256 checksum validation before modifying local Room tables.
- **Least-Privilege Permissions** — Uses scoped `FileProvider` URIs and system file pickers with zero broad storage permissions.

---

## Food Data Sources

Sunkita packages and supports open nutrition reference datasets with attribution:

| Source | Focus | Sync Method |
| --- | --- | --- |
| **IFCT 2017** | Indian raw foods & regional aliases | Automated CI pack (`datasets-manifest.json`) / offline CSV & JSON |
| **Anuvaad INDB 2024** | Cooked Indian dishes (per 100 g) | Automated CI pack (`datasets-manifest.json`) / offline CSV & JSON |
| **UK CoFID 2021** | Proximates & inorganics reference | Automated CI pack (`datasets-manifest.json`) / offline CSV & JSON |
| **USDA FoodData Central** | Global Foundation / SR Legacy / FNDDS | Live HTTPS API search (`DEMO_KEY` default or optional personal key in Settings) |

---

## Building & Testing Locally

### Prerequisites
- **JDK 17**
- **Android SDK** (API 24–37)
- **Python 3** *(optional, only if running the dataset packager script)*

### Commands

```bash
# Build debug APK
./gradlew :app:assembleDebug

# Run unit & Robolectric tests
./gradlew :app:testDebugUnitTest

# Build normalized food dataset packs & manifest locally
python3 -m pip install openpyxl
python3 scripts/build_food_datasets.py --out _site/datasets
```

> **Note on USDA API key:** No key is required to build or run the app—a curated USDA baseline is bundled offline. Live USDA search defaults to `DEMO_KEY`; to avoid rate limits, enter a free personal FoodData Central API key inside **Settings → Food Sources** (stored locally in DataStore). Never commit personal API keys to git.

---

## Automated Releases & GitHub Pages

The workflow in [`.github/workflows/pages.yml`](.github/workflows/pages.yml) automatically:

1. Normalizes open food composition datasets into `_site/datasets/` with SHA-256 checksums.
2. Builds the Android APK with injected version metadata (`versionName`, `versionCode`, Pages URL, repository URL, and developer profile URL).
3. Generates categorized release notes from git commits since the previous published build.
4. Creates or updates a **GitHub Release** (`v<version>`) with the APK, `.sha256` checksum file, and release notes attached.
5. Deploys the **GitHub Pages** landing site, latest APK, `build-info.json`, and dataset manifest.

### One-Time Repository Setup

To let the workflow publish both **GitHub Releases** and **GitHub Pages**:

1. Go to **Settings → Actions → General → Workflow permissions** and select **Read and write permissions**, then click **Save**.
2. Go to **Settings → Pages → Build and deployment** and set **Source** to **GitHub Actions**.

### Cutting a New Release

1. Open the **Actions** tab and select **Build APK & Deploy GitHub Pages**.
2. Click **Run workflow**.
3. Enter the **Release version number** (for example `2.5` or `2.5.1`) and click **Run workflow**.

### Uploading Feature Screenshots

Upload PNG captures into `docs/assets/screenshots/` using the exact filenames below—the GitHub Pages showcase section swaps styled placeholders for your screenshots automatically on the next deploy:

| Filename | Screen | Frame Ratio |
| --- | --- | --- |
| `home.png` | Home & Dashboard | Phone portrait (9:19.5) |
| `diet-builder.png` | Diet Plan Builder & 24h Macro Donut | Phone portrait (9:19.5) |
| `add-food.png` | Add Food Sheet & Visual Detail Card | Phone portrait (9:19.5) |
| `labs-alerts.png` | Lab Master Catalog & Conflict Alerts | Phone portrait (9:19.5) |
| `pdf-preview.png` | PDF Preview & Android Print | Phone portrait (9:19.5) |
| `tablet-layout.png` | Tablet Dual-Pane Workspace | Tablet landscape (16:10) |

---

## Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt              # Navigation, adaptive rail/bottom bar, biometric lock gate
├── data/
│   ├── ClinicalEngine.kt        # BMI cutoffs, energy equations, scaling, unit conversions
│   ├── ClinicalValidator.kt     # Strict inline clinical validation & dynamic lab alerts
│   ├── SettingsStore.kt         # DataStore preferences (theme, lock, sync URL, USDA key)
│   ├── SunkitaRepository.kt     # Room v2 repository & backup/restore coordination
│   ├── db/                      # Room database, DAO & MIGRATION_1_2
│   └── model/                   # Clinical & food composition Room entities
├── ui/
│   ├── SunkitaViewModel.kt      # State management, sync, USDA search, PDF & backups
│   ├── components/              # Shared M3 components, charts & navigation chrome
│   ├── screens/                 # Home, Plans, Builder, Library, PDF Preview, Settings
│   └── theme/                   # Olive-sage M3 light/dark theme & typography
├── util/
│   ├── AppUpdateChecker.kt      # Fetches build-info.json for update checks
│   ├── ClinicalPdfExporter.kt   # Multi-page PDF export & sharing
│   ├── EncryptedBackupManager.kt# AES-256-GCM / PBKDF2 backup format v2
│   ├── FoodDataSyncManager.kt   # Manifest sync, checksum verify, USDA API & CSV/JSON import
│   └── SunkitaSyncWorker.kt     # Periodic Wi-Fi background sync
└── widget/                      # Recent plans home screen AppWidget

scripts/build_food_datasets.py   # IFCT 2017, Anuvaad INDB & CoFID pack builder
docs/                            # Olive-sage GitHub Pages landing site
.github/workflows/pages.yml      # CI build, dataset sync, GitHub Releases & Pages deploy
```

---

## Support & Feedback

- **Bug Reports & Feature Requests:** Open an issue in the repository **Issues** tab or use **Settings → About & Support** inside the app.
- **Direct Contact:** [sunjoyxinide@gmail.com](mailto:sunjoyxinide@gmail.com)
