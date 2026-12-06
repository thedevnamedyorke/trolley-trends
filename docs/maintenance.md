# Keeping the rules working

Supermarkets change their sites. The plan is to notice within a day and ship a
rules fix within hours, without a Play Store release.

## 1. Detect: failure reports from the app (to build)

When an order fails the rules' checks, or a whole read finds nothing, the app sends
an anonymous report, only if the user has opted in:

```json
{ "shop": "tesco", "rulesVersion": 1, "appVersion": "1.0.0", "stage": "orderDetail",
  "problems": ["found 0 items, expected at least 1"], "count": 7, "day": "2026-12-06" }
```

No order ids, items, prices, names or addresses. Reports go to a small endpoint
(for example a Netlify function writing to a store) that the scheduled job can read.

## 2. Example: a debug copy (to build)

To fix rules, the new layout is needed. The app offers "Send a debug copy" on a
failed read. It strips anything personal before sending: names, addresses,
postcodes, card digits, order numbers and loyalty numbers are replaced with
placeholders, and the user sees the redacted copy before it's sent. As a fallback,
the maintainer (signed in on their own computer) can look at their own account.

## 3. Fix: the scheduled job

A Claude scheduled task runs daily:

1. Read the failure reports. If no shop's failure rate has jumped, stop. A quiet
   run is short and cheap.
2. For a failing shop, take the newest debug copy and compare it with the shop's
   fixtures and rules.
3. Update `rules/<shop>.json`, bump `rulesVersion` (in the file and in
   `rules/index.json`), and add the debug copy as a new fixture with any remaining
   personal values replaced by invented ones.
4. Run `tools/test.sh`. Every existing fixture must still pass.
5. Open a pull request explaining what changed on the site and in the rules.

The maintainer reviews and merges. Merging to `main` publishes the rules: the app
downloads `rules/index.json` from this repo.

## 4. Kill switch

If a shop's rules can't be fixed quickly, or a supermarket asks, set `enabled: false`
for it in `rules/index.json`. The app hides that shop on next launch and keeps the
orders already read.
