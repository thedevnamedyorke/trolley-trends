package com.trolleytrends.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun TrolleyApp() {
    TrolleyTheme {
        val m: AppModel = viewModel()
        val s = m.screen
        // Each time the app comes to the front, check for an update (at most hourly).
        androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_START) { m.checkOnline(); m.autoRefresh() }
        // Orders load from storage just after start; check again once they're in.
        androidx.compose.runtime.LaunchedEffect(m.orders.isNotEmpty(), m.rules.shops.size) { m.autoRefresh() }
        BackHandler(enabled = s !is Screen.Main || s.tab != 0) {
            if (!m.back()) m.home(0)
        }
        Box(Modifier.fillMaxSize().background(P.bg)) {
            when (s) {
                is Screen.Onboarding -> OnboardingScreen(m)
                is Screen.Main -> MainShell(m, s.tab)
                is Screen.Pick -> PickScreen(m)
                is Screen.Connect -> ConnectScreen(m, s.shopId)
                is Screen.Scan -> ScanScreen(m)
                is Screen.About -> SettingsScreen(m)
                is Screen.Orders -> OrdersScreen(m)
                is Screen.Review -> ReviewScreen(m)
            }
        }
    }
}

@Composable
private fun MainShell(m: AppModel, tab: Int) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(14.dp)).background(P.beet))
            Text("  Trolley Trends", fontWeight = FontWeight.Bold, fontSize = 19.sp, color = P.ink, modifier = Modifier.weight(1f))
            if (m.sample) Text(
                "Sample", color = P.beet, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(end = 8.dp).clip(RoundedCornerShape(99.dp)).background(P.beet.copy(alpha = .12f)).padding(horizontal = 10.dp, vertical = 3.dp),
            )
            SyncIcon(m)
            Text(
                "Settings", color = P.muted, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(99.dp)).clickable { m.go(Screen.About) }.padding(horizontal = 10.dp, vertical = 7.dp),
            )
            Row(
                Modifier.clip(RoundedCornerShape(99.dp)).background(P.card).clickable { m.go(Screen.Scan) }.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Glyphs.Scan, null, tint = P.ink, modifier = Modifier.size(18.dp))
                Text(" Scan", color = P.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
        // The quiet refresh's page lives here, out of sight, so it keeps running normally.
        m.quietWebView?.let { wv ->
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { (wv.parent as? android.view.ViewGroup)?.removeView(wv); wv },
                modifier = Modifier.size(1.dp).alpha(0f),
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> HomeScreen(m)
                1 -> PricesScreen(m)
                2 -> TrolleyScreen(m)
                else -> ShopsScreen(m)
            }
        }
        Row(Modifier.fillMaxWidth().background(P.bg).navigationBarsPadding()) {
            listOf("Home" to Glyphs.Home, "Prices" to Glyphs.Trend, "Trolley" to Glyphs.Trolley, "Shops" to Glyphs.Shop).forEachIndexed { i, (label, icon) ->
                val on = i == tab
                Column(
                    Modifier.weight(1f).clickable { m.home(i) }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Box(Modifier.clip(RoundedCornerShape(99.dp)).background(if (on) P.beet.copy(alpha = .14f) else Color.Transparent).padding(horizontal = 18.dp, vertical = 3.dp)) {
                        Icon(icon, label, tint = if (on) P.beet else P.muted)
                    }
                    Text(label, fontSize = 12.sp, color = if (on) P.beet else P.muted, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

/**
 * The little sync icon in the top bar. It spins while orders are updating in the background,
 * shows a tick for a moment when that's done, and gets a red dot when something needs you
 * (signed out, or a refresh failed). Tap it for the details.
 */
@Composable
private fun SyncIcon(m: AppModel) {
    if (!m.canRefresh() && m.refreshing == null && m.problems.isEmpty()) return
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val problem = m.problems.firstOrNull()
    val busy = m.refreshing != null
    val spin by androidx.compose.animation.core.rememberInfiniteTransition(label = "sync").animateFloat(
        initialValue = 0f, targetValue = -360f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1200, easing = androidx.compose.animation.core.LinearEasing)),
        label = "spin",
    )
    Box(
        Modifier.padding(end = 2.dp).size(40.dp).clip(RoundedCornerShape(99.dp)).clickable { open = true },
        contentAlignment = Alignment.Center,
    ) {
        when {
            busy -> Icon(Glyphs.Sync, "Updating orders", tint = P.beet, modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = spin })
            m.justRefreshed -> Icon(Glyphs.Check, "Orders up to date", tint = P.good, modifier = Modifier.size(20.dp))
            else -> Icon(Glyphs.Sync, if (problem != null) "Orders need attention" else "Orders", tint = if (problem != null) P.ink else P.muted, modifier = Modifier.size(20.dp))
        }
        if (problem != null && !busy) {
            Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp).size(9.dp).clip(RoundedCornerShape(99.dp)).background(P.bad))
        }
    }
    if (!open) return
    val close = { open = false }
    val r = m.refreshing
    val (title, body) = when {
        r != null -> "Updating ${r.shop} orders" to
            ((if (r.total > 0) "${r.done} of ${r.total} done. " else "") + "This happens in the background; carry on using the app.")
        problem != null -> "Couldn't update your ${problem.shop} orders" to
            (problem.message + if (problem.signedOut) " Sign in again to bring them up to date." else "")
        else -> "Orders up to date" to lastUpdatedText(m.lastRefreshed())
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = close,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(body) },
        confirmButton = {
            when {
                r != null -> androidx.compose.material3.TextButton(onClick = close) { Text("OK", color = P.beet) }
                problem != null -> androidx.compose.material3.TextButton(onClick = { close(); m.dismissProblem(problem); m.go(Screen.Connect(problem.shopId)) }) {
                    Text(if (problem.signedOut) "Sign in" else "Try now", color = P.beet, fontWeight = FontWeight.Bold)
                }
                else -> androidx.compose.material3.TextButton(onClick = { close(); m.refreshNow() }) { Text("Update now", color = P.beet, fontWeight = FontWeight.Bold) }
            }
        },
        dismissButton = {
            when {
                r != null -> {}
                problem != null -> androidx.compose.material3.TextButton(onClick = { close(); m.dismissProblem(problem) }) { Text("Not now", color = P.muted) }
                else -> androidx.compose.material3.TextButton(onClick = close) { Text("Close", color = P.muted) }
            }
        },
    )
}

private fun lastUpdatedText(at: Long): String {
    if (at <= 0) return "Your orders update by themselves when you open the app."
    val mins = (System.currentTimeMillis() - at) / 60_000
    val ago = when {
        mins < 2 -> "just now"
        mins < 60 -> "$mins minutes ago"
        mins < 120 -> "an hour ago"
        mins < 48 * 60 -> "${mins / 60} hours ago"
        else -> "${mins / (24 * 60)} days ago"
    }
    return "Last updated $ago. They update by themselves when you open the app."
}
