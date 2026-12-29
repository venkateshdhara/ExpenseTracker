# RupeeOrbit (Beta 1.0)

Privacy-first native Android Expense Tracker built with **Kotlin**, **Jetpack Compose**, and local **SQLite**.

## Core Privacy Motto
All financial data stays strictly on your phone (local SQLite database) or inside your own personal Google Drive (`My Drive / RupeeOrbit_backup`) — **never** on any third-party server.

## Key Features
- **On-Device Bank, UPI & Credit Card SMS Auto-Reader:** Smart Indian bank SMS parser with word-boundary categorization, spam/promo & statement-summary filtering, and automatic double-entry transfer leg & reference-ID duplicate merging.
- **Multi-Account Management:** Bank Accounts, Credit Cards (with exact Statement Generation Day, Payment Due Day, Billing Cycle filter, Credit Limit, and automated Bill Due reminders), Loan Accounts (tracking remaining principal & EMI transfers), Wallets, and Cash.
- **Dynamic Merchant Category Memory:** Automatically remembers and applies the latest category assigned to each merchant across SMS, Manual entry, Voice entry, and CSV import.
- **Categorized Transfers & Comments:** Optional category tagging (enabled by default for Transfers) that links EMI/Investment transfers directly into Expenses & Budgets, plus a dedicated personal **Comment** field on every transaction.
- **Voice Transaction Logging:** Hands-free English voice entry parsing amount, category, account, and merchant.
- **Rich Analytics & Category Budgets:** Interactive Spending/Income pie charts with drill-down sheets, Merchant breakdown, Curve/Bar trend charts with live touch scrubbing, overall & per-category monthly budgets, and a global Privacy Eye toggle (`₹ •••••`).
- **Google Drive Backup & CSV Portability:** Mandatory Google Sign-In gate, direct Google Drive REST API v3 backup inside `My Drive / RupeeOrbit_backup / RupeeOrbit_Backup.json` (single-file overwrite + daily 8:00 AM auto-backup), plus metadata-aware CSV import/export and an offline Bank Statement → CSV converter (`tools/bank_statement_csv_agent/`).
- **3 Premium Themes:** Pure Pearl (Light), Aurora Neo-Glass, and Cyber Lime Bento.

## Build Requirements
- Android Studio / JDK 17+
- Android SDK (`compileSdk = 37`, `minSdk = 26`, `targetSdk = 36`)
- Optional for direct Google Drive API v3: register an Android OAuth 2.0 Client ID in Google Cloud Console for package `com.rupeeorbit.app` with your signing keystore SHA-1 and enable **Google Drive API**.
