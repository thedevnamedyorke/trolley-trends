package com.trolleytrends.app.data

import java.time.LocalDate
import kotlin.math.roundToLong

/**
 * A made-up shopper, so people can explore the app before connecting a supermarket.
 * Everything here is invented and labelled as sample data on screen.
 */
object SampleData {
    private data class P(val name: String, val price: Double, val drift: Double, val chance: Double, val qty: Int = 1)

    private val catalogue = listOf(
        P("Semi-skimmed milk 4 pints", 1.65, -0.05, 0.92),
        P("Bananas x5", 0.92, -0.04, 0.85),
        P("Wholemeal bread 800g", 1.35, 0.04, 0.75),
        P("Free range eggs x6", 1.95, 0.03, 0.7),
        P("Chicken breast fillets 640g", 4.60, 0.12, 0.62),
        P("Broccoli 375g", 0.79, -0.04, 0.55),
        P("Salted butter 250g", 1.99, 0.18, 0.45),
        P("Mature cheddar 400g", 3.60, 0.08, 0.38),
        P("Ground coffee 227g", 4.50, 0.16, 0.2),
        P("Olive oil 1L", 7.50, 0.09, 0.08),
        P("Cherry tomatoes 330g", 1.10, 0.05, 0.6),
        P("Greek style yogurt 500g", 1.50, 0.06, 0.5),
        P("Pasta 500g", 0.75, 0.0, 0.4, 2),
        P("Cucumber", 0.79, 0.12, 0.6),
        P("Blueberries 150g", 1.95, 0.02, 0.45),
        P("Washing up liquid 450ml", 1.10, 0.03, 0.12),
        P("Smoked salmon 200g", 6.00, 0.04, 0.08),
        P("Porridge oats 1kg", 1.15, 0.05, 0.3),
        P("Orange juice 1L", 1.85, 0.10, 0.35),
        P("Peppers x3", 1.60, 0.02, 0.5),
    )

    fun orders(shop: String, today: LocalDate = LocalDate.now()): List<Order> {
        var seed = 42L
        fun rnd(): Double { seed = seed * 16807 % 2147483647; return seed / 2147483647.0 }
        val first = today.minusMonths(15)
        val out = mutableListOf<Order>()
        var d = first
        var n = 0
        while (d.isBefore(today.plusDays(10))) {
            val years = java.time.temporal.ChronoUnit.DAYS.between(first, d) / 365.0
            val lines = catalogue.filter { rnd() < it.chance }.map { p ->
                val shelf = p.price * (1 + p.drift * years)
                val q = p.qty + if (rnd() < 0.15) 1 else 0
                val onOffer = rnd() < 0.18
                val save = if (onOffer) (shelf * q * (0.2 + rnd() * 0.3)) else 0.0
                Line(p.name, q.toDouble(), ((shelf * q - save) * 100).roundToLong(), (save * 100).roundToLong(), if (onOffer) "Offer price" else null)
            }
            val bigWeek = d.monthValue == 12 && d.dayOfMonth in 15..23
            val extra = if (bigWeek) listOf(Line("Christmas extras", 1.0, 8500, 1200, "Offer price")) else emptyList()
            val all = lines + extra
            val total = all.sumOf { it.paidPence } + 150
            val booked = d.isAfter(today)
            out += Order(shop, "SAMPLE-${1000 + n}", d, if (booked) "booked" else "delivered", "online", total, all.sumOf { it.savedPence ?: 0 }, all)
            n++
            d = d.plusDays(if (rnd() < 0.7) 7 else 14)
        }
        return out
    }
}
