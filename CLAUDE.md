# Trolley Trends: notes for Claude

Android app that reads a user's supermarket order history on their phone. See
README.md and docs/ for the design.

## Ground rules

- **This repo is public. Never commit real order data, real pages, names, addresses,
  postcodes, card digits, order numbers or loyalty numbers.** Fixtures copy the real
  *structure* with invented values.
- Rules files are data, not code: no JavaScript or expressions in them. The app must
  never download executable code (Google Play policy).
- The engine in `rules-engine/` stays dependency-free Java 17.
- Money is in whole pence everywhere.

## Fixing a supermarket's rules

1. Reproduce: add the new layout as a fixture (`fixtures/<shop>/<case>/`) with
   invented values and run `tools/test.sh --shop <shop>`; it should fail or report
   problems.
2. Change `rules/<shop>.json` only as much as needed. Prefer rules changes over
   engine changes. If the engine must learn something new, bump `Engine.VERSION`
   and set `minEngineVersion` in the rules that use it.
3. Bump `rulesVersion` in the rules file **and** in `rules/index.json`.
4. `tools/test.sh --update --shop <shop>` for the new case only, read the expected
   output line by line, then `tools/test.sh`: all cases must pass.
5. Open a pull request; never push rules changes straight to `main`. Say what
   changed on the site and how the rules changed.

## Releasing the app

The version is in `version.txt`. To release, bump it in the pull request (`0.1.1` → `0.1.2`);
when Lewis merges to `main`, the Android workflow builds the signed APK and publishes release
`v<version>`, which installed apps then offer as an update. Never push straight to `main`.

Lewis has agreed (6 December 2026) that Claude merges its own pull requests once every
check has passed, without waiting for him. Don't merge with a failing or pending check.

## Commands

- `tools/test.sh`: compile the engine with javac and check every fixture (no downloads)
- `gradle :rules-engine:checkRules`: same through Gradle
- `node --check collector/collector.js`
