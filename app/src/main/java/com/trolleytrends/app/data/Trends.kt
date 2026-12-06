package com.trolleytrends.app.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToLong

data class MonthSpend(val month: YearMonth, val byShop: Map<String, Long>) {
    val total get() = byShop.values.sum()
}

data class PriceMove(val name: String, val before: Double, val after: Double, val times: Int) {
    val pct get() = (after / before - 1) * 100
}

data class Staple(val name: String, val byShop: Map<String, Int>) {
    val total get() = byShop.values.sum()
}

data class Bargain(val name: String, val shop: String, val date: LocalDate, val quantity: Double, val paidPence: Long, val savedPence: Long) {
    val pctOff get() = (savedPence * 100.0 / (paidPence + savedPence)).toInt()
}

data class Trends(
    val windowStart: YearMonth,
    val windowEnd: YearMonth, // inclusive
    val shops: List<String>,
    val months: List<MonthSpend>,
    val spendPence: Long,
    val shopCount: Int,
    val perWeekPence: Long,
    val avgRecentPence: Long?,
    val avgBeforePence: Long?,
    val savedPence: Long,
    val savingsKnown: Boolean,
    val biggest: Order?,
    val booked: List<Order>,
    val shelfInflation: Double?,
    val paidInflation: Double?,
    val inflationItems: Int,
    val up: Int,
    val flat: Int,
    val down: Int,
    val comparing: String?,
    val risers: List<PriceMove>,
    val fallers: List<PriceMove>,
    val index: List<Pair<YearMonth, Pair<Double, Double>>>,
    val staples: List<Staple>,
    val totalShops: Int,
    val bargains: List<Bargain>,
) {
    val isEmpty get() = shopCount == 0 && booked.isEmpty()

    companion object {
        /** Works out everything the screens show. Pure, so it's easy to test and fast to rerun. */
        fun from(everything: List<Order>, today: LocalDate = LocalDate.now()): Trends {
            val all = everything.filter { !it.excluded }
            val done = all.filter { it.status == "delivered" }
            val booked = all.filter { it.status == "booked" && !it.date.isBefore(today) }.sortedBy { it.date }
            val end = YearMonth.from(today).minusMonths(1)
            val start = end.minusMonths(11)
            val inWindow = done.filter { val m = YearMonth.from(it.date); !m.isBefore(start) && !m.isAfter(end) }
            val shops = all.groupingBy { it.shop }.eachCount().entries.sortedByDescending { it.value }.map { it.key }

            val months = (0..11).map { k ->
                val m = start.plusMonths(k.toLong())
                MonthSpend(m, shops.associateWith { s -> inWindow.filter { it.shop == s && YearMonth.from(it.date) == m }.sumOf { it.totalPence } })
            }
            val spend = inWindow.sumOf { it.totalPence }
            val split = end.minusMonths(2)
            val recent = inWindow.filter { !YearMonth.from(it.date).isBefore(split) }
            val before = inWindow.filter { YearMonth.from(it.date).isBefore(split) }
            fun avg(l: List<Order>) = if (l.isEmpty()) null else l.sumOf { it.totalPence } / l.size

            // ---- prices
            val priced = done.flatMap { o -> o.lines.filter { it.quantity > 0 && usable(it.name) }.map { o to it } }
            fun shelf(l: Line) = (l.paidPence + (l.savedPence ?: 0)) / 100.0 / l.quantity
            fun paid(l: Line) = l.paidPence / 100.0 / l.quantity

            // Same six months a year apart if there's enough history, else the oldest and newest thirds.
            val last = YearMonth.from(today)
            var aFrom = last.minusMonths(17); var aTo = last.minusMonths(12)
            var bFrom = last.minusMonths(5); var bTo = last
            var comparing: String? = "the same months a year apart"
            fun inRange(d: LocalDate, f: YearMonth, t: YearMonth) = YearMonth.from(d).let { !it.isBefore(f) && !it.isAfter(t) }
            var pairs = pairUp(priced, { inRange(it, aFrom, aTo) }, { inRange(it, bFrom, bTo) }, ::shelf, ::paid)
            if (pairs.size < 5 && done.isNotEmpty()) {
                val first = done.minOf { it.date }; val lastD = done.maxOf { it.date }
                val span = ChronoUnit.DAYS.between(first, lastD)
                if (span >= 60) {
                    val third = span / 3
                    val aEnd = first.plusDays(third); val bStart = lastD.minusDays(third)
                    pairs = pairUp(priced, { !it.isAfter(aEnd) }, { !it.isBefore(bStart) }, ::shelf, ::paid)
                    comparing = "your earliest orders and your latest"
                }
            }
            val shelfInf = weighted(pairs) { it.shelfB / it.shelfA }
            val paidInf = weighted(pairs) { it.paidB / it.paidA }
            val pct = pairs.map { (it.shelfB / it.shelfA - 1) * 100 }
            val moves = pairs.filter { it.times >= 3 }.map { PriceMove(it.name, it.shelfA, it.shelfB, it.times) }
            if (pairs.isEmpty()) comparing = null

            // ---- monthly index of repeat buys, first month = 100
            val repeat = priced.groupBy { it.second.name }.filter { (_, v) -> v.map { YearMonth.from(it.first.date) }.toSet().size >= 3 }
            val itemMean = repeat.mapValues { (_, v) -> v.map { ln(shelf(it.second)) }.average() }
            val paidMean = repeat.mapValues { (_, v) -> v.map { ln(paid(it.second)) }.average() }
            val byMonth = repeat.values.flatten().groupBy { YearMonth.from(it.first.date) }.toSortedMap()
            val raw = byMonth.map { (m, v) ->
                m to Pair(v.map { ln(shelf(it.second)) - itemMean[it.second.name]!! }.average(), v.map { ln(paid(it.second)) - paidMean[it.second.name]!! }.average())
            }
            val index = if (raw.size < 3) emptyList() else raw.map { (m, p) ->
                m to Pair(100 * exp(p.first - raw.first().second.first), 100 * exp(p.second - raw.first().second.second))
            }

            // ---- staples: distinct orders a product appears in, similar names grouped
            val staples = done.flatMap { o -> o.lines.map { staple(it.name) }.filter { it.isNotBlank() }.distinct().map { it to o.shop } }
                .groupBy { it.first }
                .map { (n, v) -> Staple(n, v.groupingBy { it.second }.eachCount()) }
                .sortedByDescending { it.total }.take(10)

            val bargains = done.flatMap { o -> o.lines.filter { (it.savedPence ?: 0) > 0 }.map { Bargain(it.name, o.shop, o.date, it.quantity, it.paidPence, it.savedPence!!) } }
                .sortedByDescending { it.savedPence }.take(6)

            return Trends(
                windowStart = start, windowEnd = end, shops = shops, months = months,
                spendPence = spend, shopCount = inWindow.size, perWeekPence = (spend / 52.0).roundToLong(),
                avgRecentPence = avg(recent), avgBeforePence = avg(before),
                savedPence = inWindow.sumOf { it.savedPence ?: 0 }, savingsKnown = inWindow.any { it.savedPence != null },
                biggest = done.maxByOrNull { it.totalPence }, booked = booked,
                shelfInflation = shelfInf, paidInflation = paidInf, inflationItems = pairs.size,
                up = pct.count { it > 1 }, flat = pct.count { abs(it) <= 1 }, down = pct.count { it < -1 },
                comparing = comparing,
                risers = moves.filter { it.pct > 0.5 }.sortedByDescending { it.pct }.take(8),
                fallers = moves.filter { it.pct < -0.5 }.sortedBy { it.pct }.take(5),
                index = index, staples = staples, totalShops = done.size, bargains = bargains,
            )
        }

        private data class Pairing(val name: String, val shelfA: Double, val shelfB: Double, val paidA: Double, val paidB: Double, val weight: Double, val times: Int)

        private fun pairUp(
            priced: List<Pair<Order, Line>>,
            a: (LocalDate) -> Boolean, b: (LocalDate) -> Boolean,
            shelf: (Line) -> Double, paid: (Line) -> Double,
        ): List<Pairing> = priced.groupBy { it.second.name }.mapNotNull { (name, v) ->
            val va = v.filter { a(it.first.date) }; val vb = v.filter { b(it.first.date) }
            if (va.isEmpty() || vb.isEmpty()) return@mapNotNull null
            fun mean(l: List<Pair<Order, Line>>, f: (Line) -> Double) = l.sumOf { f(it.second) * it.second.quantity } / l.sumOf { it.second.quantity }
            val sA = mean(va, shelf); val sB = mean(vb, shelf); val pA = mean(va, paid); val pB = mean(vb, paid)
            if (sA <= 0 || pA <= 0 || sB <= 0 || pB <= 0) return@mapNotNull null
            Pairing(name, sA, sB, pA, pB, (va + vb).sumOf { it.second.paidPence }.toDouble(), va.size + vb.size)
        }

        private fun weighted(p: List<Pairing>, ratio: (Pairing) -> Double): Double? {
            if (p.isEmpty()) return null
            val w = p.sumOf { it.weight }
            if (w <= 0) return null
            return (exp(p.sumOf { it.weight * ln(ratio(it)) } / w) - 1) * 100
        }

        /** Variable-weight items swing with the weight, not the price. */
        private fun usable(name: String) = !Regex("approx|loose|per kg", RegexOption.IGNORE_CASE).containsMatchIn(name)

        private val brandWords = Regex(
            "\\b(sainsbury'?s|tesco|finest|taste the difference|ttd|asda|extra special|morrisons|the best|waitrose|essential|m&s|iceland|by sainsbury'?s|stamford street co\\.?|nightingale farms|rosedene farms|hearty food co\\.?)\\b",
            RegexOption.IGNORE_CASE,
        )
        private val sizes = Regex("\\b(\\d+(\\.\\d+)?\\s?(g|kg|ml|l|ltr|cl|pk|pack)|x\\s?\\d+|\\d+\\s?x|minimum \\d+ pack|min x\\d+|\\(.*?\\))", RegexOption.IGNORE_CASE)

        /** "Sainsbury's Cocktail Beetroot, Taste the Difference 200g" → "Cocktail beetroot". */
        fun staple(name: String): String {
            var s = name.replace(brandWords, " ").replace(sizes, " ")
            s = s.replace(Regex("[^A-Za-z&' ]"), " ").replace(Regex("\\s+"), " ").trim().lowercase()
            s = s.removeSuffix(" each").removePrefix("british ").removePrefix("fresh ")
            return s.replaceFirstChar { it.uppercase() }
        }
    }
}
