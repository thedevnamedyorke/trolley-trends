# Rules format

One JSON file per supermarket in `rules/`, validated by `rules/schema.json`.
`tesco.json` and `sainsburys.json` are complete examples.

```jsonc
{
  "shop": "tesco",              // id, lower case; the file name and fixtures folder use it
  "name": "Tesco",
  "rulesVersion": 1,            // bump on every change, and in index.json
  "minEngineVersion": 1,
  "signIn":      { "startUrl", "signedInWhen": { "urlStartsWith" }, "allowedHosts": [] },
  "orderList":   { "acquire": {…}, "extract": {…} },
  "orderDetail": { "acquire": {…}, "extract": {…} },
  "checks":      { "minItems": 1, "itemsVsTotal": { "tolerancePence": 1000 } }
}
```

## acquire (run by the collector in the WebView)

| Key | Meaning |
|---|---|
| `strategy` | `capture` (keep the site's own API response) or `fetch` (request the page) |
| `open` | Page to open before capturing the order list |
| `capture` | Regex for the API address to keep. `{orderId}` is filled in (escaped). |
| `nextPage` | `{ "click": "css selector with {page}", "maxPages": n }` for paged lists |
| `navigate` | `spa` opens detail pages by in-page navigation to `path` |
| `path` / `url` | Address for a detail page; `{orderId}` is filled in |
| `as` | `html` keeps the page source, `text` keeps visible text |
| `textOf` | CSS selector whose visible text is kept when `as` is `text` |
| `waitMs`, `pauseMs` | How long to wait for a response, and pause between orders |
| `concurrency` | Orders read at once (up to 6), for `fetch` and `replay` |
| `replay` | `{ "url", "headersFrom" }`: repeat the site's own API request for each order with the headers it used (e.g. its sign-in token), instead of opening each page. Falls back to opening pages if it fails. |

## extract (run by the engine)

Three formats.

### `json`

```json
"extract": {
  "format": "json",
  "order": { "total": { "path": "total", "type": "money" } },
  "items": { "records": "order_items", "fields": { "name": "product.name", … } }
}
```

`records` and `path` are dotted paths (`product.totalAdjustment.value`, `items.0`).
A bare string is shorthand for `{ "path": … }`.

### `html-regex` (order lists only)

```json
"extract": { "format": "html-regex", "pattern": "/orders/([0-9-]+)/receipt", "group": 1 }
```

Every match is an order id; duplicates are dropped.

### `text-lines`

For pages read as visible text. Blank lines are dropped. Order fields are regexes
over the whole text. Items are found by an **anchor** line (for Tesco, a price like
`£3.15`), and each field is read from a line at a fixed `offset` from the anchor:

```json
"items": {
  "between": { "start": ["Order number:"], "end": ["Payment summary"] },
  "anchor": { "regex": "^£[\\d.,]+$" },
  "fields": {
    "name":     { "offset": -1 },
    "paid":     { "offset": 0, "regex": "^£([\\d.,]+)$" },
    "quantity": { "offset": 1, "regex": "^Quantity: ([\\d.]+)" },
    "promo":    { "offset": 2, "regex": "…", "optional": true, "notBeforeAnchor": true }
  },
  "skipIf": [ { "offset": 2, "equals": ["Item refunded"] } ]
}
```

- A field with `regex` must match unless `optional`; otherwise the line isn't an item.
- `notBeforeAnchor` stops an optional field from grabbing the next item's name.
- `skipIf` drops the item when a nearby line equals one of the values or matches `regex`.

## Field options

| Key | Meaning |
|---|---|
| `type` | `string` (default), `number`, `money` (→ pence; accepts `£1,234.50`, `79p`, `1.5`), `date` |
| `map`, `mapDefault` | Translate values, e.g. `{"previous": "delivered"}` |
| `negate` | Flip the sign (savings are often negative) |
| `default` | Used when the value is missing, in the field's own terms (`0` means £0) |
| `const` | Always this value |
| `group` | Regex group to use (default 1) |
| `pattern` | Date pattern for dates that aren't ISO, e.g. `d MMMM` |
| `weekdayGroup` | Regex group holding a weekday name; used to pick the year for dates shown without one |
| `zone` | Time zone for timestamps (default `Europe/London`) |

Normalised values: `status` should be `delivered`, `booked` or `other`.

## checks

Run on every order. Any problem means the rules may be out of date.

- `minItems`: fewer items than this is a problem (default 1).
- `itemsVsTotal.tolerancePence`: items should add up to the total within this
  much (delivery, bag charges and vouchers sit in between).
- An order with no id, date or total is always a problem.

## Adding a supermarket

1. Sign in to the shop in a desktop browser and find where order history comes from:
   an API response (look at network requests) or the page text.
2. Write `rules/<shop>.json`, add it to `rules/index.json` with `enabled: false`.
3. Add fixtures under `fixtures/<shop>/` with **invented** values copying the real
   structure (see `fixtures/README.md`), including at least one "layout changed" case.
4. `tools/test.sh --update --shop <shop>`, check the expected output by hand, then
   `tools/test.sh`.
5. Test in the app, then set `enabled: true`.
