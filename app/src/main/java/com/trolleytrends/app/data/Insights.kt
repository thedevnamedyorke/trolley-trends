package com.trolleytrends.app.data

import java.time.LocalDate
import kotlin.math.roundToLong

/** Sorts products into aisles by keywords. Plain rules, easy to extend; no AI. */
object Categories {
    val order = listOf(
        "Fruit & veg", "Meat & fish", "Dairy & eggs", "Bakery", "Frozen", "Cupboard",
        "Snacks & treats", "Drinks", "Household", "Health & beauty", "Pets", "Other",
    )

    private val rules: List<Pair<String, Regex>> = listOf(
        "Pets" to "dog|cat food|kitten|puppy|pet |pedigree|whiskas|felix|dreamies|bonio",
        "Household" to "bleach|washing up|laundry|detergent|fabric|toilet roll|kitchen roll|bin bag|cleaner|cleaning|spray|sponge|foil|cling|batter(y|ies)|stamps|bags? for life|dishwasher|surface|flash|fairy",
        "Health & beauty" to "shampoo|conditioner|toothpaste|toothbrush|deodorant|shower gel|soap|serum|moisturis|nivea|sun ?cream|spf|paracetamol|ibuprofen|plaster|razor|tampon|sanitary|vitamin",
        "Drinks" to "cola|coke|pepsi|lemonade|juice|squash|water\\b|tonic|tango|fanta|sprite|beer|lager|cider|wine|prosecco|gin\\b|vodka|whisky|rum\\b|coffee|tea bags|\\btea\\b|smoothie|energy drink",
        "Snacks & treats" to "crisps|chocolate|biscuit|sweets|popcorn|nuts\\b|cake|cookies|haribo|cadbury|walkers|pringles|wotsits|quavers|hula hoops|doritos|ice cream|dessert|selection box|treat|rice cakes|cereal bar|flapjack|mini log|bones",
        "Frozen" to "frozen|ice\\b|yorkshire pudding|chips\\b|fries|petits pois|garden peas",
        "Dairy & eggs" to "milk|cheese|cheddar|halloumi|mozzarella|brie|yogurt|yoghurt|kvarg|skyr|butter|cream\\b|creme fraiche|eggs?\\b|philadelphia|babybel|custard",
        "Meat & fish" to "chicken|beef|pork|lamb|gammon|bacon|ham\\b|sausage|mince|steak|turkey|salmon|cod\\b|haddock|tuna|prawn|fish|chorizo|pepperoni|salami|burger|fishcake|duck",
        "Bakery" to "bread|loaf|roll|bagel|baguette|wrap|tortilla|crumpet|muffin|croissant|pitta|naan|pizza dough|teacake|brioche",
        "Fruit & veg" to "apple|banana|orange|easy peeler|satsuma|clementine|lemon|lime|grape|berr(y|ies)|strawberr|raspberr|blueberr|blackberr|melon|pineapple|mango|kiwi|pear|plum|peach|nectarine|fig|pomegranate|persimmon|avocado|tomato|cucumber|lettuce|salad|spinach|rocket|broccoli|cauliflower|cabbage|kale|carrot|parsnip|potato|sweet potato|onion|garlic|pepper|courgette|aubergine|mushroom|celery|asparagus|bean|pea\\b|sugar ?snap|mange tout|corn|beetroot|squash|leek|sprout|pak choi|herb|coriander|basil|parsley|mint|ginger|chilli|radish",
        "Cupboard" to "pasta|rice|noodle|flour|sugar|oil|vinegar|sauce|stock|gravy|beans|chickpea|lentil|soup|cereal|muesli|granola|oats|porridge|jam|conserve|honey|peanut butter|spread|chutney|ketchup|mayo|mustard|spice|tinned|baking|couscous|quinoa|tortilla chips|crackers|crackerbread|grape nuts",
    ).map { (c, p) -> c to Regex(p, RegexOption.IGNORE_CASE) }

    fun of(name: String): String = rules.firstOrNull { (_, re) -> re.containsMatchIn(name) }?.first ?: "Other"
}

data class CategorySpend(val name: String, val pence: Long, val share: Double, val change: Double?)

data class Shrink(val name: String, val oldSize: String, val newSize: String, val oldPrice: Double, val newPrice: Double, val since: LocalDate) {
    /** How much more you now pay per gram or millilitre. */
    val perUnitRise get() = (newPrice / sizeOf(newSize)!!) / (oldPrice / sizeOf(oldSize)!!) * 100 - 100

    companion object {
        private val multi = Regex("(\\d+)\\s?x\\s?(\\d+(?:\\.\\d+)?)\\s?(g|kg|ml|l|cl)\\b", RegexOption.IGNORE_CASE)
        private val single = Regex("(\\d+(?:\\.\\d+)?)\\s?(g|kg|ml|l|cl)\\b", RegexOption.IGNORE_CASE)

        /** "6x25g" → 150.0, "1.5L" → 1500.0, "400g" → 400.0. */
        fun sizeOf(text: String): Double? {
            fun unit(v: Double, u: String) = when (u.lowercase()) { "kg", "l" -> v * 1000; "cl" -> v * 10; else -> v }
            multi.find(text)?.let { return it.groupValues[1].toDouble() * unit(it.groupValues[2].toDouble(), it.groupValues[3]) }
            single.find(text)?.let { return unit(it.groupValues[1].toDouble(), it.groupValues[2]) }
            return null
        }

        fun sizeText(name: String) = multi.find(name)?.value ?: single.find(name)?.value

        /** The product name with its size taken out, so "Crisps 6x25g" and "Crisps 6x22g" match. */
        fun base(name: String) = name.replace(multi, " ").replace(single, " ").replace(Regex("\\s+"), " ").trim().lowercase()

        /**
         * Finds products that came back smaller. Same name apart from the size, the newer size
         * smaller than the older one, and the price per gram or millilitre up.
         */
        fun find(orders: List<Order>): List<Shrink> {
            val lines = orders.flatMap { o -> o.lines.filter { it.quantity > 0 }.map { o.date to it } }
            return lines.filter { sizeOf(it.second.name) != null }.groupBy { base(it.second.name) }.mapNotNull { (_, v) ->
                val bySize = v.groupBy { sizeOf(it.second.name)!! }
                if (bySize.size < 2) return@mapNotNull null
                // Compare the size first bought longest ago with the size bought most recently.
                val oldest = bySize.minByOrNull { (_, l) -> l.minOf { it.first } }!!
                val newest = bySize.maxByOrNull { (_, l) -> l.maxOf { it.first } }!!
                if (newest.key >= oldest.key) return@mapNotNull null
                if (newest.value.minOf { it.first } <= oldest.value.minOf { it.first }) return@mapNotNull null
                fun price(l: Line) = (l.paidPence + (l.savedPence ?: 0)) / 100.0 / l.quantity
                val oldPrice = oldest.value.map { price(it.second) }.sorted().let { it[it.size / 2] }
                val newPrice = newest.value.map { price(it.second) }.sorted().let { it[it.size / 2] }
                val s = Shrink(
                    newest.value.first().second.name.replace(single, "").replace(multi, "").replace(Regex("\\s+"), " ").trim(),
                    sizeText(oldest.value.first().second.name)!!, sizeText(newest.value.first().second.name)!!,
                    oldPrice, newPrice, newest.value.minOf { it.first },
                )
                if (s.perUnitRise > 2) s else null
            }.sortedByDescending { it.perUnitRise }
        }
    }
}

object Spend {
    /** Spend per category over the window, and how the last six months compare with the six before. */
    fun byCategory(orders: List<Order>, from: LocalDate, to: LocalDate, split: LocalDate): List<CategorySpend> {
        val lines = orders.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }.flatMap { o -> o.lines.map { o.date to it } }
        val total = lines.sumOf { it.second.paidPence }.coerceAtLeast(1)
        return lines.groupBy { Categories.of(it.second.name) }.map { (c, v) ->
            val recent = v.filter { !it.first.isBefore(split) }.sumOf { it.second.paidPence }
            val before = v.filter { it.first.isBefore(split) }.sumOf { it.second.paidPence }
            CategorySpend(c, v.sumOf { it.second.paidPence }, v.sumOf { it.second.paidPence } * 1.0 / total, if (before > 500) (recent.toDouble() / before - 1) * 100 else null)
        }.sortedByDescending { it.pence }
    }

    fun inMonth(orders: List<Order>, today: LocalDate): Long =
        orders.filter { it.date.year == today.year && it.date.month == today.month && it.status != "booked" }.sumOf { it.totalPence }

    fun bookedThisMonth(orders: List<Order>, today: LocalDate): Long =
        orders.filter { it.date.year == today.year && it.date.month == today.month && it.status == "booked" && !it.date.isBefore(today) }.sumOf { it.totalPence }

    fun round(p: Double) = p.roundToLong()
}

/** A month when something is usually much cheaper than normal, like veg in December. */
data class SeasonalLow(val name: String, val month: java.time.Month, val lowPrice: Double, val usualPrice: Double, val years: Int) {
    val pctBelow get() = (1 - lowPrice / usualPrice) * 100
}

/** The same staple bought at two shops, and which is usually cheaper. */
data class CheaperAt(val name: String, val cheaper: String, val cheaperPrice: Double, val dearer: String, val dearerPrice: Double, val perUnit: String) {
    val pct get() = (1 - cheaperPrice / dearerPrice) * 100
}

/** A regular item that's later than usual. */
data class Overdue(val name: String, val everyDays: Int, val daysSince: Int)

data class YearReview(
    val year: Int, val spendPence: Long, val shops: Int, val items: Int, val savedPence: Long,
    val topItems: List<Pair<String, Int>>, val topCategory: String?, val biggest: Order?, val bestBargain: Bargain?,
    val busiestMonth: java.time.Month?,
)

object MoreInsights {
    private fun shelf(l: Line) = (l.paidPence + (l.savedPence ?: 0)) / 100.0 / l.quantity
    private fun median(v: List<Double>) = v.sorted().let { if (it.isEmpty()) 0.0 else if (it.size % 2 == 1) it[it.size / 2] else (it[it.size / 2 - 1] + it[it.size / 2]) / 2 }

    fun seasonal(done: List<Order>): List<SeasonalLow> {
        val lines = done.flatMap { o -> o.lines.filter { it.quantity > 0 }.map { o.date to it } }
        return lines.groupBy { it.second.name }.filter { it.value.size >= 6 }.flatMap { (name, v) ->
            val usual = median(v.map { shelf(it.second) })
            v.groupBy { it.first.month }.mapNotNull { (m, inMonth) ->
                val low = median(inMonth.map { shelf(it.second) })
                val otherMonths = v.filter { it.first.month != m }
                if (otherMonths.size < 3 || low > usual * 0.7) null
                else SeasonalLow(name, m, low, median(otherMonths.map { shelf(it.second) }), inMonth.map { it.first.year }.distinct().size)
            }
        }.sortedByDescending { it.pctBelow }.take(6)
    }

    fun cheaperAt(done: List<Order>): List<CheaperAt> {
        data class P(val shop: String, val perUnit: Double, val sized: Boolean)
        val lines = done.flatMap { o -> o.lines.filter { it.quantity > 0 && it.paidPence > 0 }.map { o.shop to it } }
        return lines.groupBy { Trends.staple(it.second.name) }.filter { it.key.isNotBlank() }.mapNotNull { (name, v) ->
            val shops = v.map { it.first }.distinct()
            if (shops.size < 2) return@mapNotNull null
            val prices = v.map { (shop, l) ->
                val size = Shrink.sizeOf(l.name)
                val each = shelf(l)
                if (size != null) P(shop, each / size * 100, true) else P(shop, each, false)
            }
            // Only compare like with like: all priced per 100g/ml, or all per item.
            val sized = prices.all { it.sized }
            if (!sized && prices.any { it.sized }) return@mapNotNull null
            val byShop = prices.groupBy { it.shop }.filter { it.value.size >= 2 }.mapValues { (_, p) -> median(p.map { it.perUnit }) }
            if (byShop.size < 2) return@mapNotNull null
            val lo = byShop.minByOrNull { it.value }!!; val hi = byShop.maxByOrNull { it.value }!!
            if (hi.value <= lo.value * 1.05) null
            else CheaperAt(name, lo.key, lo.value, hi.key, hi.value, if (sized) "per 100g" else "each")
        }.sortedByDescending { it.pct }.take(8)
    }

    fun overdue(done: List<Order>, today: LocalDate): List<Overdue> {
        val online = done.sortedBy { it.date }
        return online.flatMap { o -> o.lines.map { Trends.staple(it.name) to o.date } }.filter { it.first.isNotBlank() }
            .groupBy({ it.first }, { it.second }).mapNotNull { (name, dates) ->
                val d = dates.distinct().sorted()
                if (d.size < 5) return@mapNotNull null
                val gaps = d.zipWithNext { a, b -> java.time.temporal.ChronoUnit.DAYS.between(a, b).toInt() }
                val every = gaps.sorted()[gaps.size / 2]
                val since = java.time.temporal.ChronoUnit.DAYS.between(d.last(), today).toInt()
                if (every in 3..35 && since > every * 1.5 && since < every * 4) Overdue(name, every, since) else null
            }.sortedByDescending { it.daysSince.toDouble() / it.everyDays }.take(5)
    }

    fun year(done: List<Order>, year: Int, bargains: List<Bargain>): YearReview? {
        val inYear = done.filter { it.date.year == year }
        if (inYear.isEmpty()) return null
        val items = inYear.flatMap { it.lines }
        val top = inYear.flatMap { o -> o.lines.map { Trends.staple(it.name) }.filter { it.isNotBlank() }.distinct() }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(5).map { it.key to it.value }
        val cat = items.groupBy { Categories.of(it.name) }.filterKeys { it != "Other" }.maxByOrNull { (_, l) -> l.sumOf { it.paidPence } }?.key
        return YearReview(
            year, inYear.sumOf { it.totalPence }, inYear.size, items.size, inYear.sumOf { it.savedPence ?: 0 },
            top, cat, inYear.maxByOrNull { it.totalPence }, bargains.filter { it.date.year == year }.maxByOrNull { it.savedPence },
            inYear.groupBy { it.date.month }.maxByOrNull { (_, l) -> l.sumOf { it.totalPence } }?.key,
        )
    }
}
