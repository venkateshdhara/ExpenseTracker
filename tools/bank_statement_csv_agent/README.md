# RupeeOrbit — Isolated Bank Statement to CSV Agent

This isolated local tool/agent converts Indian Bank, Credit Card, and Wallet statements (CSV / TXT / Excel / PDF via AI agent) into **RupeeOrbit's exact CSV import format** — 100% locally for complete financial privacy.

## Target RupeeOrbit CSV Schema
```csv
Date,Type,Title,Category,Account,ToAccount,Amount,Note,Source
2026-12-27 13:15,EXPENSE,Swiggy Biryani,Food & Dining,HDFC Savings,,640.0,UPI/SWIGGY,Statement
```

## Quick Local CLI Usage (for CSV bank statements)
```powershell
python convert_statement.py --input statement.csv --account "HDFC Savings" --output rupeeorbit_import.csv
```

Or simply upload any **PDF / Excel / CSV bank statement** in chat and ask to run the **`bank-statement-csv-agent`**!
