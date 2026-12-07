# Trolley Trends

**[Install on Android →](INSTALL.md)**

See what your online food shopping is really doing: how much you spend each month,
which prices have gone up on the things *you* buy, your staples, and your best
bargains, across the supermarkets you use.

An Android app. You sign in to your supermarket inside the app, it reads your order
history, and everything stays on your phone.

## How it works

```
 ┌──────────────── your phone ─────────────────────────────────────────────┐
 │                                                                          │
 │  WebView (supermarket site, you're signed in)                            │
 │     └─ collector.js ── follows rules "acquire" ──► raw pages             │
 │                                                    │                     │
 │  rules engine (Java) ── follows rules "extract" ◄──┘                     │
 │     └─► orders + items ──► local database ──► charts                     │
 │                                                                          │
 └──────────────────────────────────────▲───────────────────────────────────┘
                                        │ downloads rules/*.json on launch
                                 this repo (public)
```

- **No AI at runtime and no server.** Reading orders is plain code; the only network
  traffic is the supermarket's own site and downloading the latest rules.
- **Rules, not code, per supermarket.** Each shop has a JSON rules file saying where
  its order data is and how to read it. When a site changes, only the rules file
  changes, and the app picks it up next launch without a Play Store update.
- **Breakage is detected automatically.** Every order is sanity-checked (items found,
  items add up to the total). Failures become anonymous reports, and a scheduled
  job proposes a rules fix as a pull request. See [docs/maintenance.md](docs/maintenance.md).

## What's here

| Path | What it is |
|---|---|
| `rules/` | One rules file per supermarket, `index.json` (what the app downloads), `schema.json` |
| `rules-engine/` | The Java engine that applies rules to raw pages. No dependencies. |
| `collector/collector.js` | Runs in the app's WebView to fetch raw pages |
| `fixtures/` | Made-up example pages for every shop, with expected output |
| `tools/test.sh` | Checks every rules file against its fixtures |
| `docs/` | [Architecture](docs/architecture.md), [rules format](docs/rules-spec.md), [maintenance](docs/maintenance.md), [privacy](docs/privacy.md) |

## Supermarkets

| Shop | Status |
|---|---|
| Sainsbury's | Rules v2 |
| Tesco | Rules v2 |
| Asda, Morrisons, Waitrose, Iceland, Ocado (including M&S food), Co-op, Amazon groceries | Planned |
| Aldi, Lidl | No online grocery orders to read; scan the paper receipt |

## Running the checks

Needs JDK 17+. Nothing to download.

```bash
tools/test.sh                  # everything
tools/test.sh --shop tesco     # one shop
gradle :rules-engine:checkRules
```

## Status

The Android app (`app/`, Kotlin + Jetpack Compose) reads Sainsbury's and Tesco,
scans till receipts with on-device text recognition, and works out spending,
personal inflation, staples and bargains. GitHub Actions builds the APK on every
push; merging a bump of `version.txt` to `main` publishes a release, which the app
offers as an update.
Next: failure reports and the scheduled fix-up job.
