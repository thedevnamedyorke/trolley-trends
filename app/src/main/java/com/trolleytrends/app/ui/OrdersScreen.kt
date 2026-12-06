package com.trolleytrends.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trolleytrends.app.data.Order
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val rowDate = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)
private val monthHead = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)

/** Every order and receipt: leave any of them out of the trends, or delete a scanned receipt. */
@Composable
fun OrdersScreen(m: AppModel) {
    var open by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    val byMonth = m.orders.sortedByDescending { it.date }.groupBy { YearMonth.from(it.date) }
    val left = m.orders.count { it.excluded }

    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ m.back() }) { Icon(Glyphs.Back, "Back", tint = P.ink) }
            Text("Orders and receipts", style = Heading, color = P.ink)
        }
        Text(
            "Tap one to leave it out of your trends, like a one-off party shop. Scanned receipts can be deleted." +
                if (left > 0) " $left left out." else "",
            style = Small, color = P.muted, modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
        )
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp)) {
            byMonth.forEach { (month, list) ->
                item(key = "h$month") {
                    Text(month.format(monthHead), fontWeight = FontWeight.Bold, color = P.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                }
                items(list, key = { it.key }) { o ->
                    OrderRow(
                        o, open == o.key,
                        onTap = { open = if (open == o.key) null else o.key; confirmDelete = null },
                        onExclude = { m.setExcluded(o.key, !o.excluded) },
                        confirming = confirmDelete == o.key,
                        onDelete = {
                            if (confirmDelete == o.key) { m.deleteOrder(o.key); confirmDelete = null; open = null }
                            else confirmDelete = o.key
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun OrderRow(o: Order, expanded: Boolean, onTap: () -> Unit, onExclude: () -> Unit, confirming: Boolean, onDelete: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(if (expanded) P.card else P.bg)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onTap).padding(horizontal = 10.dp, vertical = 10.dp).alpha(if (o.excluded) .5f else 1f),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ShopDot(o.shop)
            Column(Modifier.weight(1f)) {
                Text(o.date.format(rowDate) + " · " + o.shop, fontWeight = FontWeight.SemiBold, color = P.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(
                        if (o.channel == "instore") "Scanned receipt" else if (o.status == "booked") "Booked" else "Delivered",
                        "${o.lines.size} items",
                        if (o.excluded) "left out" else null,
                    ).joinToString(" · "),
                    style = Small, color = if (o.excluded) P.bad else P.muted,
                )
            }
            Text(money(o.totalPence, true), fontWeight = FontWeight.Bold, color = P.ink)
        }
        if (expanded) Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
            o.lines.take(8).forEach { l ->
                Row(Modifier.padding(vertical = 2.dp)) {
                    Text(l.name, Modifier.weight(1f), style = Small, color = P.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(money(l.paidPence, true), style = Small, color = P.ink)
                }
            }
            if (o.lines.size > 8) Text("and ${o.lines.size - 8} more", style = Small, color = P.muted)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(if (o.excluded) "Include in my trends" else "Leave out of my trends", Modifier.weight(1f), onClick = onExclude)
                if (o.channel == "instore") PrimaryButton(if (confirming) "Tap again to delete" else "Delete receipt", Modifier.weight(1f), onClick = onDelete)
            }
        }
    }
}
