# Novus Ledger

Native Android bookkeeping app for small businesses and self-employed users.

## Current modules

- Dashboard with monthly income, expenses and balance
- Customer and invoice management, including due dates and reminders
- Income and expense transactions
- Monthly and yearly summaries
- VAT overview and print/export
- Monthly recurring transactions, booked automatically
- Bank statement import (CSV of common German banks, CAMT XML, ZIP) with category suggestions,
  invoice matching and duplicate detection; nothing is booked without confirmation
- Receipt photos with on-device text recognition, exportable per year as ZIP
- Year-end checklist and reminder
- Printable values for the official form "Anlage EÜR" (line and field numbers for 2025 and 2026)
  and a transfer sheet for the income tax return; submission itself happens in ELSTER
- Company details and invoice settings

## Technology

- Kotlin and AndroidX
- Material 3 components
- Room database with explicit schema migrations
- Kotlin Coroutines and Flow
- Gradle 8.7 / JDK 17

## Data and migration safety

Business records are stored locally in the Room database `buchhaltung.db`.
Database schema changes must use a versioned Room migration. Destructive migration
fallback is intentionally disabled: if a migration is missing, the app must stop
rather than silently delete financial records.

The transaction model stores the gross amount separately from the explicitly
entered VAT amount. Existing transactions migrate with a VAT amount of zero;
historical VAT must not be guessed from the gross total. The only exception is the
category "Vorsteuer (gezahlt)", where the recorded amount already was the VAT itself.

Paid invoices create linked income transactions (net and collected VAT) on their
payment date. Invoices that were already paid before database version 6 are not
booked automatically, because they may have been entered by hand. They can be booked
from the invoice's long-press menu. Each invoice keeps the VAT mode it was created with.

## Important tax notice

Novus Ledger currently provides bookkeeping support and preliminary summaries.
Its VAT and income/expense reports are not an ELSTER submission and do not replace
a tax advisor or a review of the underlying receipts. Tax treatment depends on the
business, accounting method and individual transaction. Verify every value before
using it for tax filings.

## Build

Requirements: JDK 17 and Android SDK.

```bash
./gradlew assembleDebug
```

Release builds use the signing keystore and credentials supplied through the
GitHub Actions secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`
and `KEY_PASSWORD`.

## CI

GitHub Actions validates release APK and Android App Bundle builds on pushes to
`main` and pull requests targeting `main`.
