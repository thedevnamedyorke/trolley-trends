# Privacy

The short version for the Play Store listing and the in-app notice:

- You sign in to your supermarket on the supermarket's own page, inside the app.
  Trolley Trends never sees or stores your password.
- Your orders are read on your phone and stored on your phone. They are not sent to
  us or anyone else.
- The app downloads the latest reading rules from GitHub. That request contains
  nothing about you.
- If you turn on error reports, the app sends a note when it can't read a
  supermarket's pages: which shop, which app version and what went wrong. No orders,
  items, prices, names or addresses.
- If you choose to send a debug copy of a page, you see it first, with personal
  details removed.
- Uninstalling the app deletes everything it stored.

## Notes for the build

- Room database in app-private storage; no backup of order data to cloud
  (`android:allowBackup` rules exclude it) unless the user exports it themselves.
- WebView cookies stay in the app; offer "Sign out of <shop>" to clear them.
- Never log raw pages, even in debug builds.
- Fixtures in this public repo are invented. Never commit a real page.
