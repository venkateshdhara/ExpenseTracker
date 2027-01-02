# RupeeOrbit (`v1.0.5` • Release 9)

Privacy-first native Android Expense & Wealth Tracker built with **Kotlin**, **Jetpack Compose**, local **SQLite**, on-device **Google ML Kit OCR**, and **Google Play Billing v8.3.0**.

> **Core Privacy Guarantee:** Every transaction, bank SMS/RCS message, and UPI receipt screenshot is processed 100% on your device. Your financial ledger lives strictly in your phone's local SQLite database or your own personal Google Drive (`My Drive / Rupee Orbit Wallet Backup`)—**never** on any third-party server.

---

## Features

### 1. Google Play Billing v8.3.0 Subscriptions & Post-Trial Read-Only Mode (`v1.0.5`)
- **Transparent 7-Day Free Trial:** Clearly disclosed on the Google Sign-In screen (`GoogleSignInGateScreen`)—full access for 7 days with no card required to start.
- **Simple Pricing (`rupeeorbit_pro`):** Choose **₹89 / month (`monthly-89`)** or **₹299 / year (`yearly-299`)** via Google Play Billing (`billing-ktx:8.3.0`) with automatic service reconnection, purchase acknowledgement, and **Restore Purchases**.
- **User-Friendly Post-Trial Read-Only Mode:** After the 7-day trial expires, users never lose access to their own data—**Home, Insights, Accounts, Calendar/History, CSV Export, and Restore Backup from Google Drive remain fully accessible**, while manual transaction entry, SMS/RCS auto-sync, UPI screenshot scanning, and CSV import prompt to subscribe.
- **4-Layer Anti-Tamper Trial Anchor:** Combines **Google Play Services Block Store** (`play-services-auth-blockstore:16.4.0`, HMAC-SHA256 signed with cloud backup), `PackageInfo.firstInstallTime`, `SharedPreferences`/SQLite Android Auto Backup, and a monotonic anti-clock-rollback guard across Play Store and sideloaded builds.
- **VIP Lifetime Free Allowlist:** Built-in `SubscriptionConfig.FREE_FOREVER_EMAILS` support for permanent complimentary accounts.

### 2. RCS for Business & Bank Balance Auto-Sync (`v1.0.5`)
- **Universal Balance Message Parser (`SmsParser.parseBalanceUpdate`):** Detects standalone balance updates across Indian banks (such as HDFC Bank RCS *"Your account balance for account ending with 1535 is ₹34,038.51"*) while strictly ignoring OTPs, credit limits, bill dues, and minimum-balance warnings.
- **3 Seamless Input Channels:**
  1. **GSMA RCS Business Card Sync (`SmsInboxScanner`):** **Sync SMS** scans both `content://sms/inbox` and `content://mms/inbox`, parsing GSMA RCS JSON rich cards (`application/vnd.gsma.botmessage.v1.0+json` `generalPurposeCard` / `generalPurposeCardCarousel` + `text/plain`) using the existing SMS permission.
  2. **Live RCS Notification Listener (`BankNotificationListenerService`):** Privacy-scoped strictly to messaging apps (Google Messages, Samsung Messages, OEM MMS), reading `MessagingStyle` rich cards with an automatic `content://mms/inbox` fallback and a 1-tap toggle in **More → SMS & RCS Auto-Reader**.
  3. **Shared Balance Card Screenshot OCR:** Sharing an RCS/SMS balance card screenshot directly to RupeeOrbit reconciles and updates that account's current balance immediately.
- **Chronological Post-Delta Reconciliation:** Prevents older balance messages from overwriting newer balances and adjusts for any transactions recorded after the balance timestamp.

### 3. On-Device Bank, UPI & Credit Card SMS Auto-Reader
- **Universal Indian Payment-Rail Parser:** Extracts structured narrations across **NEFT/RTGS** (16–22 char RBI UTRs for HDFC, ICICI, Axis, Kotak, SBI), **NPCI UPI** (`UPI/P2M`, `UPI/P2P`), **IMPS**, **NACH/ACH**, and **CTS-2010 Cheques**, alongside conversational bank SMS alerts.
- **Personal Contact & Spam Rejection:** Blocks 9+ digit personal mobile numbers (`isPersonalMobileSender`) while allowing TRAI DLT alphanumeric bank headers and institutional shortcodes, enforces a completed-transaction verb gate, strips balance clauses (`New bal:` / `Avl Bal:`) before amount extraction, and filters OTPs, promos, and statement summaries.
- **Smart Deduplication & Deleted-SMS Re-Log (Schema v9):** Auto-merges exact reference-ID duplicates, identical-body SMS duplicates, and cross-account transfer legs; deleting a logged SMS transaction unmarks its hash so tapping **Sync SMS** can cleanly re-import it.

### 4. On-Device UPI Screenshot OCR & Universal Share Target
- **Share Directly from UPI Apps:** Appears as **RupeeOrbit** in the Android Share Sheet across **PhonePe, Google Pay, BHIM UPI, Paytm**, and Gallery (`ACTION_SEND` & `ACTION_SEND_MULTIPLE` for `image/*` and `*/*`).
- **100% Offline ML Kit Parsing:** Extracts **Amount**, **Merchant / Sender**, **Exact Date & Time** (including Paytm's time-first `09:07 AM, 16 Jul 2026` format), **12-digit UTR / UPI Reference** (for automatic SMS deduplication), **Bank / Card Account match** (including Paytm multi-line `From:` blocks), and **Remarks → Comment**.
- **R8 Release-Safe ML Kit Rules:** Hardened `proguard-rules.pro` keeping `ComponentRegistrar` no-arg constructors, ML Kit vision pipelines, Play Billing 8.3.0, and Block Store under R8 Full Mode.

### 5. Orbit Minimal × Modern Finance Design & 3 Themes
- **Orbit Minimal Default Theme:** Fresh installs launch in **Orbit Minimal** (editorial warm alabaster, deep pine teal & copper), with **Orbit Midnight** and **Orbit Pine Dark** selectable anytime—all powered by semantic `OrbitThemeTokens`.
- **Distinctive Visual Telemetry:** Custom **`OrbitBrandMark`**, dual-ring **`OrbitPaceRing`**, and **`CashflowSparkline`** daily spend sparkline.
- **Redesigned More Screen (*Orbit Precision Hub*):** Compact account bar, 4-state **Google Drive Cloud Backup** card, 3×2 Finance Management grid, 3-segment **Day | Calendar | Custom** views bar, and 4 logical utility groups.
- **Interactive 8-Stop Spotlight Tour + 5-Page App Guide:** Animated cutout coachmark walkthrough on first launch, replayable anytime under **More → Application Preferences**.
- **App-Wide System Back Navigation:** Complete `BackHandler` coverage across all More sub-screens, Account Detail, Paywall, Spotlight Tour, App Guide, Home search reset, tab return, and double-back-to-exit guard.

### 6. Zero-OAuth Silent Google Drive Backup, Multi-Account & Insights
- **Strict Personal Google Drive Storage:** Blocks local `Downloads` storage everywhere; 1-time link to `My Drive / Rupee Orbit Wallet Backup / RupeeOrbit_Backup.json` enables silent 1-tap and daily 8:00 AM overwrites plus 1-tap automatic filename restore (preserving `sourceSmsHash`).
- **5 Account Types:** Bank Accounts, Credit Cards (statement/due cycles, utilization %, bill reminders), Loan Accounts (remaining principal, `% Paid`, 1-tap `PAY EMI`), Wallets / FASTag, and Cash.
- **Dynamic Merchant Category Memory, Categorized Transfers & Comments:** Remembers the latest category per merchant (`merchant_categories`), supports default-enabled Transfer categorization (so Loan EMIs/SIPs count in Expenses & Budgets), 34-icon custom categories, overall & category monthly budgets, Voice entry, Debts, Scheduled EMIs, Global Privacy Eye (`₹ •••••`), and off-main-thread CSV Import/Export.

---

## Tech Stack & Project Structure

- **Language & UI:** Kotlin, Jetpack Compose, Material 3
- **Database:** Local SQLite (`RupeeOrbitDatabase`, schema v9) with `StateFlow` reactive repository
- **OCR:** Google ML Kit Text Recognition (`com.google.mlkit:text-recognition:16.0.1`, bundled offline)
- **Monetization & Trial Anchor:** Google Play Billing (`com.android.billingclient:billing-ktx:8.3.0`) + Google Play Services Block Store (`com.google.android.gms:play-services-auth-blockstore:16.4.0`)
- **Cloud Backup:** Android Storage Access Framework (Google Drive DocumentProvider persistent File ID sync)

```text
app/src/main/java/com/rupeeorbit/app/
├── MainActivity.kt              # Root Compose host, Read-Only Mode gates, BackHandler stack, Share Target & SAF launchers
├── billing/                     # SubscriptionManager (Play Billing 8.3.0, Block Store trial anchor, VIP allowlist)
├── data/                        # SQLite DB (v9), Repository, BackupManager (JSON/CSV), GoogleDriveApiClient
├── model/                       # Account, Category, Transaction, Debt, ScheduledTransaction models
├── ocr/                         # On-device ML Kit UPI & RCS Balance Screenshot OCR parser
├── reminders/                   # Daily Drive backup, Credit Card due, Debt & Boot reschedule receivers
├── sms/                         # Bank SMS Receiver, GSMA RCS/MMS Inbox Scanner, BankNotificationListenerService & Universal SmsParser
├── ui/                          # ViewModel, Orbit Themes, CommonComponents, SpotlightTour, PaywallScreen, Screens & Sheets
├── util/                        # Indian Rupee & date formatters
└── voice/                       # Voice transaction parser
```

---

## Release History

- **`v1.0.5` (Release 9 / `versionCode = 9`):** Google Play Billing Library `8.3.0` (`rupeeorbit_pro`: ₹89/mo `monthly-89`, ₹299/yr `yearly-299`), 7-day no-card free trial disclosure on Google Sign-In, user-friendly post-trial **Read-Only Mode** (allows Insights & Google Drive Restore while gating new entries, SMS/RCS sync, and UPI OCR), 4-layer anti-tamper trial anchor with Google Play Services **Block Store**, **RCS for Business & SMS Balance Sync** (`content://mms/inbox` GSMA JSON reader + `BankNotificationListenerService` + OCR balance cards), universal Indian payment-rail SMS parser upgrades (NEFT/RTGS/UPI/IMPS/NACH/Cheque + personal mobile sender filter), deleted SMS re-log on Sync (DB v9), Paytm OCR timestamp & account fixes, R8 ML Kit ProGuard fix, and **Orbit Minimal** set as default theme.
- **`v1.0.0`:** Production release signing, R8 shrinking & resource optimization, adaptive launcher icon, and codebase redundancy cleanup.
- **`v1.2` (Beta 1.2):** Hybrid *Orbit Minimal × Modern Finance* identity, redesigned *Orbit Precision Hub* More screen, interactive 8-stop Spotlight Tour, zero-OAuth silent Google Drive sync with auto-restore, and app-wide Back navigation.
- **`v1.1` (Beta 1.1):** NeoPOP UI redesign, metallic Credit Card deck, Bank Bento grid, Loan Payoff cards, and on-device ML Kit UPI Screenshot OCR with universal Share Target.
- **`v1.0` (Beta 1.0):** Initial release with SQLite local storage, Bank SMS auto-reader, double-entry deduplication, merchant category memory, categorized transfers, comments, budgets, voice entry, CSV import/export, and Google Drive daily backup.

---

## Build Requirements

- **JDK:** 17+ (Android Studio JBR recommended)
- **Android SDK:** `compileSdk = 37`, `minSdk = 26`, `targetSdk = 36`
- **Build Debug APK:**
  ```bash
  ./gradlew assembleDebug
  ```
- **Build Signed Release APK & Play Store AAB** *(configure `keystore.properties` locally — gitignored)*:
  ```bash
  ./gradlew assembleRelease bundleRelease
  ```
