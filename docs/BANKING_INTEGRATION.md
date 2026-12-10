# Novus Ledger – Bank synchronization design

Status: architecture proposal for version 1.3.0. **No live bank connection is enabled by this document or by the Android version bump.** A production connection requires a contracted Open-Banking provider, provider credentials, a server deployment, privacy/legal review and end-to-end testing.

## Commercial and cost requirements

The product is sold as a one-time paid Android app. Normal bookkeeping remains permanently free after purchase. Bank synchronization is the only optional paid subscription.

**Zero-upfront-cost requirement:** Do not activate production bank access, sign a minimum-fee contract or make provider calls that incur charges until a viable customer-funded model is contractually confirmed. Prefer per-active-customer/per-account usage pricing with no monthly minimum. A provider's free sandbox or restricted personal-use tier is not permission for commercial multi-customer use.

Before choosing a provider, obtain written confirmation of:
- minimum monthly invoice / platform fee (must be zero for initial launch, or explicitly accepted only after sufficient revenue);
- per-user, per-account, connection, refresh and transaction fees;
- any required AIS/PSD2 regulatory licence and who provides it;
- commercial resale/embedded-service rights for a paid end-user subscription;
- supported banks, account types, countries, consent duration and refresh limits;
- cancellation, termination, data deletion and transition terms.

No provider contract or paid production activation is authorized by this document.

## Product behaviour and bank selection

Novus Ledger must not hard-code one bank or restrict the bank picker to a short, manually maintained list. The user must be able to choose their bank freely.

1. The user can enter or scan an IBAN. Normalize it by removing spaces and validate its country-specific length and checksum (MOD-97).
2. Detect the IBAN country. For German IBANs, extract the eight-digit bank sort code (Bankleitzahl) from IBAN positions 5–12.
3. Resolve the bank name and BIC using a maintained bank-directory dataset/API. Do not attempt to calculate a BIC from the IBAN. A bank may have multiple BICs, and mappings can change; show the resolved result and let the user correct or select it.
4. Also provide a searchable, freely selectable bank directory as a fallback when IBAN recognition is incomplete or the user wants to choose manually. Do not make a provider's supported-bank list the only bank directory.
5. After the user selects a bank, check whether the configured Open-Banking provider currently supports that institution and the requested account type/country. Clearly distinguish:
   - bank identified in the directory;
   - bank technically supported by the connected provider;
   - connection currently available / temporarily unavailable.
6. If the bank is not supported by the configured provider, explain this honestly and offer manual transaction import/reconciliation where available. Never show a false successful connection.
7. Only then start the provider's hosted bank-authentication/consent flow (Custom Tab or provider-approved flow). Novus Ledger must never collect online-banking credentials, PINs, TANs or security answers.
8. The provider redirects to a Novus Ledger backend callback. The backend validates the OAuth/consent state and stores provider tokens encrypted server-side.
9. The backend fetches account transactions on the provider's permitted schedule and exposes only normalized transactions to the authenticated app user.
10. The app matches transactions against open invoices and shows the match reason and confidence.
11. Only a high-confidence, unambiguous match may be auto-assigned. Ambiguous, partial, split, cash, reversed or duplicate payments require user review.
12. Users can disconnect the bank, revoke consent, request a sync and delete imported banking data.

## Bank directory requirements

- Use an authoritative, maintained bank directory for IBAN/BIC resolution; record its source, version and last update.
- Support country-specific IBAN structures rather than assuming every IBAN contains a German BLZ.
- Support multiple BICs/branches where the directory provides them.
- Keep bank-directory recognition independent from Open-Banking provider coverage. The user can search/select a bank even if the current provider cannot connect to it.
- Never infer provider support merely because an IBAN is valid or a BIC was found.
- Handle mergers, renamed institutions, closed branches and stale directory entries gracefully.
- Do not silently overwrite a user's manual bank selection with a later directory refresh.

## Security and privacy boundaries

- Never call the Open-Banking provider directly with a client secret from Android.
- Never store bank credentials or provider refresh/access tokens in Room, SharedPreferences, logs, analytics or crash reports.
- Keep provider secrets and token encryption keys in server-side secret storage/KMS.
- Bind every bank connection and imported transaction to the authenticated Novus Ledger account; enforce ownership on every backend request.
- Use TLS, short-lived app sessions, CSRF/state protection, PKCE where supported, webhook signature verification, replay protection and idempotency keys.
- Minimize data: fetch only the accounts and transaction fields required for reconciliation.
- Persist consent scope, grant time, expiry/renewal state and provider connection status. Explain that bank consent may need periodic renewal.
- Provide disconnect/revoke and data deletion flows. Disconnecting must stop polling and invalidate provider tokens.
- Do not initiate transfers in this feature. This is account-information (AIS) only.
- Do not claim real-time detection. Update frequency depends on the bank, provider, consent and contracted plan.

## Matching rules

Normalize amount to integer cents and currency to ISO 4217. Keep original provider data separately from the normalized record for audit and troubleshooting, with strict retention limits.

Candidate scoring should consider:
- exact amount and currency (strong signal);
- invoice reference / structured remittance information (very strong signal);
- normalized invoice number in remittance text;
- payer/payee name and IBAN where legally available and relevant;
- transaction booking/value date relative to invoice issue and due dates.

Rules:
- An exact invoice reference plus exact amount can be eligible for automatic assignment if it identifies exactly one open invoice.
- Exact amount alone is not sufficient for automatic assignment.
- A transaction must never be assigned to more than one invoice.
- Duplicate provider transaction IDs must be idempotently ignored.
- Partial payments must update a paid amount / outstanding balance; they must not mark the invoice fully paid until the remaining balance is zero.
- Overpayments, grouped payments, fees, refunds, chargebacks, reversals, cash deposits and ambiguous matches go to a review queue.
- Never silently overwrite a manually corrected payment assignment.
- Keep an immutable reconciliation audit trail: transaction ID, invoice ID, amount allocated, decision, confidence/reason, timestamp and whether the user confirmed it.
- Reconcile against invoice outstanding amount, not only original gross total.
- Use decimal-safe money handling (integer minor units or BigDecimal), never floating-point equality.

## Suggested technical architecture

Android:
- BankConnectionRepository calls only the Novus Ledger backend.
- Bank selection/search and IBAN/BIC resolution use a bank-directory abstraction, not provider-specific UI.
- BankConnection UI state: disconnected, identifying-bank, checking-availability, connecting, connected, consent-expiring, unsupported-bank, error.
- BankTransaction local cache contains normalized minimal fields and provider transaction ID.
- PaymentMatch stores proposed/confirmed invoice allocation.
- WorkManager schedules a backend sync request only; it does not hold provider credentials.
- A review screen lets users approve, reject or manually link suggestions.

Backend (required; the current repository is an Android-only app):
- authenticated API for bank-directory search/resolution, starting a connection, listing connections, requesting sync, listing transactions/matches and disconnecting;
- provider adapter interface so a second provider can be added without rewriting invoice logic;
- provider callback/webhook endpoints with state/signature validation;
- encrypted token vault and per-user tenant isolation;
- scheduled sync and webhook processing, idempotent imports and audit logging;
- no public endpoint may expose provider tokens or raw authentication material.

Provider integration:
- Evaluate providers against institution coverage for the user's selected bank, account types, countries, update frequency, commercial terms, hosting/data residency, support, consent lifecycle and production onboarding.
- finAPI may be evaluated as one candidate, but it must not be assumed or presented as a prerequisite or exclusive provider. The user has no finAPI business contract.
- Keep provider-specific DTOs behind an adapter; never let provider-specific fields leak into invoice domain logic.
- Do not promise universal connectivity: a freely selectable bank directory is a product requirement, while actual account access remains subject to provider coverage and the bank's supported interfaces.

## Acceptance criteria before calling the feature production-ready

- IBAN validation tests for valid/invalid checksums and country-specific formats.
- German IBAN BLZ extraction tests, including leading zeroes.
- Bank/BIC resolution tests for multiple BICs, unknown banks and stale directory data.
- User can search/select a bank even when it is not in the provider's supported-institution list.
- UI clearly distinguishes identified bank from connectable bank.
- Successful connection and consent renewal in provider sandbox and production for each claimed supported institution.
- No bank credentials or provider tokens on the Android device.
- Correct transaction ownership isolation across two test users.
- Duplicate sync/webhook delivery creates no duplicate transactions or allocations.
- Exact-reference matches, amount-only ambiguous matches, partial payments, overpayments, refunds, reversals and currency mismatches have automated tests.
- A manually rejected match is not automatically re-applied.
- Disconnect revokes access and stops scheduled sync.
- Provider outage, rate limit, expired consent and bank maintenance are shown clearly without corrupting invoice state.
- Privacy notice, data retention/deletion policy and provider agreement are reviewed before release.

## Explicit non-goals for the first release

- Initiating payments or transfers from Novus Ledger.
- Reading bank login credentials.
- Treating every exact-amount transfer as proof of payment.
- Claiming instant notifications when the provider/bank only supports periodic updates.
- Automatically changing an invoice to paid when the match is ambiguous or only partially covers the balance.
