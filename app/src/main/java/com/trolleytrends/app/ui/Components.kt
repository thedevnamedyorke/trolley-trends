package com.trolleytrends.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.util.Locale

private val gbp0 = NumberFormat.getCurrencyInstance(Locale.UK).apply { maximumFractionDigits = 0 }
private val gbp2 = NumberFormat.getCurrencyInstance(Locale.UK)

fun money(pence: Long, exact: Boolean = false): String = (if (exact) gbp2 else gbp0).format(pence / 100.0)
fun pounds(v: Double): String = gbp2.format(v)
fun pct(v: Double, signed: Boolean = true): String = (if (signed && v > 0) "+" else "") + String.format(Locale.UK, "%.1f%%", v)

val shopColours = mapOf(
    "Sainsbury's" to Color(0xFFF06C00), "Tesco" to Color(0xFF00539F), "Asda" to Color(0xFF78BE20),
    "Morrisons" to Color(0xFF00563F), "Waitrose" to Color(0xFF5C8A1A), "Iceland" to Color(0xFFD2112B),
    "Aldi" to Color(0xFF00205B), "Lidl" to Color(0xFF0050AA), "Co-op" to Color(0xFF00B1E7), "M&S" to Color(0xFF111111),
    "Ocado (including M&S food)" to Color(0xFF4F2D7F), "Amazon groceries" to Color(0xFF232F3E),
)

@Composable
fun ShopDot(name: String, size: Dp = 38.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size / 3)).background(shopColours[name] ?: Color(0xFF555555)),
        contentAlignment = Alignment.Center,
    ) { Text(name.take(1), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
}

@Composable
fun Panel(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(P.card)
            .border(1.dp, P.line, RoundedCornerShape(20.dp)).padding(padding),
        content = content,
    )
}

@Composable
fun SectionTitle(text: String, sub: String? = null) {
    Column(Modifier.padding(top = 8.dp, bottom = 10.dp)) {
        Text(text, style = Heading, color = P.ink)
        if (sub != null) Text(sub, style = Small, color = P.muted, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, light: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick, modifier.heightIn(min = 50.dp), shape = RoundedCornerShape(99.dp),
        colors = if (light) ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = P.beetDark)
        else ButtonDefaults.buttonColors(containerColor = P.beet, contentColor = Color.White),
    ) { Text(text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, onDark: Boolean = false, onClick: () -> Unit) {
    OutlinedButton(
        onClick, modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(99.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (onDark) Color.White.copy(alpha = .4f) else P.line),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (onDark) Color.White else P.ink),
    ) { Text(text, fontWeight = FontWeight.SemiBold) }
}

/** A rounded progress track; each part is (fraction, colour). */
@Composable
fun Track(parts: List<Pair<Float, Color>>, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    Row(modifier.fillMaxWidth().height(height).clip(CircleShape).background(P.ink.copy(alpha = .08f))) {
        parts.forEach { (f, c) -> if (f > 0f) Box(Modifier.weight(f.coerceAtMost(1f)).fillMaxHeight().background(c)) }
        val rest = 1f - parts.sumOf { it.first.toDouble() }.toFloat()
        if (rest > 0.001f) Box(Modifier.weight(rest))
    }
}

@Composable
fun ListRow(onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
fun TwoLines(title: String, sub: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = P.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(sub, style = Small, color = P.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(P.line))

/** Simple line icons, so the app needs no extra icon library. */
object Glyphs {
    private fun icon(name: String, block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).path(
            fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round, pathBuilder = block,
        ).build()

    val Home = icon("home") { moveTo(3f, 11f); lineTo(12f, 4f); lineTo(21f, 11f); verticalLineTo(20f); horizontalLineTo(15f); verticalLineTo(14f); horizontalLineTo(9f); verticalLineTo(20f); horizontalLineTo(3f); close() }
    val Trend = icon("trend") { moveTo(3f, 17f); lineTo(9f, 11f); lineTo(13f, 15f); lineTo(21f, 7f); moveTo(15f, 7f); horizontalLineTo(21f); verticalLineTo(13f) }
    val Trolley = icon("trolley") { moveTo(3f, 4f); horizontalLineTo(5f); lineTo(7.5f, 15f); horizontalLineTo(17.5f); lineTo(20f, 8f); horizontalLineTo(6.2f); moveTo(9f, 19f); arcToRelative(1.6f, 1.6f, 0f, true, true, 0.01f, 0f); moveTo(17f, 19f); arcToRelative(1.6f, 1.6f, 0f, true, true, 0.01f, 0f) }
    val Shop = icon("shop") { moveTo(4f, 9f); lineTo(5.5f, 4f); horizontalLineTo(18.5f); lineTo(20f, 9f); moveTo(4f, 9f); verticalLineTo(20f); horizontalLineTo(20f); verticalLineTo(9f); close(); moveTo(9f, 20f); verticalLineTo(14f); horizontalLineTo(15f); verticalLineTo(20f) }
    val Scan = icon("scan") { moveTo(4f, 8f); verticalLineTo(4f); horizontalLineTo(8f); moveTo(16f, 4f); horizontalLineTo(20f); verticalLineTo(8f); moveTo(20f, 16f); verticalLineTo(20f); horizontalLineTo(16f); moveTo(8f, 20f); horizontalLineTo(4f); verticalLineTo(16f); moveTo(8f, 9f); horizontalLineTo(16f); moveTo(8f, 12f); horizontalLineTo(16f); moveTo(8f, 15f); horizontalLineTo(13f) }
    val Close = icon("close") { moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f) }
    val Back = icon("back") { moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f) }
    // two curved arrows chasing each other: "syncing"
    val Sync = icon("sync") {
        moveTo(19.5f, 11f); arcToRelative(7.5f, 7.5f, 0f, false, false, -13.9f, -3.5f)
        moveTo(5f, 3.5f); verticalLineTo(7.8f); horizontalLineTo(9.3f)
        moveTo(4.5f, 13f); arcToRelative(7.5f, 7.5f, 0f, false, false, 13.9f, 3.5f)
        moveTo(19f, 20.5f); verticalLineTo(16.2f); horizontalLineTo(14.7f)
    }
    val Check = icon("check") { moveTo(5f, 12.5f); lineTo(10f, 17f); lineTo(19f, 7f) }
    val Lock = icon("lock") { moveTo(6f, 11f); horizontalLineTo(18f); verticalLineTo(20f); horizontalLineTo(6f); close(); moveTo(8.5f, 11f); verticalLineTo(8f); arcToRelative(3.5f, 3.5f, 0f, false, true, 7f, 0f); verticalLineTo(11f) }
}
