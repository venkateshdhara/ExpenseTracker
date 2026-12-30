# RupeeOrbit (`Beta v1.2`)

Privacy-first native Android Expense & Wealth Tracker built with **Kotlin**, **Jetpack Compose**, local **SQLite**, and on-device **Google ML Kit OCR**.

> **Core Privacy Guarantee:** Every transaction, bank SMS, and UPI receipt screenshot is processed 100% on your device. Your data lives strictly in your phone's local SQLite database or your own personal Google Drive (`My Drive / Rupee Orbit Wallet Backup`)—**never** on any third-party server.

---

## Features

### 1. Orbit Minimal × Modern Finance Visual Identity & 3 Themes (`v1.2`)
- **Distinctive RupeeOrbit Brand System:** Custom concentric **`OrbitBrandMark`**, dual-ring **`OrbitPaceRing`** (live monthly spend arc + copper calendar-pace orbiting planet dot), and embedded **`CashflowSparkline`** daily spend telemetry.
- **3 Semantic Token-Driven Themes:** **Orbit Midnight** (midnight graphite & cobalt), **Orbit Minimal** (editorial warm alabaster, deep pine teal & copper), and **Orbit Pine Dark** (nocturnal pine & luminous mint teal) — all powered by expanded `OrbitThemeTokens` (`surfaceElevated`, `subtleDivider`, `statusSuccess`, `statusWarning`, `statusError`, `statusInfo`, `secondaryAccent`) with verified light/dark contrast.
- **Clear Financial Navigation:** Floating capsule bottom dock (**Home • Insights • Accounts • More**) paired with a detached `+` Add Transaction action button.
- **App-Wide System Back Navigation (`v1.2`):** Dedicated `BackHandler` coverage across all 10 More sub-screens, Account Detail, Spotlight Tour, 5-page App Guide, Home search/filter reset, tab return, and a double-back-to-exit guard on Home.

### 2. Redesigned More Screen — *Orbit Precision Hub* (`v1.2`)
- **Compact Masthead & Account Bar:** Workspace title, quick theme switcher chip, and single-layer Google account identity strip with private-vault status pill.
- **4-State Google Drive Cloud Backup Card:** Clean single-layer telemetry card with animated status indicators (**Synced**, **Syncing…**, **Backup failed**, **Not linked / Not connected**), last sync timestamp, folder path (`My Drive / Rupee Orbit Wallet Backup`), primary **Backup Now / Retry** action, and **Daily automatic backup (8:00 AM)** toggle.
- **3×2 Finance Management Grid:** Compact, anti-truncation squircle cards for **Transactions**, **Scheduled**, **Budgets**, **Categories**, **SMS Reader**, and **Debts** with live micro-badges.
- **3-Segment Calendar & Views Strip:** Unified compact bar for **Day**, **Calendar**, and **Custom** views.
- **4 Logical Utility Groups:** Organized into **Data Management**, **Import & Export**, **Application Preferences**, and **Account Management** (with clearly highlighted destructive styling and confirmation safeguard for **Erase All Transactions**).

### 3. Interactive In-App Spotlight Tour + 5-Page App Guide (`v1.2`)
- **Live Focus Coachmark Tour (`SpotlightTourOverlay`):** Runs automatically on first launch after Google Sign-In, dimming the screen with a spring-animated clear cutout and pulsing orbital highlight ring right over 8 live UI hotspots (Privacy Eye, Theme Switcher, Orbit Pace Card, Sync SMS/UPI/Voice bar, `+` FAB, Insights tab, Accounts tab, and Cloud Backup & Tools) while switching tabs automatically.
- **Dual Access in More:** Replay either **Interactive Spotlight Tour** or the classic 5-page **App Guide & Features Tour** anytime under **More → Application Preferences**.

### 4. Zero-OAuth Silent Personal Google Drive Backup & Auto-Restore (`v1.2`)
- **Strict Personal Google Drive Storage:** Blocks local `Downloads` storage everywhere — never silently writes backups to phone downloads.
- **1-Time Drive Link → Silent Sync:** Link `RupeeOrbit_Backup.json` inside **`My Drive / Rupee Orbit Wallet Backup`** once (zero OAuth setup required); every subsequent **Backup Now** and **Daily 8:00 AM Auto-Backup** overwrites that exact Drive file silently in the background via Google Drive's File ID.
- **Automatic Filename Restore:** Tapping **Restore Backup from Google Drive** automatically resolves your linked or persisted **`RupeeOrbit_Backup.json`** grant in 1 tap (falling back to Drive picker on brand-new devices).
- **SMS Hash Preservation (`sourceSmsHash`):** JSON backups export and restore `sourceSmsHash` so syncing SMS after a backup restore never re-imports or double-deducts previously recorded bank SMS.

### 5. On-Device UPI Screenshot OCR & Universal Share Target
- **Share Directly from UPI Apps:** Appears as **RupeeOrbit** in the Android Share Sheet across **PhonePe, Google Pay, BHIM UPI, Paytm**, WhatsApp, and Gallery (`ACTION_SEND` & `ACTION_SEND_MULTIPLE` for `image/*` and `*/*`).
- **In-App Gallery Scanner:** Tap **Scan UPI** on Home, inside the New Transaction sheet, or in **More → Scan UPI Screenshot**.
- **100% Offline ML Kit Parsing:** Extracts **Amount**, **Merchant / Sender**, **Exact Date & Time**, **12-digit UTR / UPI Reference** (saved as `Ref:<digits>` for automatic SMS deduplication), **Bank / Card Account match**, and **Remarks → Comment**.
- **Symmetric Expense & Income Detection:** Uses account direction (`Debited account` / `Debited from` / `To UPI ID` / `Paid` vs `Credited account` / `Credited to` / `From UPI ID` / `Received`) so expanded receipt timelines (such as BHIM's *Process details*) never misclassify expenses or income.

### 6. On-Device Bank, UPI & Credit Card SMS Auto-Reader
- **Universal Indian Bank SMS Parser:** Automatically parses debit/credit/UPI/card/FASTag/loan EMI SMS in real time (`SmsTransactionReceiver`) and via full inbox sync (`SmsInboxScanner`).
- **Spam, Promo & Statement-Summary Filtering:** Enforces a mandatory completed-transaction verb gate and filters recharge promos, OTPs, and statement-generated summaries.
- **Word-Boundary Smart Categorization:** Matches merchant keywords strictly on word boundaries so substrings never false-match.
- **Double-Entry, Reference & Identical-Body Deduplication:** Automatically merges 100% matching reference-ID duplicates, identical-body SMS duplicates (even when bank alerts use alphanumeric references like `InfoBIL*INFT`), and cross-account transfer legs, while persisting resolved SMS hashes (`resolved_sms_hashes`).

### 7. Multi-Account Management, Smart Categories, Insights & Voice
- **5 Account Types:** **Bank Accounts**, **Credit Cards** (statement/due dates, utilization %, smart cycle auto-selection, bill due reminders), **Loan Accounts** (remaining principal, `% Paid` progress, 1-tap `PAY EMI`), **Wallets / FASTag**, and **Cash**.
- **Dynamic Merchant Category Memory:** Remembers the latest assigned category per merchant (`merchant_categories` table) across SMS, Manual entry, Voice entry, Screenshot OCR, and CSV import.
- **Categorized Transfers & Comments:** Optional **Add Category** toggle exclusive to Transfers (enabled by default so Loan EMIs/SIPs count toward Expenses & Budgets) plus a searchable **Comment** field on every transaction.
- **Custom Categories & Icons:** 22 Expense + 6 Income defaults plus a 34-icon & color picker and searchable 3-column Category Grid Picker.
- **Insights, Budgets, Voice & CSV:** Week/Month/Year/Custom analytics with previous-period comparison, persistent Category & Merchant drill-downs, smooth Curve/Bar charts, Overall & Category Monthly Budgets, Indian-English Voice entry, Debts & Scheduled EMIs, Global Privacy Eye (`₹ •••••`), and metadata-aware CSV Import/Export running off-main-thread on `Dispatchers.IO`.

---

## Tech Stack & Project Structure

- **Language & UI:** Kotlin, Jetpack Compose, Material 3
- **Database:** Local SQLite (`RupeeOrbitDatabase`, schema v8) with `StateFlow` reactive repository
- **OCR:** Google ML Kit Text Recognition (`com.google.mlkit:text-recognition:16.0.1`, bundled offline)
- **Cloud Backup:** Android Storage Access Framework (Google Drive DocumentProvider persistent File ID sync) + Google Drive REST API v3 client

```text
app/src/main/java/com/rupeeorbit/app/
├── MainActivity.kt              # Root Compose host, BackHandler stack, Share Target, Drive & CSV launchers
├── data/                        # SQLite DB, Repository, BackupManager (JSON/CSV), GoogleDriveApiClient
├── model/                       # Account, Category, Transaction, Debt, ScheduledTransaction models
├── ocr/                         # On-device ML Kit UPI Screenshot OCR & layout-aware parser
├── reminders/                   # Daily Drive backup, Credit Card due, Debt & Boot reschedule receivers
├── sms/                         # Bank SMS BroadcastReceiver, Inbox Scanner & Universal SMS Parser
├── ui/                          # ViewModel, Orbit Themes, CommonComponents, SpotlightTour, Screens & Sheets
├── util/                        # Indian Rupee & date formatters
└── voice/                       # Voice transaction parser
```

---

## Release History

- **`v1.2` (Beta 1.2):** Hybrid *Orbit Minimal × Modern Finance* identity (3 refined themes with semantic design tokens, `OrbitBrandMark`, `OrbitPaceRing`, `CashflowSparkline`, dark-mode contrast fixes), clean financial tab labels (`Home • Insights • Accounts • More`), complete *Orbit Precision Hub* More screen redesign, interactive 8-stop in-app Spotlight Tour (alongside retained 5-page App Guide), zero-OAuth silent Google Drive sync inside `My Drive / Rupee Orbit Wallet Backup` with auto-restore & local Downloads block, `sourceSmsHash` + identical-body SMS dedup fix, and comprehensive app-wide system Back navigation (`BackHandler`).
- **`v1.1` (Beta 1.1):** Complete NeoPOP UI redesign, asymmetric floating dock, metallic Credit Card deck, 2-column Bank Bento grid, Loan Payoff cards, date-grouped Home ledger, upgraded Insights & hub, and on-device ML Kit UPI Screenshot OCR with universal Android Share Target (PhonePe, GPay, BHIM, Paytm).
- **`v1.0` (Beta 1.0):** Initial production-ready release with SQLite local storage, Bank SMS auto-reader, double-entry deduplication, dynamic merchant category memory, categorized transfers, comments, budgets, voice entry, CSV metadata import/export, and Google Drive daily backup.

---

## Build Requirements

- **JDK:** 17+ (Android Studio JBR recommended)
- **Android SDK:** `compileSdk = 37`, `minSdk = 26`, `targetSdk = 36`
- **Build Debug APK:**
  ```bash
  ./gradlew assembleDebug
  ```
