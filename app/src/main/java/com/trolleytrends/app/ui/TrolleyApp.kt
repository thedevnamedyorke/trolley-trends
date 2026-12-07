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
        m.refreshing?.let { r ->
            Row(
                Modifier.fillMaxWidth().background(P.card).padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.CircularProgressIndicator(Modifier.size(14.dp), color = P.beet, strokeWidth = 2.dp)
                Text(
                    "  Updating ${r.shop} orders" + if (r.total > 0) "… ${r.done} of ${r.total}" else "…",
                    style = Small, color = P.muted,
                )
            }
        }
        m.problems.firstOrNull()?.let { p ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp).clip(RoundedCornerShape(16.dp)).background(P.beet.copy(alpha = .1f)).padding(14.dp)) {
                Text("Couldn't refresh your ${p.shop} orders", fontWeight = FontWeight.SemiBold, color = P.ink)
                Text(p.message + if (p.signedOut) " Sign in again to bring them up to date." else " Review it when you have a moment.", style = Small, color = P.muted)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(if (p.signedOut) "Sign in" else "Try now", color = P.beet, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { m.dismissProblem(p); m.go(Screen.Connect(p.shopId)) }.padding(vertical = 6.dp))
                    Text("Not now", color = P.muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { m.dismissProblem(p) }.padding(vertical = 6.dp))
                }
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
