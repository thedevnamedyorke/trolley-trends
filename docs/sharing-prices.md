# Sharing prices with other apps

Trolley Trends can share one thing with other apps on the phone: the **average price
you've paid for each product** over the last 12 months (`data/PriceList.kt`).
Yorke's Kitchen uses it to show roughly what a meal costs.

- It's read-only and only shows delivered orders that aren't left out of trends.
- No order numbers, dates of orders, totals, shops or account details are shared.
- An app has to declare `com.trolleytrends.permission.READ_PRICES` and Android asks
  you the first time ("Allow Yorke's Kitchen to read your Trolley Trends prices?").
  You can turn it off again in Android's app settings.

```
content://com.trolleytrends.prices/prices
columns: product (text), pence (average per item), times (times bought), last_bought (yyyy-MM-dd)
```

An app that wants to read it also needs, on Android 11 and later:

```xml
<queries><provider android:authorities="com.trolleytrends.prices" /></queries>
```
