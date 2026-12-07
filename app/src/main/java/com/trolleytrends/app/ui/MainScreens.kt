package com.trolleytrends.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trolleytrends.app.data.PriceMove
import com.trolleytrends.app.data.Trends
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.UK)
private val monthFmt = DateTimeFormatter.ofPattern("MMM yyyy", Locale.UK)

@Composable
private fun Page(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

@Composable
fun SampleBanner(m: AppModel) {
    if (!m.sample) return
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(P.lemon.copy(alpha = .35f)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("You're looking at sample data for a made-up shopper.", style = Small, color = P.ink, modifier = Modifier.weight(1f))
        Text("Exit", fontWeight = FontWeight.Bold, color = P.beet, modifier = Modifier.clickable { m.useSample(false) }.padding(8.dp))
    }
}

// ------------------------------------------------------------------ home

@Composable
fun HomeScreen(m: AppModel) {
    val t = m.trends
    if (t.isEmpty && !m.sample) { EmptyHome(m); return }
    Page {
        SampleBanner(m)
        UpdateBanner(m)
        Hero(t)
        if (!m.sample) BudgetCard(m)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile("Your inflation", t.shelfInflation?.let { pct(it) } ?: "—", "UK food: " + (m.rules.uk?.let { pct(it.percent) } ?: "—"), P.bad, Modifier.weight(1f)) { m.go(Screen.Main(1)) }
            Tile("Saved with offers", if (t.savingsKnown) money(t.savedPence) else "—", "last 12 months", P.good, Modifier.weight(1f)) { m.go(Screen.Main(2)) }
            Tile("Average shop", t.avgRecentPence?.let { money(it) } ?: "—", t.avgBeforePence?.let { "was " + money(it) } ?: "last 3 months", P.ink, Modifier.weight(1f), null)
        }
        OverdueCard(t)
        ReviewCard(m)
        CategoriesCard(t)
        if (t.booked.isNotEmpty()) {
            Column {
                SectionTitle("Coming up")
                Panel(padding = 14.dp) {
                    t.booked.forEachIndexed { i, o ->
                        if (i > 0) Divider()
                        ListRow {
                            ShopDot(o.shop)
                            TwoLines(o.date.format(dayFmt), o.shop, Modifier.weight(1f))
                            Text(money(o.totalPence, true), fontWeight = FontWeight.Bold, color = P.ink)
                        }
                    }
                }
            }
        }
        t.biggest?.let { b ->
            Column {
                SectionTitle("Biggest shop")
                Receipt {
                    ReceiptLine(b.shop + if (b.channel == "instore") " · in store" else " · delivery", b.date.format(dayFmt))
                    ReceiptLine("${b.lines.size} lines", "")
                    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(P.muted.copy(alpha = .5f)))
                    ReceiptLine("Total", money(b.totalPence, true), bold = true)
                }
            }
        }
        if (!m.sample) GhostButton("All orders and receipts", Modifier.fillMaxWidth()) { m.go(Screen.Orders) }
    }
}

@Composable
fun UpdateBanner(m: AppModel) {
    val v = m.update ?: return
    val st = m.updateState
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(P.beet).clickable(enabled = st !is UpdateState.Downloading) {
        if (st is UpdateState.NeedsPermission) m.openInstallPermission() else m.installUpdate()
    }.padding(14.dp)) {
        Text(
            when (st) {
                is UpdateState.Downloading -> "Downloading version $v… ${st.percent}%"
                UpdateState.NeedsPermission -> "One-off step: allow Trolley Trends to install its updates. Tap to open the setting, switch it on, then come back and tap again."
                is UpdateState.Failed -> st.message
                UpdateState.Idle -> "Version $v is ready. Tap to update; your data is kept."
            },
            color = Color.White, fontWeight = FontWeight.SemiBold,
        )
        if (st is UpdateState.Downloading) Track(listOf(st.percent / 100f to Color.White), Modifier.padding(top = 8.dp), 6.dp)
    }
}

@Composable
private fun EmptyHome(m: AppModel) {
    Page {
        UpdateBanner(m)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(P.beet).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Let's see what your food shop is really doing", style = Display, color = Color.White)
            Text("Connect the supermarket you order from online. It takes a few minutes the first time, and everything stays on this phone.", color = P.onBeetMuted, style = Body)
            PrimaryButton("Connect a supermarket", Modifier.fillMaxWidth(), light = true) { m.go(Screen.Pick) }
            GhostButton("Explore with sample data", Modifier.fillMaxWidth(), onDark = true) { m.useSample(true) }
        }
        Panel {
            Text("Shopped in store?", style = Heading, color = P.ink)
            Text("Snap the till receipt and it joins your trends.", style = Small, color = P.muted, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            PrimaryButton("Scan a receipt", Modifier.fillMaxWidth()) { m.go(Screen.Scan) }
        }
    }
}

@Composable
private fun Hero(t: Trends) {
    var sel by remember { mutableIntStateOf(-1) }
    val max = (t.months.maxOfOrNull { it.total } ?: 1L).coerceAtLeast(1L)
    val colours = listOf(Color.White, P.lemon, Color(0xFFFFA7C4), Color(0xFF9EE6B8))
    val m = t.months.getOrNull(sel)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(P.beet).padding(18.dp),
    ) {
        Text(m?.month?.format(monthFmt) ?: "Last 12 months · ${t.windowStart.format(monthFmt)} to ${t.windowEnd.format(monthFmt)}", style = Small, color = P.onBeetMuted)
        Text(money(m?.total ?: t.spendPence), style = Big, color = Color.White, modifier = Modifier.padding(top = 4.dp))
        Text(
            if (m != null) t.shops.filter { (m.byShop[it] ?: 0) > 0 }.joinToString(" · ") { it + " " + money(m.byShop[it] ?: 0) }.ifEmpty { "No shops this month" }
            else "About ${money(t.perWeekPence)} a week over ${t.shopCount} shops",
            color = P.onBeetMuted, style = Body,
        )
        Row(Modifier.fillMaxWidth().height(118.dp).padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
            t.months.forEachIndexed { i, ms ->
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable { sel = if (sel == i) -1 else i },
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    val dim = sel >= 0 && sel != i
                    val shopsDrawn = t.shops.filter { (ms.byShop[it] ?: 0) > 0 }.reversed()
                    shopsDrawn.forEachIndexed { k, s ->
                        val v = ms.byShop[s] ?: 0
                        Box(
                            Modifier.fillMaxWidth().height((100f * v / max).dp)
                                .clip(if (k == 0) RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp) else RoundedCornerShape(0.dp))
                                .background(colours[t.shops.indexOf(s) % colours.size].copy(alpha = if (dim) .4f else .95f)),
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            t.months.forEachIndexed { i, ms ->
                Text(if (i % 2 == 0) ms.month.month.name.take(1) else "", Modifier.weight(1f), color = P.onBeetMuted, fontSize = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            t.shops.take(4).forEachIndexed { i, s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(colours[i % colours.size]))
                    Text(" $s", color = P.onBeetMuted, style = Small)
                }
            }
        }
    }
}

@Composable
private fun Tile(label: String, value: String, sub: String, colour: Color, modifier: Modifier, onClick: (() -> Unit)?) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(P.card).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(12.dp),
    ) {
        Text(label, fontSize = 12.sp, color = P.muted, lineHeight = 15.sp)
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colour, modifier = Modifier.padding(vertical = 2.dp), maxLines = 1)
        Text(sub, fontSize = 12.sp, color = P.muted, lineHeight = 15.sp)
    }
}

@Composable
fun Receipt(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(P.card).padding(16.dp), content = content)
}

@Composable
fun ReceiptLine(left: String, right: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(left, Modifier.weight(1f), color = P.ink, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontSize = if (bold) 17.sp else 14.sp)
        Text(right, color = P.ink, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontSize = if (bold) 17.sp else 14.sp)
    }
}

// ---------------------------------------------------------------- prices

@Composable
fun PricesScreen(m: AppModel) {
    val t = m.trends
    Page {
        SampleBanner(m)
        if (t.shelfInflation == null) {
            Text("Price rises", style = Display, color = P.ink)
            Text("Once you've bought the same things a few times over a couple of months, you'll see how their prices are moving here.", style = Body, color = P.muted)
            return@Page
        }
        Text("Your food costs ${pct(t.shelfInflation, false)} more", style = Display, color = P.ink)
        Text("Same products, comparing ${t.comparing}.", style = Body, color = P.muted)
        Panel {
            val uk = m.rules.uk
            val rows = listOfNotNull(
                Triple("Shelf price", t.shelfInflation, P.bad),
                t.paidInflation?.let { Triple("What you paid", it, P.beet) },
                uk?.let { Triple("UK food, ${it.month.substringBefore(' ')}", it.percent, P.muted) },
            )
            val max = rows.maxOf { abs(it.second) }.coerceAtLeast(0.1)
            rows.forEach { (label, v, c) ->
                Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.width(118.dp), style = Small, color = P.ink)
                    Track(listOf((abs(v) / max).toFloat() to c), Modifier.weight(1f), 12.dp)
                    Text(pct(v), Modifier.width(64.dp), fontWeight = FontWeight.Bold, color = P.ink, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
            Text(
                "${t.up} of the ${t.inflationItems} products you bought in both periods went up, ${t.flat} held and ${t.down} got cheaper." +
                    (if (t.oneOffCount > 0) " ${t.oneOffCount} one-off prices, like Christmas price wars, are left out so they don't skew this." else "") +
                    (uk?.let { " UK figure: ${it.source}." } ?: ""),
                style = Small, color = P.muted, modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (t.risers.isNotEmpty()) { SectionTitle("Biggest rises", "Shelf price before offers. Tap for detail."); Movers(t.risers) }
        if (t.fallers.isNotEmpty()) { SectionTitle("Got cheaper"); Movers(t.fallers) }
        PriceExtras(t)
        if (t.index.size >= 3) {
            SectionTitle("Month by month", "First month = 100. Dips are months full of offers.")
            Panel { IndexChart(t) }
        }
    }
}

@Composable
private fun Movers(list: List<PriceMove>) {
    val top = list.maxOf { abs(it.pct) }.coerceAtLeast(0.1)
    Panel(padding = 14.dp) {
        list.forEachIndexed { i, mv ->
            if (i > 0) Divider()
            var open by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 10.dp)) {
                Row {
                    Text(mv.name, Modifier.weight(1f), fontSize = 15.sp, color = P.ink, maxLines = if (open) 3 else 1, overflow = TextOverflow.Ellipsis)
                    Text(pct(mv.pct).replace(".0%", "%"), fontWeight = FontWeight.Bold, color = if (mv.pct > 0) P.bad else P.good)
                }
                Row {
                    Text("${pounds(mv.before)} → ${pounds(mv.after)}", Modifier.weight(1f), style = Small, color = P.muted)
                    if (open) Text("Bought ${mv.times} times", style = Small, color = P.muted)
                }
                Track(listOf((abs(mv.pct) / top).toFloat().coerceAtLeast(.04f) to if (mv.pct > 0) P.bad else P.good), Modifier.padding(top = 6.dp), 6.dp)
            }
        }
    }
}

@Composable
private fun IndexChart(t: Trends) {
    val line = P.line; val bad = P.bad; val beet = P.beet; val muted = P.muted
    val vals = t.index.flatMap { listOf(it.second.first, it.second.second) }
    val lo = minOf(96.0, vals.min() - 1); val hi = maxOf(104.0, vals.max() + 1)
    Canvas(Modifier.fillMaxWidth().height(180.dp)) {
        val w = size.width; val h = size.height
        fun x(i: Int) = if (t.index.size == 1) w / 2 else i * w / (t.index.size - 1)
        fun y(v: Double) = ((hi - v) / (hi - lo) * h).toFloat()
        drawLine(muted, Offset(0f, y(100.0)), Offset(w, y(100.0)), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
        var g = kotlin.math.ceil(lo / 2) * 2
        while (g <= hi) { drawLine(line, Offset(0f, y(g)), Offset(w, y(g)), 1f); g += 2 }
        listOf(bad to { p: Pair<Double, Double> -> p.first }, beet to { p: Pair<Double, Double> -> p.second }).forEach { (c, f) ->
            val path = Path()
            t.index.forEachIndexed { i, (_, p) -> if (i == 0) path.moveTo(x(i), y(f(p))) else path.lineTo(x(i), y(f(p))) }
            drawPath(path, c, style = Stroke(width = 6f))
        }
    }
    Row(Modifier.padding(top = 8.dp)) {
        Text(t.index.first().first.format(monthFmt), Modifier.weight(1f), style = Small, color = P.muted)
        Text(t.index.last().first.format(monthFmt), style = Small, color = P.muted)
    }
    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("● Shelf price", color = P.bad, style = Small)
        Text("● What you paid", color = P.beet, style = Small)
    }
}

// ---------------------------------------------------------------- trolley

@Composable
fun TrolleyScreen(m: AppModel) {
    val t = m.trends
    Page {
        SampleBanner(m)
        val top = t.staples.firstOrNull()
        Text(if (top != null) "${top.name} is in ${top.total} of your ${t.totalShops} shops" else "Your trolley", style = Display, color = P.ink)
        Text("Your staples, by how many shops they were in.", style = Body, color = P.muted)
        if (t.staples.isNotEmpty()) Panel(padding = 14.dp) {
            t.staples.forEachIndexed { i, s ->
                if (i > 0) Divider()
                Column(Modifier.padding(vertical = 10.dp)) {
                    Row {
                        Text(s.name, Modifier.weight(1f), color = P.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${s.total}", fontWeight = FontWeight.Bold, color = P.ink)
                        Text(" of ${t.totalShops}", style = Small, color = P.muted)
                    }
                    val colours = listOf(P.beet, P.leaf, P.lemon, P.muted)
                    Track(t.shops.mapIndexed { k, shop -> (s.byShop[shop] ?: 0).toFloat() / t.totalShops.coerceAtLeast(1) to colours[k % colours.size] }, Modifier.padding(top = 6.dp))
                }
            }
        }
        if (t.oneOffs.isNotEmpty()) {
            SectionTitle("Rare prices", "Way below what these usually cost you. Kept out of your inflation figure.")
            Panel(padding = 14.dp) {
                t.oneOffs.forEachIndexed { i, b ->
                    if (i > 0) Divider()
                    ListRow {
                        ShopDot(b.shop)
                        TwoLines(b.name, "${b.date.format(dayFmt)} · usually ${money(b.usualPence ?: 0, true)}", Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(money((b.paidPence / b.quantity).toLong(), true), fontWeight = FontWeight.Bold, color = P.good)
                            Text("${b.pctOff}% off", style = Small, color = P.muted)
                        }
                    }
                }
            }
        }
        if (t.bargains.isNotEmpty()) {
            SectionTitle("Best bargains", if (t.savingsKnown) "${money(t.savedPence)} saved in the last 12 months." else null)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(t.bargains) { b ->
                    Column(Modifier.width(250.dp).clip(RoundedCornerShape(16.dp)).background(P.card).padding(16.dp)) {
                        Text("${b.pctOff}% off", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = if (b == t.bargains.first()) P.beet else P.good)
                        Text(b.name, fontWeight = FontWeight.SemiBold, color = P.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 6.dp))
                        ReceiptLine("Paid" + if (b.quantity > 1) " for ${b.quantity.toInt()}" else "", money(b.paidPence, true))
                        ReceiptLine("Saved", money(b.savedPence, true))
                        Text("${b.shop} · ${b.date.format(dayFmt)}", style = Small, color = P.muted, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------- shops

@Composable
fun ShopsScreen(m: AppModel) {
    val connected = m.orders.filter { it.channel == "online" }.groupBy { it.shop }
    val inStore = m.orders.count { it.channel == "instore" }
    Page {
        Text("Your supermarkets", style = Display, color = P.ink)
        Text("Everything is read and kept on this phone.", style = Body, color = P.muted)
        if (connected.isNotEmpty()) Panel(padding = 14.dp) {
            connected.entries.forEachIndexed { i, (shop, list) ->
                if (i > 0) Divider()
                ListRow {
                    ShopDot(shop)
                    TwoLines(shop, "${list.size} orders · latest ${list.maxOf { it.date }.format(DateTimeFormatter.ofPattern("d MMM", Locale.UK))}", Modifier.weight(1f))
                    val rules = m.rules.shops.firstOrNull { it.name == shop }
                    if (rules != null) GhostButton("Refresh") { m.go(Screen.Connect(rules.id)) }
                }
            }
        }
        if (inStore > 0) Text("Plus $inStore scanned receipts.", style = Small, color = P.muted)
        SectionTitle("Add a supermarket")
        Panel(padding = 14.dp) {
            val add = m.rules.shops.filter { it.name !in connected.keys }
            add.forEachIndexed { i, s ->
                if (i > 0) Divider()
                ListRow { ShopDot(s.name); Text(s.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = P.ink); PrimaryButton("Connect") { m.go(Screen.Connect(s.id)) } }
            }
            m.rules.comingSoon.forEach { id ->
                Divider()
                val name = comingSoonName(id, m.rules.comingSoonNames)
                ListRow { ShopDot(name); Text(name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = P.ink); Text("Coming soon", style = Small, color = P.muted) }
            }
        }
        Panel {
            Text("Shopped in store?", style = Heading, color = P.ink)
            Text("Snap the till receipt and it joins your trends. Works for any supermarket.", style = Small, color = P.muted, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            PrimaryButton("Scan a receipt", Modifier.fillMaxWidth()) { m.go(Screen.Scan) }
        }
        if (m.orders.isNotEmpty()) GhostButton("All orders and receipts", Modifier.fillMaxWidth()) { m.go(Screen.Orders) }
        GhostButton(if (m.sample) "Exit sample data" else "Explore with sample data", Modifier.fillMaxWidth()) { m.useSample(!m.sample) }
        GhostButton("Settings, privacy and updates", Modifier.fillMaxWidth()) { m.go(Screen.About) }
        Spacer(Modifier.height(8.dp))
    }
}

fun comingSoonName(id: String, names: Map<String, String> = emptyMap()) = names[id] ?: when (id) {
    "asda" -> "Asda"; "morrisons" -> "Morrisons"; "waitrose" -> "Waitrose"; "iceland" -> "Iceland"; "ocado" -> "Ocado (including M&S food)"; "coop" -> "Co-op"; "amazon" -> "Amazon groceries"
    else -> id.replaceFirstChar { it.uppercase() }
}
