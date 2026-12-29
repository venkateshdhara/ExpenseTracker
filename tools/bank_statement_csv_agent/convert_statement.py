#!/usr/bin/env python3
"""
Isolated multi-format Indian Bank & Credit Card Statement -> RupeeOrbit CSV Converter.
Handles HDFC, SBI, ICICI, Axis, Kotak, Union Bank, IDFC, Credit Cards, and Wallets.
Auto-detects header offset rows, delimiters (CSV/TSV/;), separate Debit/Credit columns,
single Amount + Dr/Cr columns, inline Dr/Cr suffixes, and signed amounts.
100% local & offline for complete financial privacy.
"""
import argparse
import csv
import re
from datetime import datetime
from pathlib import Path

EXPENSE_KEYWORDS = [
    ("Food & Dining", ["swiggy", "zomato", "dominos", "pizza", "kfc", "mcdonald", "starbucks", "cafe", "restaurant", "biryani", "hotel", "dining", "bakery", "tiffin", "chai"]),
    ("Groceries", ["dmart", "bigbasket", "blinkit", "zepto", "instamart", "supermarket", "grocery", "kirana", "reliance fresh", "more retail", "spencer"]),
    ("Travelling", ["uber", "ola", "rapido", "irctc", "indigo", "air india", "makemytrip", "redbus", "metro", "petrol", "fuel", "hpcl", "bpcl", "iocl", "fastag", "toll", "indigo"]),
    ("Entertainment", ["pvr", "inox", "bookmyshow", "netflix", "spotify", "prime video", "hotstar", "cinema", "movie", "disney"]),
    ("Medical", ["apollo", "pharmacy", "medplus", "pharmeasy", "1mg", "hospital", "clinic", "doctor", "diagnostic", "medical", "lab"]),
    ("Personal Care", ["salon", "nykaa", "urban company", "spa", "grooming", "skincare"]),
    ("Education", ["school", "college", "tuition", "udemy", "coursera", "books", "exam", "fee", "university"]),
    ("Bills & Utilities", ["electricity", "power", "water", "gas", "broadband", "bescom", "tsspdcl", "tata power", "billdesk", "utility", "act fibernet", "mseb"]),
    ("Investments", ["zerodha", "groww", "upstox", "mutual fund", "sip", "nps", "ppf", "kuvera", "demat", "iccl", "clearing corp"]),
    ("Rent", ["rent", "nobroker", "housing", "landlord", "pg rent", "hostel"]),
    ("Taxes", ["income tax", "gst", "challan", "tax", "tin-nsdl", "cbdt"]),
    ("Insurance", ["lic", "insurance", "policybazaar", "hdfc ergo", "star health", "icici lombard", "acko", "premium"]),
    ("Gift & Donation", ["gift", "donation", "charity", "ketto", "milaap", "temple", "flowers"]),
    ("Wellness", ["gym", "cult.fit", "cultfit", "yoga", "fitness", "wellness"]),
    ("Loans", ["emi", "loan", "bajaj finserv", "home loan", "car loan", "personal loan", "ecs/ach"]),
    ("Mobile Recharge", ["jio", "airtel", "vodafone", "bsnl", "recharge", "dth", "tataplay", "vi "]),
    ("Apparel", ["myntra", "ajio", "zara", "h&m", "uniqlo", "westside", "pantaloons", "trends", "nike", "adidas", "puma", "decathlon"]),
    ("Baby Care", ["firstcry", "baby", "pampers", "huggies", "diaper", "mothercare"]),
    ("Shopping", ["amazon", "flipkart", "meesho", "tatacliq", "croma", "reliance digital", "mall", "store", "ikea"]),
]

INCOME_KEYWORDS = [
    ("Salary", ["salary", "payroll", "wages", "stipend", "sal cr"]),
    ("Coupons", ["cashback", "coupon", "reward", "bonus", "voucher"]),
    ("Returns", ["refund", "reversal", "reversed", "return"]),
    ("Investments", ["dividend", "interest", "int.pd", "redemption", "zerodha", "groww"]),
    ("Sold Items", ["olx", "cashify", "sold", "resale"]),
]

SKIP_NARRATIONS = [
    "opening balance", "closing balance", "brought forward", "carried forward",
    "total", "statement summary", "page "
]

DATE_FORMATS = [
    "%d/%m/%Y", "%d-%m-%Y", "%Y-%m-%d", "%d/%m/%y", "%d-%m-%y",
    "%d %b %Y", "%d-%b-%Y", "%d %b %y", "%d-%b-%y", "%d %B %Y",
    "%m/%d/%Y", "%Y/%m/%d", "%Y-%m-%d %H:%M", "%d/%m/%Y %H:%M:%S"
]


def parse_date(raw: str) -> str | None:
    s = re.sub(r"\s+", " ", (raw or "").strip())
    if not s:
        return None
    for fmt in DATE_FORMATS:
        try:
            dt = datetime.strptime(s, fmt)
            return dt.strftime("%Y-%m-%d 12:00")
        except ValueError:
            continue
    return None


def parse_amount_and_sign(raw: str) -> tuple[float, str | None]:
    text = (raw or "").strip()
    if not text:
        return 0.0, None
    lower = text.lower()
    hint = None
    if lower.endswith("cr") or " cr" in lower or text.startswith("+"):
        hint = "INCOME"
    elif lower.endswith("dr") or " dr" in lower or text.startswith("-"):
        hint = "EXPENSE"
    cleaned = re.sub(r"[^0-9.]", "", text.replace(",", ""))
    try:
        return abs(float(cleaned)), hint
    except ValueError:
        return 0.0, None


def infer_category(tx_type: str, text: str) -> str:
    lower = text.lower()
    if tx_type == "INCOME":
        for cat, kws in INCOME_KEYWORDS:
            if any(k in lower for k in kws):
                return cat
        return "Others"
    for cat, kws in EXPENSE_KEYWORDS:
        if any(k in lower for k in kws):
            return cat
    return "Food & Dining"


def clean_title(narration: str) -> str:
    s = re.sub(r"(?i)^(upi|imps|neft|rtgs|pos|atm|ach|ecs|mmt)[/\-\s]+", "", narration.strip())
    parts = [p.strip() for p in re.split(r"[/\-|@]", s) if len(p.strip()) >= 2 and not re.fullmatch(r"[0-9]+", p.strip())]
    filtered = [p for p in parts if p.lower() not in ("dr", "cr", "p2a", "p2m", "upi", "okaxis", "okhdfcbank", "okicici", "oksbi", "ybl", "ibl", "axl")]
    return (filtered[0] if filtered else narration.strip())[:44] or "Bank Transaction"


def detect_header_row(raw_rows: list[list[str]]) -> int:
    for idx, row in enumerate(raw_rows[:40]):
        joined = " ".join(c.lower().strip() for c in row if c)
        has_date = any(k in joined for k in ("date", "txn", "value dt"))
        has_desc = any(k in joined for k in ("narration", "description", "particulars", "remarks", "details", "merchant"))
        has_amt = any(k in joined for k in ("debit", "credit", "withdrawal", "deposit", "amount"))
        if has_date and (has_desc or has_amt):
            return idx
    return 0


def find_col_idx(headers: list[str], candidates: list[str]) -> int | None:
    norm = [h.lower().strip() for h in headers]
    for cand in candidates:
        for i, h in enumerate(norm):
            if cand in h:
                return i
    return None


def read_table(input_path: Path) -> list[list[str]]:
    ext = input_path.suffix.lower()
    if ext == ".xlsx":
        import openpyxl  # optional dependency for Excel files
        wb = openpyxl.load_workbook(input_path, read_only=True, data_only=True)
        ws = wb.active
        return [["" if c is None else str(c) for c in row] for row in ws.iter_rows(values_only=True)]
    text = input_path.read_text(encoding="utf-8-sig", errors="replace")
    sample = "\n".join(text.splitlines()[:25])
    delimiter = ","
    try:
        delimiter = csv.Sniffer().sniff(sample, delimiters=",\t;|").delimiter
    except csv.Error:
        if "\t" in sample:
            delimiter = "\t"
    return list(csv.reader(text.splitlines(), delimiter=delimiter))


def convert_statement(input_path: Path, output_path: Path, account_name: str, is_credit_card: bool = False) -> tuple[int, int]:
    raw_rows = read_table(input_path)
    if not raw_rows:
        return 0, 0
    header_idx = detect_header_row(raw_rows)
    headers = raw_rows[header_idx]
    date_i = find_col_idx(headers, ["txn date", "transaction date", "date", "value dt", "value date"])
    desc_i = find_col_idx(headers, ["narration", "description", "particulars", "remarks", "details", "merchant", "title"])
    debit_i = find_col_idx(headers, ["withdrawal", "debit", "dr amt", "spend"])
    credit_i = find_col_idx(headers, ["deposit", "credit", "cr amt"])
    amount_i = find_col_idx(headers, ["amount", "txn amt"])
    type_i = find_col_idx(headers, ["dr/cr", "cr/dr", "type"])

    seen = set()
    rows_out = []
    dupes = 0

    for row in raw_rows[header_idx + 1:]:
        if not row or all(not c.strip() for c in row):
            continue
        raw_date = row[date_i] if date_i is not None and date_i < len(row) else ""
        date_str = parse_date(raw_date)
        if not date_str:
            continue

        narration = (row[desc_i] if desc_i is not None and desc_i < len(row) else "").strip()
        if not narration or any(k in narration.lower() for k in SKIP_NARRATIONS):
            continue

        tx_type = "EXPENSE"
        amount = 0.0

        d_val = parse_amount_and_sign(row[debit_i])[0] if debit_i is not None and debit_i < len(row) else 0.0
        c_val = parse_amount_and_sign(row[credit_i])[0] if credit_i is not None and credit_i < len(row) else 0.0

        if d_val > 0 and c_val == 0:
            tx_type, amount = "EXPENSE", d_val
        elif c_val > 0 and d_val == 0:
            tx_type, amount = "INCOME", c_val
        elif amount_i is not None and amount_i < len(row):
            amt, inline_hint = parse_amount_and_sign(row[amount_i])
            amount = amt
            t_col = (row[type_i] if type_i is not None and type_i < len(row) else "").lower()
            if inline_hint:
                tx_type = inline_hint
            elif "cr" in t_col or "credit" in t_col or "income" in t_col:
                tx_type = "INCOME"
            else:
                tx_type = "EXPENSE"
            if is_credit_card and inline_hint is None and "cr" not in t_col and "refund" not in narration.lower():
                tx_type = "EXPENSE"

        if amount <= 0:
            continue

        title = clean_title(narration)
        dedup_key = (date_str[:10], tx_type, round(amount, 2), title.lower())
        if dedup_key in seen:
            dupes += 1
            continue
        seen.add(dedup_key)

        category = infer_category(tx_type, narration)
        rows_out.append([
            date_str, tx_type, title, category, account_name, "", f"{amount:.2f}", narration[:90], "Statement"
        ])

    output_path.parent.mkdir(parents=True, exist_ok=True)
    with output_path.open("w", encoding="utf-8", newline="") as out:
        writer = csv.writer(out)
        writer.writerow(["Date", "Type", "Title", "Category", "Account", "ToAccount", "Amount", "Note", "Source"])
        writer.writerows(rows_out)
    return len(rows_out), dupes


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description="Multi-format Bank/Card Statement -> RupeeOrbit CSV")
    ap.add_argument("--input", required=True, help="Path to bank statement (.csv, .tsv, .txt, .xlsx)")
    ap.add_argument("--output", required=True, help="Output RupeeOrbit CSV path")
    ap.add_argument("--account", default="HDFC Savings", help="Target RupeeOrbit Account Name")
    ap.add_argument("--credit-card", action="store_true", help="Treat statement as a Credit Card statement")
    args = ap.parse_args()
    count, skipped = convert_statement(Path(args.input), Path(args.output), args.account, args.credit_card)
    print(f"Converted {count} transactions (skipped {skipped} duplicates) -> {args.output}")
