package com.trolleytrends.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.trolleytrends.app.BuildConfig
import com.trolleytrends.app.data.Line
import com.trolleytrends.app.data.Order
import com.trolleytrends.app.data.ReceiptParser
import com.trolleytrends.app.data.ScannedLine
import com.trolleytrends.app.data.TextBit
import com.trolleytrends.app.read.ReadState
import com.trolleytrends.app.read.ShopReader
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
private fun FullScreen(bg: Color, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 14.dp), content = content)
}

@Composable
private fun TopRow(label: String, colour: Color, onClose: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = Small, color = colour)
        if (onClose != null) IconButton(onClose) { Icon(Glyphs.Close, "Close", tint = colour) }
    }
}

// ------------------------------------------------------------- onboarding

@Composable
fun OnboardingScreen(m: AppModel) {
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    val pages = listOf(
        Triple("Every supermarket in one place", "Connect the shops you order from online, and snap receipts from the ones you visit.", 0),
        Triple("Your own inflation", "See which of your regulars went up, which got cheaper, and how much offers saved you.", 1),
        Triple("It stays on your phone", "You sign in on the supermarket's own page. We never see your password, and your orders are never uploaded.", 2),
    )
    FullScreen(P.bg) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Welcome to Trolley Trends", Modifier.weight(1f), style = Small, color = P.muted)
            Text("Skip", color = P.beet, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { m.finishOnboarding(Screen.Pick) }.padding(12.dp))
        }
        HorizontalPager(pager, Modifier.weight(1f)) { i ->
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(24.dp)).background(P.card), contentAlignment = Alignment.Center) {
                    OnboardArt(pages[i].third)
                }
                Spacer(Modifier.height(24.dp))
                Text(pages[i].first, style = Display, color = P.ink)
                Text(pages[i].second, style = Body, color = P.muted, modifier = Modifier.padding(top = 10.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.Center) {
            repeat(3) { k ->
                Box(Modifier.padding(3.dp).height(8.dp).width(if (pager.currentPage == k) 22.dp else 8.dp).clip(CircleShape).background(if (pager.currentPage == k) P.beet else P.line))
            }
        }
        PrimaryButton(if (pager.currentPage == 2) "Connect a supermarket" else "Next", Modifier.fillMaxWidth()) {
            if (pager.currentPage < 2) scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } else m.finishOnboarding(Screen.Pick)
        }
        Text(
            "Just looking? Explore with sample data", color = P.beet, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clickable { m.useSample(true); m.finishOnboarding(Screen.Main()) ; m.home() }.padding(14.dp),
        )
    }
}

@Composable
private fun OnboardArt(kind: Int) {
    val beet = P.beet; val bad = P.bad; val line = P.line; val muted = P.muted; val bg = P.bg
    Canvas(Modifier.size(220.dp, 170.dp)) {
        val w = size.width; val h = size.height
        when (kind) {
            0 -> {
                drawRoundRect(bg, androidx.compose.ui.geometry.Offset(w * .08f, h * .1f), androidx.compose.ui.geometry.Size(w * .36f, h * .8f), androidx.compose.ui.geometry.CornerRadius(20f))
                drawRoundRect(bg, androidx.compose.ui.geometry.Offset(w * .56f, h * .05f), androidx.compose.ui.geometry.Size(w * .36f, h * .85f), androidx.compose.ui.geometry.CornerRadius(20f))
                drawCircle(Color(0xFFF06C00), w * .06f, androidx.compose.ui.geometry.Offset(w * .26f, h * .72f))
                drawCircle(Color(0xFF00539F), w * .06f, androidx.compose.ui.geometry.Offset(w * .74f, h * .72f))
                drawCircle(beet, w * .09f, androidx.compose.ui.geometry.Offset(w * .5f, h * .45f))
            }
            1 -> {
                for (k in 1..3) drawLine(line, androidx.compose.ui.geometry.Offset(0f, h * k / 4), androidx.compose.ui.geometry.Offset(w, h * k / 4), 2f)
                val p1 = listOf(.85f, .74f, .78f, .58f, .62f, .35f, .2f)
                val p2 = listOf(.9f, .84f, .86f, .72f, .74f, .6f, .5f)
                listOf(p1 to bad, p2 to beet.copy(alpha = .6f)).forEach { (pts, c) ->
                    for (k in 0 until pts.size - 1) drawLine(c, androidx.compose.ui.geometry.Offset(w * k / 6, h * pts[k]), androidx.compose.ui.geometry.Offset(w * (k + 1) / 6, h * pts[k + 1]), 10f, StrokeCap.Round)
                }
            }
            else -> {
                drawRoundRect(bg, androidx.compose.ui.geometry.Offset(w * .32f, 0f), androidx.compose.ui.geometry.Size(w * .36f, h), androidx.compose.ui.geometry.CornerRadius(28f))
                drawRoundRect(beet, androidx.compose.ui.geometry.Offset(w * .4f, h * .45f), androidx.compose.ui.geometry.Size(w * .2f, h * .3f), androidx.compose.ui.geometry.CornerRadius(10f))
                drawArc(beet, 180f, 180f, false, androidx.compose.ui.geometry.Offset(w * .43f, h * .3f), androidx.compose.ui.geometry.Size(w * .14f, h * .3f), style = Stroke(10f))
                drawCircle(muted.copy(alpha = 0f), 1f)
            }
        }
    }
}

// ------------------------------------------------------------------- pick

@Composable
fun PickScreen(m: AppModel) {
    FullScreen(P.bg) {
        TopRow("Connect a supermarket", P.muted) { m.back() }
        Text("Where do you shop online?", style = Display, color = P.ink)
        Text("Pick one to start. You can add more later.", style = Body, color = P.muted, modifier = Modifier.padding(top = 8.dp, bottom = 16.dp))
        Panel(padding = 14.dp) {
            m.rules.shops.forEachIndexed { i, s ->
                if (i > 0) Divider()
                ListRow { ShopDot(s.name); Text(s.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = P.ink); PrimaryButton("Connect") { m.go(Screen.Connect(s.id)) } }
            }
            m.rules.comingSoon.forEach { id ->
                Divider()
                ListRow { ShopDot(comingSoonName(id, m.rules.comingSoonNames)); Text(comingSoonName(id, m.rules.comingSoonNames), Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = P.ink); Text("Coming soon", style = Small, color = P.muted) }
            }
        }
        Text(
            "The first read takes a few minutes, about one second per order. Keep the app open while it works.",
            style = Small, color = P.muted, modifier = Modifier.padding(top = 14.dp),
        )
    }
}

// ---------------------------------------------------------------- connect

@Composable
fun ConnectScreen(m: AppModel, shopId: String) {
    val shop = m.rules.shops.firstOrNull { it.id == shopId } ?: run { m.back(); return }
    val ctx = LocalContext.current
    val reader = remember(shopId) { ShopReader(ctx, shop, m.collector, m.store) { all -> m.saved(all) } }
    DisposableEffect(reader) { onDispose { reader.destroy() } }
    val state by reader.state.collectAsState()
    val url by reader.url.collectAsState()
    val loading by reader.loading.collectAsState()
    // Keep the screen on while reading: Android pauses the page when the screen goes off.
    val view = androidx.compose.ui.platform.LocalView.current
    val reading = state is ReadState.Reading
    DisposableEffect(reading) {
        view.keepScreenOn = reading
        onDispose { view.keepScreenOn = false }
    }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { reader.onBackground() }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_START) { reader.onForeground() }

    Box(Modifier.fillMaxSize().background(P.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ m.back() }) { Icon(Glyphs.Close, "Close", tint = P.ink) }
                Icon(Glyphs.Lock, null, tint = P.good, modifier = Modifier.size(16.dp))
                Text(" " + (runCatching { Uri.parse(url).host }.getOrNull() ?: ""), style = Small, color = P.ink, modifier = Modifier.weight(1f), maxLines = 1)
            }
            if (loading in 1..99) androidx.compose.material3.LinearProgressIndicator(
                progress = { loading / 100f }, modifier = Modifier.fillMaxWidth().height(3.dp), color = P.beet, trackColor = P.line,
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(factory = { (reader.webView.parent as? android.view.ViewGroup)?.removeView(reader.webView); reader.webView }, modifier = Modifier.fillMaxSize())
                if (state is ReadState.SigningIn && url.isEmpty() || (state is ReadState.SigningIn && loading in 1..60)) {
                    Column(
                        Modifier.fillMaxSize().background(P.bg), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        ShopDot(shop.name, 56.dp)
                        Text("Opening ${shop.name}…", style = Heading, color = P.ink, modifier = Modifier.padding(top = 16.dp))
                        Text("Their sign-in page can take a few seconds.", style = Small, color = P.muted, modifier = Modifier.padding(top = 4.dp))
                        CircularProgressIndicator(color = P.beet, modifier = Modifier.padding(top = 20.dp).size(28.dp), strokeWidth = 3.dp)
                    }
                }
            }
            if (state is ReadState.SigningIn) {
                Column(Modifier.fillMaxWidth().background(P.card).padding(16.dp)) {
                    Text("Sign in to ${shop.name} above", fontWeight = FontWeight.Bold, color = P.ink)
                    Text(
                        "This is ${shop.name}'s own page; your password goes to them only. Reading starts by itself once you're on your orders page.",
                        style = Small, color = P.muted, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
                    )
                    GhostButton("I'm signed in, start reading", Modifier.fillMaxWidth()) { reader.start() }
                }
            }
        }
        androidx.compose.runtime.LaunchedEffect(state) {
            (state as? ReadState.Done)?.let { m.markRefreshed(shop.id); m.judgeRead(shop.id, it.newOrders, it.problems) }
        }
        if (state !is ReadState.SigningIn) ReadingOverlay(shop.name, state, onDone = { m.home(0) }, onRetry = { reader.retry() }, onClose = { m.back() })
    }
}

@Composable
private fun ReadingOverlay(shop: String, s: ReadState, onDone: () -> Unit, onRetry: () -> Unit, onClose: () -> Unit) {
    FullScreen(P.beet) {
        TopRow("$shop · reading on this phone", P.onBeetMuted, if (s is ReadState.Reading) null else onClose)
        when (s) {
            is ReadState.Reading -> {
                Text(s.phase, style = Display, color = Color.White)
                Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
                    val frac = if (s.total > 0) s.done.toFloat() / s.total else 0f
                    if (s.total == 0) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(150.dp), strokeWidth = 10.dp)
                    else {
                        Canvas(Modifier.size(190.dp)) {
                            drawArc(Color.White.copy(alpha = .2f), 0f, 360f, false, style = Stroke(26f))
                            drawArc(Color.White, -90f, 360f * frac, false, style = Stroke(26f, cap = StrokeCap.Round))
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${s.done}", fontSize = 52.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("of ${s.total} orders", color = P.onBeetMuted)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("items" to "%,d".format(s.items), "spent" to money(s.spentPence), "saved" to money(s.savedPence)).forEach { (l, v) ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = .12f)).padding(12.dp)) {
                            Text(v, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                            Text(l, fontSize = 12.sp, color = P.onBeetMuted)
                        }
                    }
                }
                Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    s.recent.forEach { o ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = .08f)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(o.date.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.UK)), Modifier.weight(1f), color = Color.White)
                            Text(money(o.totalPence, true), color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Text("The screen stays on while this runs. If you leave the app it pauses, and carries on when you come back. Everything stays on this phone.", color = P.onBeetMuted, style = Small)
            }
            is ReadState.Done -> {
                Text(if (s.newOrders > 0) "All done" else "You're up to date", style = Display, color = Color.White)
                Text(
                    if (s.newOrders > 0) "Read ${s.newOrders} orders and ${"%,d".format(s.items)} items. Next time only new orders are read, in seconds."
                    else "No new orders since last time.",
                    color = P.onBeetMuted, style = Body, modifier = Modifier.padding(top = 10.dp),
                )
                if (s.problems > 0) Text(
                    "${s.problems} orders couldn't be read properly. The rules for this shop may need a fix; that usually happens within a day or two.",
                    color = P.onBeetMuted, style = Small, modifier = Modifier.padding(top = 10.dp),
                )
                Spacer(Modifier.weight(1f))
                PrimaryButton("See my trends", Modifier.fillMaxWidth(), light = true, onClick = onDone)
            }
            is ReadState.Failed -> {
                Text("That didn't work", style = Display, color = Color.White)
                Text(s.message, color = P.onBeetMuted, style = Body, modifier = Modifier.padding(top = 10.dp))
                Spacer(Modifier.weight(1f))
                PrimaryButton("Try again", Modifier.fillMaxWidth(), light = true, onClick = onRetry)
            }
            ReadState.SigningIn -> Unit
        }
    }
}

// ------------------------------------------------------------------- scan

private class EditLine(raw: String, name: String, price: String, val savedPence: Long, doubtful: Boolean) {
    var raw by mutableStateOf(raw)
    var name by mutableStateOf(name)
    var price by mutableStateOf(price)
    var doubtful by mutableStateOf(doubtful)
}

private fun penceText(p: Long) = String.format(Locale.UK, "%.2f", p / 100.0)

@Composable
fun ScanScreen(m: AppModel) {
    val ctx = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var shop by remember { mutableStateOf("Tesco") }
    var total by remember { mutableStateOf("") }
    val lines = remember { mutableStateListOf<EditLine>() }
    val file = remember { File(ctx.cacheDir, "receipts").apply { mkdirs() }.let { File(it, "receipt.jpg") } }
    val uri = remember { FileProvider.getUriForFile(ctx, "${BuildConfig.APPLICATION_ID}.files", file) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (!ok) return@rememberLauncherForActivityResult
        busy = true; error = null
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(InputImage.fromFilePath(ctx, uri))
            .addOnSuccessListener { text ->
                val bits = text.textBlocks.flatMap { b -> b.lines.mapNotNull { l -> l.boundingBox?.let { TextBit(l.text, it.left, it.top, it.bottom) } } }
                val r = ReceiptParser.parse(ReceiptParser.rows(bits))
                lines.clear()
                r.lines.forEach { lines += EditLine(it.raw, it.name, penceText(it.pence), it.savedPence, it.doubtful) }
                r.shop?.let { shop = it }
                total = r.totalPence?.let(::penceText) ?: ""
                busy = false
                if (lines.isEmpty()) error = "Couldn't find any items on that photo. Try again in better light, or type them in." else checking = true
            }
            .addOnFailureListener { busy = false; error = "Couldn't read that photo. Try again, or type it in." }
            .addOnCompleteListener { file.delete() }
    }

    if (!checking) {
        FullScreen(Color(0xFF0D0A0C)) {
            TopRow("Scan a receipt", Color.White) { m.back() }
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF1D171B)).padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (busy) {
                        CircularProgressIndicator(color = P.lemon)
                        Text("Reading receipt…", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp))
                    } else {
                        Text("Lay the receipt flat in good light", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = TextAlign.Center)
                        Text("Get the shop name and the total in the photo. The text is read on this phone.", color = Color(0xFFD9CDD4), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                        error?.let { Text(it, color = P.lemon, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp)) }
                    }
                }
            }
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Take photo", Modifier.weight(1f)) { camera.launch(uri) }
                GhostButton("Type it in", Modifier.weight(1f), onDark = true) { lines.clear(); lines += EditLine("", "", "", 0, false); total = ""; checking = true }
            }
        }
        return
    }

    val sum = lines.sumOf { ReceiptParser.penceFrom(it.price) ?: 0 }
    val tot = ReceiptParser.penceFrom(total)
    FullScreen(P.bg) {
        TopRow("Check your receipt", P.muted) { checking = false }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
                ShopDot(shop)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(shop, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = P.ink)
                    Text("In store · today · tap a name or price to fix it", style = Small, color = P.muted)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                listOf("Tesco", "Sainsbury's", "Asda", "Aldi", "Lidl").forEach { s ->
                    Text(s, color = if (s == shop) Color.White else P.ink, fontSize = 13.sp, modifier = Modifier.clip(CircleShape).background(if (s == shop) P.beet else P.card).clickable { shop = s }.padding(horizontal = 10.dp, vertical = 6.dp))
                }
            }
            lines.forEachIndexed { i, l ->
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(12.dp)).background(if (l.doubtful) P.bad.copy(alpha = .08f) else Color.Transparent).padding(4.dp)) {
                    if (l.raw.isNotEmpty()) Text(l.raw + if (l.doubtful) " · check this" else "", style = Small, color = if (l.doubtful) P.bad else P.muted)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(l.name, { l.name = it; l.doubtful = false }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Item") })
                        OutlinedTextField(l.price, { l.price = it; l.doubtful = false }, Modifier.width(96.dp), singleLine = true, prefix = { Text("£") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), placeholder = { Text("0.00") })
                        IconButton({ lines.removeAt(i) }) { Icon(Glyphs.Close, "Delete line", tint = P.muted) }
                    }
                }
            }
            GhostButton("+ Add a line we missed", Modifier.fillMaxWidth().padding(vertical = 8.dp)) { lines += EditLine("", "", "", 0, false) }
        }
        Divider()
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Items add up to", Modifier.weight(1f), color = P.ink)
            Text(money(sum, true), fontWeight = FontWeight.Bold, color = P.ink)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Total on the receipt", Modifier.weight(1f), color = P.ink)
            OutlinedTextField(total, { total = it }, Modifier.width(120.dp), singleLine = true, prefix = { Text("£") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
        val diff = if (tot != null) tot - sum else null
        val (msg, good) = when {
            diff == null -> "Add the total from the receipt to check nothing's missing" to false
            diff == 0L -> "Adds up to the receipt total" to true
            diff > 0 -> "${money(diff, true)} missing: is there a line we didn't catch?" to false
            else -> "${money(-diff, true)} over the total: check the prices" to false
        }
        Text(msg, color = if (good) P.good else P.bad, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(12.dp)).background((if (good) P.good else P.bad).copy(alpha = .12f)).padding(10.dp))
        PrimaryButton("Save receipt", Modifier.fillMaxWidth()) {
            val kept = lines.filter { it.name.isNotBlank() && ReceiptParser.penceFrom(it.price) != null }
            if (kept.isEmpty()) return@PrimaryButton
            val ls = kept.map { Line(it.name.trim(), 1.0, ReceiptParser.penceFrom(it.price)!!, it.savedPence.takeIf { s -> s > 0 }, null) }
            val saved = ls.sumOf { it.savedPence ?: 0 }
            m.addReceipt(Order(shop, "scan-${System.currentTimeMillis()}", LocalDate.now(), "delivered", "instore", ls.sumOf { it.paidPence }, if (saved > 0) saved else null, ls))
            m.home(0)
        }
    }
}

// ------------------------------------------------------------------ about

@Composable
fun SettingsScreen(m: AppModel) {
    var confirm by remember { mutableStateOf(false) }
    FullScreen(P.bg) {
        TopRow("Settings", P.muted) { m.back() }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Settings", style = Display, color = P.ink)
            Panel {
                Text("Refresh orders", style = Heading, color = P.ink)
                Text(
                    "When you open the app and it's been this long, your shops are refreshed quietly in the background. It never runs when the app is closed.",
                    style = Small, color = P.muted, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Off", 24 to "Daily", 48 to "2 days", 168 to "Weekly").forEach { (h, label) ->
                        val on = m.refreshHours == h
                        Text(
                            label, color = if (on) Color.White else P.ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f).clip(CircleShape).background(if (on) P.beet else P.bg).clickable { m.setRefreshEvery(h) }.padding(vertical = 12.dp),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Tell me if a refresh fails", color = P.ink, fontWeight = FontWeight.SemiBold)
                        Text("Shows a small banner, for example when a shop has signed you out.", style = Small, color = P.muted)
                    }
                    androidx.compose.material3.Switch(m.showRefreshProblems, { m.setShowProblems(it) },
                        colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = P.beet))
                }
            }
            Panel {
                Text("Monthly budget", style = Heading, color = P.ink)
                Text("Shown on the home screen with how you're doing for the month. Leave empty for none.", style = Small, color = P.muted, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                var text by remember { mutableStateOf(if (m.budgetPence > 0) (m.budgetPence / 100).toString() else "") }
                OutlinedTextField(
                    text, { v -> text = v.filter { it.isDigit() }.take(5); m.setBudget((text.toLongOrNull() ?: 0) * 100) },
                    Modifier.fillMaxWidth(), singleLine = true, prefix = { Text("£") }, placeholder = { Text("e.g. 500") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            val saveTo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gzip")) { it?.let(m::backupTo) }
            val openFrom = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(m::restoreFrom) }
            Panel {
                Text("Backup", style = Heading, color = P.ink)
                Text(
                    "Your orders only live on this phone. Save one small file (well under 1 MB) to Google Drive or your files, and restore it on a new phone. Saving over the old backup keeps just one copy.",
                    style = Small, color = P.muted, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("Save a backup", Modifier.weight(1f)) { saveTo.launch(com.trolleytrends.app.data.Backup.FILE_NAME) }
                    GhostButton("Restore", Modifier.weight(1f)) { openFrom.launch(arrayOf("application/gzip", "application/octet-stream", "*/*")) }
                }
                m.backupMessage?.let { Text(it, style = Small, color = P.ink, modifier = Modifier.padding(top = 10.dp)) }
            }
            Text("About", style = Heading, color = P.ink)
            Text("Trolley Trends version ${BuildConfig.VERSION_NAME}", style = Small, color = P.muted)
            if (m.update != null) UpdateBanner(m)
            else GhostButton("Check for updates", Modifier.fillMaxWidth()) { m.checkOnline(force = true) }
            Panel {
                Text("Your privacy", style = Heading, color = P.ink)
                listOf(
                    "You sign in on each supermarket's own page. Trolley Trends never sees or stores your password.",
                    "Your orders are read on this phone and kept on this phone. They're never uploaded.",
                    "Receipt photos are read on this phone and deleted straight after.",
                    "The app downloads the latest reading rules and checks for updates on GitHub. Those requests contain nothing about you.",
                ).forEach { Text("• $it", style = Body, color = P.ink, modifier = Modifier.padding(top = 8.dp)) }
            }
            if (!confirm) GhostButton("Delete my data and sign out of shops", Modifier.fillMaxWidth()) { confirm = true }
            else Panel {
                Text("Delete all orders and receipts on this phone, and sign out of every supermarket? This can't be undone.", color = P.ink)
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton("Cancel", Modifier.weight(1f)) { confirm = false }
                    PrimaryButton("Delete", Modifier.weight(1f)) { m.forgetEverything(); confirm = false; m.home(0) }
                }
            }
        }
    }
}
