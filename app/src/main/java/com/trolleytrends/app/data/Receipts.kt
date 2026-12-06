package com.trolleytrends.app.data

import kotlin.math.abs
import kotlin.math.roundToLong

/** A line of text found on a receipt photo, with where it sits. */
data class TextBit(val text: String, val left: Int, val top: Int, val bottom: Int)

/** One editable line on the "check your receipt" screen. */
data class ScannedLine(val raw: String, val name: String, val pence: Long, val savedPence: Long = 0, val doubtful: Boolean = false)

data class ScannedReceipt(val shop: String?, val lines: List<ScannedLine>, val totalPence: Long?)

/**
 * Turns text read from a till receipt into lines and a total. Plain rules, no AI:
 * text on the same row is joined, a price at the end of a row makes an item, minus
 * amounts are savings on the item above, and the total comes from a "total" or
 * "balance due" row.
 */
object ReceiptParser {
    private val price = Regex("(-?)\\s?£?\\s?(\\d{1,4})[.,](\\d{2})\\s*[A-Z*]{0,2}$")
    private val totalWords = Regex("\\b(TOTAL|BALANCE|AMOUNT DUE|TO PAY)\\b", RegexOption.IGNORE_CASE)
    private val skipWords = Regex(
        "\\b(SUBTOTAL|SUB-TOTAL|CARD|VISA|MASTERCARD|DEBIT|CREDIT|CHANGE|CASH|VAT|POINTS|CONTACTLESS|AUTH|TERMINAL|TEL|WWW|ITEMS?\\s*\\d*$|TOTAL SAVINGS|YOU SAVED|PROMOTIONS)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val shops = linkedMapOf(
        "Tesco" to Regex("TESCO", RegexOption.IGNORE_CASE),
        "Sainsbury's" to Regex("SAINSBURY", RegexOption.IGNORE_CASE),
        "Asda" to Regex("\\bASDA\\b", RegexOption.IGNORE_CASE),
        "Morrisons" to Regex("MORRISONS", RegexOption.IGNORE_CASE),
        "Waitrose" to Regex("WAITROSE", RegexOption.IGNORE_CASE),
        "Aldi" to Regex("\\bALDI\\b", RegexOption.IGNORE_CASE),
        "Lidl" to Regex("\\bLIDL\\b", RegexOption.IGNORE_CASE),
        "Iceland" to Regex("ICELAND", RegexOption.IGNORE_CASE),
        "Co-op" to Regex("CO-?OP", RegexOption.IGNORE_CASE),
        "M&S" to Regex("MARKS|M&S", RegexOption.IGNORE_CASE),
    )

    fun rows(bits: List<TextBit>): List<String> {
        val sorted = bits.sortedBy { (it.top + it.bottom) / 2 }
        val rows = mutableListOf<MutableList<TextBit>>()
        for (b in sorted) {
            val mid = (b.top + b.bottom) / 2
            val row = rows.lastOrNull()?.takeIf { r ->
                val h = r.maxOf { it.bottom - it.top }.coerceAtLeast(1)
                abs((r.first().top + r.first().bottom) / 2 - mid) < h * 0.6
            }
            if (row != null) row += b else rows += mutableListOf(b)
        }
        return rows.map { r -> r.sortedBy { it.left }.joinToString(" ") { it.text.trim() } }
    }

    fun parse(rows: List<String>): ScannedReceipt {
        val shop = shops.entries.firstOrNull { (_, re) -> rows.take(8).any { re.containsMatchIn(it) } }?.key
        val lines = mutableListOf<ScannedLine>()
        var total: Long? = null
        for (row in rows) {
            val m = price.find(row.trim()) ?: continue
            val pence = (m.groupValues[2].toLong() * 100 + m.groupValues[3].toLong()) * if (m.groupValues[1] == "-") -1 else 1
            val name = row.substring(0, m.range.first).trim().trimEnd('£', ' ')
            if (totalWords.containsMatchIn(name) && !Regex("SUB", RegexOption.IGNORE_CASE).containsMatchIn(name) && !Regex("SAV", RegexOption.IGNORE_CASE).containsMatchIn(name)) {
                total = maxOf(total ?: 0, abs(pence))
                continue
            }
            if (total != null) continue // anything after the total is payment details
            if (skipWords.containsMatchIn(name)) continue
            if (pence < 0) {
                // A saving on the line above it.
                val last = lines.removeLastOrNull() ?: continue
                lines += last.copy(pence = last.pence + pence, savedPence = last.savedPence - pence)
                continue
            }
            if (name.length < 2 || name.none { it.isLetter() }) continue
            val doubtful = Regex("[0-9][A-Za-z]|[A-Za-z][0-9]").containsMatchIn(name.replace(Regex("\\d+(G|KG|ML|L|PK|X)\\b", RegexOption.IGNORE_CASE), ""))
            lines += ScannedLine(raw = name, name = tidy(name), pence = pence, doubtful = doubtful)
        }
        return ScannedReceipt(shop, lines, total)
    }

    /** "TTD CKTL BEETROOT" → "Ttd cktl beetroot": readable, and the user can fix it. */
    private fun tidy(raw: String) = raw.lowercase().replace(Regex("\\s+"), " ").replaceFirstChar { it.uppercase() }

    fun penceFrom(text: String): Long? {
        val t = text.replace("£", "").trim()
        val v = t.toDoubleOrNull() ?: return null
        return (v * 100).roundToLong()
    }
}
