# Architecture

## The pieces

**WebView sign-in.** Each supermarket opens in an in-app browser at the rules'
`signIn.startUrl`. The user signs in on the supermarket's own page; the app never
sees or stores the password. The WebView keeps the site's cookies, so next time
they're usually still signed in. Navigation is limited to `signIn.allowedHosts`.
Once the address starts with `signedInWhen.urlStartsWith`, reading can begin.

**Collector (`collector/collector.js`).** Injected at document start
(`WebViewCompat.addDocumentStartJavaScript`) so it can keep copies of the site's own
API responses. It follows the rules' `acquire` blocks:

- `capture`: let the site's own page load its data and keep the response whose
  address matches `capture`. Used for Sainsbury's, whose order API needs a token
  that only the site's own code adds. Order details are opened by in-page
  navigation (`navigate: "spa"`), which is fast and keeps the session.
- `fetch`: request the page directly with the user's cookies, optionally keeping
  only the visible text of one element (`textOf`). Used for Tesco receipts.

It posts each raw page to the app through `TrolleyBridge.post()` and never parses
anything.

**Rules engine (`rules-engine/`).** Pure Java 17, no dependencies. Given a shop's
rules and a raw page it returns `OrderRef`s (from the order list) or an `Order` with
`Item`s (from a detail page), plus a list of `problems` from the sanity checks.
Money is in whole pence.

**App (next step).** Kotlin + Jetpack Compose. Room database on the phone. A
foreground "reading orders" screen with progress, because a first read can take a
few minutes. Later runs only fetch orders it hasn't seen.

## One read, step by step

1. App downloads `rules/index.json` and any changed rules files (cached; falls back
   to the copy bundled in the app). Shops with `enabled: false` are hidden: that's
   the kill switch.
2. User picks a shop and signs in.
3. App asks the collector for the order list pages → engine → list of order ids.
4. App drops ids it already has, then asks the collector for the rest, one at a
   time with a short pause, showing "Reading order 12 of 43".
5. Each detail page goes through the engine. Good orders are saved. An order with
   problems is kept aside and counted for the failure report.
6. Charts update from the local database.

## Why rules files and not code

Google Play doesn't allow apps to download executable code outside the store.
Rules files are data: addresses, patterns and field names. That lets a fix reach
users within hours instead of waiting for a store release, and lets each fix be
checked against fixtures before it ships.

## Versioning

- `rulesVersion` goes up with every change to a shop's rules.
- `minEngineVersion` says which engine features a rules file needs. If a new rules
  feature is added to the engine, bump `Engine.VERSION`, and old app versions will
  keep using their last compatible rules until they update.
