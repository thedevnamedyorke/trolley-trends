package com.trolleytrends.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trolleytrends.app.data.Categories
import com.trolleytrends.app.data.Trends
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

// ------------------------------------------------------------------ budget

@Composable
fun BudgetCard(m: AppModel) {
    val t = m.trends
    val budget = m.budgetPence
    if (budget <= 0) {
        Text(
            "Set a monthly budget", color = P.beet, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
            modifier = Modifier.clip(RoundedCornerShape(99.dp)).clickable { m.go(Screen.About) }.padding(vertical = 4.dp),
        )
        return
    }
    val today = LocalDate.now()
    val spent = t.monthPence
    val withBooked = spent + t.monthBookedPence
    val frac = spent.toFloat() / budget
    val bookedFrac = t.monthBookedPence.toFloat() / budget
    val dayFrac = today.dayOfMonth.toFloat() / today.lengthOfMonth()
    val (msg, colour) = when {
        withBooked > budget -> "With what's booked you'd be ${money(withBooked - budget)} over" to P.bad
        frac > 0.9f -> "Nearly there: ${money(budget - spent)} left for the rest of the month" to P.bad
        frac > dayFrac + 0.1f -> "A little ahead of pace for ${today.month.getDisplayName(TextStyle.FULL, Locale.UK)}" to P.ink
        else -> "On track: ${money(budget - withBooked)} left after booked shops" to P.good
    }
    Panel(padding = 14.dp) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(today.month.getDisplayName(TextStyle.FULL, Locale.UK), Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = P.ink)
            Text(money(spent), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = P.ink)
            Text(" of ${money(budget)}", style = Small, color = P.muted)
        }
        Track(listOf(frac.coerceAtMost(1f) to (if (frac > 0.9f) P.bad else P.beet), bookedFrac.coerceAtMost((1 - frac).coerceAtLeast(0f)) to P.beet.copy(alpha = .35f)), Modifier.padding(vertical = 8.dp), 10.dp)
        Text(msg, style = Small, color = colour)
    }
}

// --------------------------------------------------------------- overdue

@Composable
fun OverdueCard(t: Trends) {
    if (t.overdue.isEmpty()) return
    Column {
        SectionTitle("Running low?", "Things you usually buy that are later than normal.")
        Panel(padding = 14.dp) {
            t.overdue.forEachIndexed { i, o ->
                if (i > 0) Divider()
                ListRow {
                    TwoLines(o.name, "Usually every ${o.everyDays} days", Modifier.weight(1f))
                    Text("${o.daysSince} days ago", style = Small, color = P.bad, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ------------------------------------------------------------ categories

@Composable
fun CategoriesCard(t: Trends) {
    val cats = t.categories.filter { it.pence > 0 }
    if (cats.isEmpty()) return
    val colours = listOf(P.beet, P.leaf, P.lemon, Color(0xFF3D7DD8), Color(0xFFE07A2F), Color(0xFF8C5BD6), P.muted)
    Column {
        SectionTitle("Where it goes", "Last 12 months by aisle, and the last 6 months against the 6 before.")
        Panel(padding = 14.dp) {
            Track(cats.take(7).mapIndexed { i, c -> c.share.toFloat() to colours[i % colours.size] }, Modifier.padding(bottom = 10.dp), 14.dp)
            cats.take(8).forEachIndexed { i, c ->
                Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(10.dp).height(10.dp).clip(RoundedCornerShape(3.dp)).background(if (i < 7) colours[i % colours.size] else P.line))
                    Text("  ${c.name}", Modifier.weight(1f), color = P.ink)
                    c.change?.let { ch ->
                        Text(
                            (if (ch > 0) "+" else "") + "${ch.toInt()}%", style = Small, fontWeight = FontWeight.SemiBold,
                            color = if (abs(ch) < 5) P.muted else if (ch > 0) P.bad else P.good, modifier = Modifier.padding(end = 10.dp),
                        )
                    }
                    Text(money(c.pence), fontWeight = FontWeight.SemiBold, color = P.ink)
                }
            }
        }
    }
}

// ------------------------------------------------------- prices extras

@Composable
fun PriceExtras(t: Trends) {
    if (t.shrinks.isNotEmpty()) {
        SectionTitle("Shrinkflation", "Same product, smaller pack. Change in price per gram or ml.")
        Panel(padding = 14.dp) {
            t.shrinks.take(6).forEachIndexed { i, s ->
                if (i > 0) Divider()
                ListRow {
                    TwoLines(s.name, "${s.oldSize} → ${s.newSize} · ${pounds(s.oldPrice)} → ${pounds(s.newPrice)}", Modifier.weight(1f))
                    Text("+${s.perUnitRise.toInt()}%", fontWeight = FontWeight.Bold, color = P.bad)
                }
            }
        }
    }
    if (t.seasonal.isNotEmpty()) {
        SectionTitle("Seasonal lows", "Months when these are much cheaper than usual. Worth stocking up.")
        Panel(padding = 14.dp) {
            t.seasonal.forEachIndexed { i, s ->
                if (i > 0) Divider()
                ListRow {
                    TwoLines(
                        s.name,
                        "${s.month.getDisplayName(TextStyle.FULL, Locale.UK)}: ${pounds(s.lowPrice)}, usually ${pounds(s.usualPrice)}" +
                            if (s.years >= 2) " · every year" else " · seen once so far",
                        Modifier.weight(1f),
                    )
                    Text("-${s.pctBelow.toInt()}%", fontWeight = FontWeight.Bold, color = P.good)
                }
            }
        }
    }
    if (t.cheaper.isNotEmpty()) {
        SectionTitle("Cheaper at the other shop", "Your staples, comparing what you've paid at each shop before offers.")
        Panel(padding = 14.dp) {
            t.cheaper.forEachIndexed { i, c ->
                if (i > 0) Divider()
                ListRow {
                    ShopDot(c.cheaper)
                    TwoLines(c.name, "${c.cheaper} ${pounds(c.cheaperPrice)} vs ${c.dearer} ${pounds(c.dearerPrice)} ${c.perUnit}", Modifier.weight(1f))
                    Text("${c.pct.toInt()}% less", style = Small, fontWeight = FontWeight.Bold, color = P.good)
                }
            }
        }
    }
}

// ----------------------------------------------------------- year review

@Composable
fun ReviewCard(m: AppModel) {
    val r = m.trends.review ?: return
    val jan = LocalDate.now().monthValue == 1
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(P.ink).clickable { m.go(Screen.Review) }.padding(18.dp),
    ) {
        Text(if (jan || LocalDate.now().monthValue == 12) "Your ${r.year} in food" else "Your ${r.year} so far", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = P.bg)
        Text("${money(r.spendPence)} across ${r.shops} shops. Tap for the full story.", style = Small, color = P.bg.copy(alpha = .75f), modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
fun ReviewScreen(m: AppModel) {
    val r = m.trends.review ?: run { m.back(); return }
    val t = m.trends
    data class Page(val kicker: String, val big: String, val body: String)
    val pages = buildList {
        add(Page("Your ${r.year} in food", money(r.spendPence), "across ${r.shops} shops and ${"%,d".format(r.items)} items" + (if (t.perWeekPence > 0) ", about ${money(t.perWeekPence)} a week." else ".")))
        r.topItems.firstOrNull()?.let { (n, c) ->
            add(Page("Your number one", n, "In $c of your shops. Then: " + r.topItems.drop(1).joinToString(", ") { it.first.lowercase() } + "."))
        }
        r.topCategory?.let { add(Page("Biggest aisle", it, "More of your money went here than anywhere else.")) }
        t.shelfInflation?.let { add(Page("Your food inflation", pct(it), "The things you buy again and again, like for like." + (m.rules.uk?.let { u -> " UK food: ${pct(u.percent)}." } ?: ""))) }
        if (r.savedPence > 0) add(Page("Saved with offers", money(r.savedPence), r.bestBargain?.let { "Best of all: ${it.name}, ${it.pctOff}% off." } ?: ""))
        r.biggest?.let { add(Page("Biggest shop", money(it.totalPence, true), "${it.shop}, ${it.date.dayOfMonth} ${it.date.month.getDisplayName(TextStyle.FULL, Locale.UK)}.")) }
        r.busiestMonth?.let { add(Page("Busiest month", it.getDisplayName(TextStyle.FULL, Locale.UK), "When the trolley was fullest.")) }
    }
    val pager = rememberPagerState { pages.size }
    Column(Modifier.fillMaxSize().background(P.beet).statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                pages.indices.forEach { k ->
                    Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = if (k <= pager.currentPage) 1f else .3f)))
                }
            }
            IconButton({ m.back() }) { Icon(Glyphs.Close, "Close", tint = Color.White) }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { i ->
            val p = pages[i]
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                Text(p.kicker, color = P.onBeetMuted, fontSize = 18.sp)
                Text(p.big, color = Color.White, fontSize = 52.sp, lineHeight = 56.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 10.dp), maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(p.body, color = P.onBeetMuted, style = Body)
            }
        }
        Text("Swipe for more", color = P.onBeetMuted, style = Small, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(8.dp))
    }
}

/** Shown in settings so people can see which aisle an item lands in. */
fun categoryOf(name: String) = Categories.of(name)
