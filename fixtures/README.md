# Fixtures

Saved examples of what each supermarket's pages look like, used to test the rules
without signing in anywhere.

**Everything here is made up.** The layout copies the real pages, but every order
number, product, price, name and address is invented. Never commit a real page:
this repo is public. When a real page is needed to fix a rule, copy its *structure*
into a new fixture with invented values.

Each case is a folder:

- `case.json`: what to run: `kind` (`orderList` or `orderDetail`), the `input`
  file, the `fetchedAt` date, and an optional `ref` (what the order list said).
- the input file: raw JSON, HTML or page text, as the collector would hand it over.
- `expected.json`: what the engine should produce, including any `problems`.

Run `tools/test.sh` to check every case. `tools/test.sh --update` rewrites the
expected files from the current output; read the diff before committing.
