package com.trolleytrends.app.data

import java.time.LocalDate
import kotlin.math.roundToLong

/**
 * Average price paid for each product, worked out from the orders already read.
 * This is all that other apps (Yorke's Kitchen) can see, through PriceProvider:
 * product names and prices, no dates of orders, totals, shops or order numbers.
 */
object PriceList {
    data class Entry(
        val product: String,
        /** Average paid per item, in pence. */
        val averagePence: Long,
        /** How many times it's been bought. */
        val times: Int,
        val lastBought: LocalDate,
    )

    fun from(orders: List<Order>, today: LocalDate = LocalDate.now(), months: Long = 12): List<Entry> {
        val since = today.minusMonths(months)
        val groups = LinkedHashMap<String, MutableList<Pair<Line, LocalDate>>>()
        orders
            .filter { !it.excluded && it.status == "delivered" && !it.date.isBefore(since) }
            .forEach { order ->
                order.lines.forEach { line ->
                    if (line.paidPence > 0 && line.quantity > 0.0) {
                        groups.getOrPut(line.name.trim().lowercase()) { mutableListOf() }.add(line to order.date)
                    }
                }
            }
        return groups.values.map { bought ->
            val newest = bought.maxBy { it.second }
            Entry(
                product = newest.first.name.trim(),
                averagePence = bought.map { (line, _) -> line.paidPence / line.quantity }.average().roundToLong(),
                times = bought.size,
                lastBought = newest.second,
            )
        }.sortedBy { it.product.lowercase() }
    }
}
