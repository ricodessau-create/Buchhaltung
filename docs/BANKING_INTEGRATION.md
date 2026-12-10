# Novus Ledger – Bank synchronization design

Status: architecture proposal for version 1.3.0. **No live bank connection is enabled by this document or by the Android version bump.** A production connection requires a contracted Open-Banking provider, provider credentials, a server deployment, privacy/legal review and end-to-end testing.

## Product behaviour

Novus Ledger should offer an optional feature named **Bankkonto verbinden** / **Automatischer Zahlungsabgleich**.

1. The user starts the connection from Novus Ledger.
2. The app opens the provider's hosted bank-authentication/consent flow (Custom Tab or provider-approved flow). Novus Ledger must never collect online-banking credentials, PINs, TANs or security answers.
3. The provider redirects to a Novus Ledger backend callback. The backend validates the OAuth/consent state and stores provider tokens encrypted server-side.
4. The backend fetches account transactions on the provider's permitted schedule and exposes only normalized transactions to the authenticated app user.
5. The app matches transactions against open invoices and shows the match reason and confidence.
6. Only a high-confidence, unambiguous match may be auto-assigned. Ambiguous, partial, split, cash, reversed or duplicate payments require user review.
7. Users can disconnect the bank, revoke consent, request a sync and delete imported banking data.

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
- BankConnection UI state: disconnected, connecting, connected, consent-expiring, error.
- BankTransaction local cache contains normalized minimal fields and provider transaction ID.
- PaymentMatch stores proposed/confirmed invoice allocation.
- WorkManager schedules a backend sync request only; it does not hold provider credentials.
- A review screen lets users approve, reject or manually link suggestions.

Backend (required; the current repository is an Android-only app):
- authenticated API for starting a connection, listing connections, requesting sync, listing transactions/matches and disconnecting;
- provider adapter interface so a second provider can be added without rewriting invoice logic;
- provider callback/webhook endpoints with state/signature validation;
- encrypted token vault and per-user tenant isolation;
- scheduled sync and webhook processing, idempotent imports and audit logging;
- no public endpoint may expose provider tokens or raw authentication material.

Provider integration:
- Evaluate finAPI Access as an initial German-market candidate, especially B2X for business accounts. Confirm account coverage, update frequency, commercial terms, hosting/data residency, support, consent lifecycle and production onboarding directly with the provider before committing.
- finAPI documents account and transaction retrieval, Web Form integration and background updates/webhooks. Its public pricing currently lists Access B2X base pricing and add-ons; separate PSD2 licensing costs can apply depending on the business/legal model. Therefore provider costs must be validated before promising this feature as included in a consumer subscription.
- Keep provider-specific DTOs behind an adapter; never let provider-specific fields leak into invoice domain logic.

## Acceptance criteria before calling the feature production-ready

- Successful connection and consent renewal in provider sandbox and production.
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