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
        androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_START) { m.checkOnline() }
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
                is Screen.About -> AboutScreen(m)
                is Screen.Orders -> OrdersScreen(m)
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
            Row(
                Modifier.clip(RoundedCornerShape(99.dp)).background(P.card).clickable { m.go(Screen.Scan) }.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Glyphs.Scan, null, tint = P.ink, modifier = Modifier.size(18.dp))
                Text(" Scan", color = P.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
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
