# RupeeOrbit (`Beta v1.1`)

Privacy-first native Android Expense & Wealth Tracker built with **Kotlin**, **Jetpack Compose**, local **SQLite**, and on-device **Google ML Kit OCR**.

> **Core Privacy Guarantee:** Every transaction, bank SMS, and UPI receipt screenshot is processed 100% on your device. Your data lives strictly in your phone's local SQLite database or your own personal Google Drive (`My Drive / RupeeOrbit_backup`)—**never** on any third-party server.

---

## Features

### 1. On-Device UPI Screenshot OCR & Universal Share Target (`v1.1`)
- **Share Directly from UPI Apps:** Appears as **RupeeOrbit** in the Android Share Sheet across **PhonePe, Google Pay, BHIM UPI, Paytm**, WhatsApp, and Gallery (`ACTION_SEND` & `ACTION_SEND_MULTIPLE` for `image/*` and `*/*`).
- **In-App Gallery Scanner:** Tap **Scan** inside the New Transaction sheet or **Studio → Scan UPI Screenshot** to pick any saved payment screenshot.
- **100% Offline ML Kit Parsing:** Extracts **Amount**, **Merchant / Sender**, **Exact Date & Time**, **12-digit UTR / UPI Reference** (saved as `Ref:<digits>` so future SMS Sync auto-deduplicates), **Bank / Card Account match** (via bank name + masked last digits), and **Remarks → Comment** (filtering `"NO REMARK"` / `"UPI"`).
- **Symmetric Expense & Income Detection:** Uses account direction (`Debited account` / `Debited from` / `To UPI ID` / `Paid` vs `Credited account` / `Credited to` / `From UPI ID` / `Received`) so expanded receipt timelines (such as BHIM's *Process details*) never misclassify expenses or income.

### 2. NeoPOP Luxury UI & 3 Themes (`v1.1`)
- **3 Built-in Themes:** **NeoPOP Carbon** (default matte-dark luxury), **NeoPOP Ivory** (warm gallery light), and **Club Emerald** (midnight emerald & champagne gold), switchable from the Home masthead or **Studio → Settings & Themes**.
- **Asymmetric Floating Dock:** Floating obsidian capsule navigation (**PULSE • INSIGHTS • VAULT • STUDIO**) paired with a detached NeoPOP `+` action button.
- **Pulse (Home) Bento Cockpit:** 16-block segmented monthly budget bar, daily burn rate, Inflow vs Net Cashflow ticker, tactile **SYNC SMS** button, top spending category spotlight, compact Debts/Scheduled/Duplicate strips, search + type filter, and **date-grouped ledger cards** (`TODAY`, `YESTERDAY`, date headers with daily spend subtotals).
- **Vault (Accounts) Portfolio:** Liquid Assets vs Liabilities monolith with ratio bar, **horizontal swipeable metallic Credit Card deck** (gold EMV chip, embossed digits, vivid red due total, utilization bar, Statement/Due days, and `PAY BILL` button), **2-column Bank & Wallet Bento grid**, and sculpted **Home Loan Payoff cards** (`% PAID` progress bar + `PAY EMI`).

### 3. On-Device Bank, UPI & Credit Card SMS Auto-Reader
- **Universal Indian Bank SMS Parser:** Automatically parses debit/credit/UPI/card/FASTag/loan EMI SMS in real time (`SmsTransactionReceiver`) and via full inbox sync (`SmsInboxScanner`).
- **Spam, Promo & Statement-Summary Filtering:** Enforces a mandatory completed-transaction verb gate and filters recharge promos, OTPs, and statement-generated summaries.
- **Word-Boundary Smart Categorization:** Matches merchant keywords strictly on word boundaries so substrings never false-match.
- **Double-Entry & Exact-Reference Deduplication:** Automatically merges 100% matching reference-ID duplicates and cross-account transfer legs (e.g., Bank Debit + Credit Card/Loan EMI Credit), while persisting resolved SMS hashes (`resolved_sms_hashes`) so merged or deleted SMS never reappear on re-sync.

### 4. Multi-Account Management
- Supports **Bank Accounts**, **Credit Cards**, **Loan Accounts**, **Wallets / FASTag**, and **Cash** with full Add, Edit, and Delete controls.
- **Credit Cards:** Tracks Credit Limit, Statement Generation Day, Payment Due Day, Utilization %, smart Billing Cycle auto-selection (auto-opens the last active cycle if the new cycle has zero transactions), and automated Bill Due reminder notifications.
- **Loan Accounts:** Tracks Original Loan Amount, Remaining Principal (displayed in red as debt), `% Paid` progress, EMI Due Day, and 1-tap `PAY EMI` transfers.
- **Clear Color Semantics:** Positive assets (Banks/Wallets/Cash) in green, negative balances and outstanding Credit Card / Loan liabilities in vivid red.

### 5. Smart Categorization, Transfers, Comments & 3-Line Ledger
- **Dynamic Merchant Category Memory:** Remembers the most recently assigned category for every merchant (`merchant_categories` table) and automatically applies it to future transactions across SMS, Manual entry, Voice entry, Screenshot OCR, and CSV import.
- **Categorized Transfers:** Dedicated **Add Category** toggle for Transfers (enabled by default, exclusive to Transfers) so categorized transfers like Home Loan EMIs or SIPs are counted inside Expenses, Insights, Budgets, and Calendar totals.
- **Transaction Comments:** Dedicated personal **Comment** field on every transaction—displayed on rows, searchable on Home, and included in JSON/CSV backups.
- **3-Line Transaction Rows & Searchable Category Grid:** Clean 3-line layout (Category, Account details, Date & Time + optional Comment) and a searchable 3-column Category Grid Picker.
- **Custom Categories & Icons:** 22 Expense + 6 Income default categories (including *Repair & Maintenance*, *Utilities*, *Others*) plus a 34-icon & color picker to create or edit custom categories.

### 6. Financial Insights, Budgets & Views
- **Insights Dashboard:** Week, Month, Year, and Custom date-range analysis with previous-period comparison toggle and `% vs prev` delta badges.
- **Categories & Top Merchants:** Multi-color stacked category proportion ribbon + interactive Donut chart and ranked `#1 #2 #3` Merchant leaderboard. Tapping any Category or Merchant opens a persistent drill-down sheet that stays open and live-updates after editing transactions.
- **Interactive Trends & Stats:** Switchable smooth Curve and Bar charts with touch scrubbing, Payment Modes breakdown, Predicted Period Spending, and daily / per-transaction averages.
- **Overall & Category Monthly Budgets:** Set both an overall monthly budget and per-category monthly limits with live spend progress and over-budget alerts.
- **Day & Calendar Views:** Dedicated Day View and interactive Calendar View showing daily green income and red expense totals on every date.

### 7. Voice Logging, Debts, Scheduled EMIs & Global Privacy
- **Voice Transaction Entry:** Hands-free Indian-English speech parsing (`VoiceTransactionParser`) supporting amounts (`30`, `2.5k`, `1 lakh`), categories, accounts, and merchants.
- **Debts & Split Tracker:** Track lent/borrowed amounts with due-date reminder notifications and 1-tap settlement logging.
- **Scheduled EMIs & Recurring Bills:** Schedule recurring EMIs/bills with automatic or manual 1-tap execution.
- **Global Privacy Eye:** 1-tap hide/unhide (`₹ •••••`) synced globally across Pulse, Insights, Vault, and Account Details.
- **First-Run Interactive Guide:** Built-in onboarding tour explaining core features (re-accessible anytime from Studio).

### 8. Google Drive Cloud Vault, CSV Portability & Smooth Performance
- **Mandatory Google Sign-In Gate:** Connects your Google account before entering the app so cloud backups are always ready.
- **Google Drive Single-File Overwrite Backup:** Saves and overwrites `My Drive / RupeeOrbit_backup / RupeeOrbit_Backup.json` via Google Drive REST API v3 (with automatic Drive-hinted SAF fallback), plus **Daily 8:00 AM Auto-Backup** and 1-tap **Restore from Google Drive**.
- **Metadata-Aware CSV Import & Export:** Exports/imports full transaction history along with `ACCOUNT` setup rows (exact opening balances, credit card limits/cycles, and loan principals) and includes an offline statement converter toolkit under `tools/bank_statement_csv_agent/`.
- **Zero-Freeze Architecture:** Heavy operations (SMS inbox sync, CSV import/export, Drive backup/restore, ML Kit OCR) run off the main thread on `Dispatchers.IO` inside atomic SQLite transactions with a floating progress indicator.

---

## Tech Stack & Project Structure

- **Language & UI:** Kotlin, Jetpack Compose, Material 3
- **Database:** Local SQLite (`RupeeOrbitDatabase`, schema v8) with `StateFlow` reactive repository
- **OCR:** Google ML Kit Text Recognition (`com.google.mlkit:text-recognition:16.0.1`, bundled offline)
- **Cloud Auth & Backup:** Google Play Services Auth (`play-services-auth:21.3.0`) + Google Drive REST API v3 + Android SAF

```text
app/src/main/java/com/rupeeorbit/app/
├── MainActivity.kt              # Root Compose host, Share Target handler, Drive & SAF launchers
├── data/                        # SQLite DB, Repository, BackupManager (JSON/CSV), GoogleDriveApiClient
├── model/                       # Account, Category, Transaction, Debt, ScheduledTransaction models
├── ocr/                         # On-device ML Kit UPI Screenshot OCR & layout-aware parser
├── reminders/                   # Daily Drive backup, Credit Card due, Debt & Boot reschedule receivers
├── sms/                         # Bank SMS BroadcastReceiver, Inbox Scanner & Universal SMS Parser
├── ui/                          # ViewModel, NeoPOP Themes, CommonComponents, Screens & Bottom Sheets
├── util/                        # Indian Rupee & date formatters
└── voice/                       # Voice transaction parser
```

---

## Release History

- **`v1.1` (Beta 1.1):** Complete NeoPOP Carbon / Ivory / Club Emerald UI redesign, asymmetric floating dock, metallic Credit Card deck, 2-column Bank Bento grid, Loan Payoff cards, date-grouped Home ledger, upgraded Insights & Studio hub, and on-device ML Kit UPI Screenshot OCR with universal Android Share Target (PhonePe, GPay, BHIM, Paytm).
- **`v1.0` (Beta 1.0):** Initial production-ready release with SQLite local storage, Bank SMS auto-reader, double-entry deduplication, dynamic merchant category memory, categorized transfers, comments, budgets, voice entry, CSV metadata import/export, and Google Drive daily backup.

---

## Build Requirements

- **JDK:** 17+ (Android Studio JBR recommended)
- **Android SDK:** `compileSdk = 37`, `minSdk = 26`, `targetSdk = 36`
- **Build Debug APK:**
  ```bash
  ./gradlew assembleDebug
  ```
- **Optional (Direct Google Drive REST API v3):** Register an Android OAuth 2.0 Client ID in Google Cloud Console for package `com.rupeeorbit.app` with your signing keystore SHA-1 and enable **Google Drive API**. Without it, RupeeOrbit seamlessly falls back to the Drive-hinted Android Storage Access Framework (SAF) picker.
