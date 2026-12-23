package com.example.jar

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// -------------------------------------------------------------
// HUD palette: near-black + neon accent + amber secondary
// -------------------------------------------------------------
val HudBg = Color(0xFF02060A)
val HudBg2 = Color(0xFF060D14)
val HudPanel = Color(0xFF08121A)
val HudLine = Color(0xFF0E2A33)
val HudCyan = Color(0xFF00E5FF)
val HudAmber = Color(0xFFFFB300)
val HudWhite = Color(0xFFEAF7FF)
val HudDim = Color(0xFF7FA6B3)

val HudMono = FontFamily.Monospace

enum class HudThemeColor(val label: String, val accent: Color) {
    Cyan("Cyan", Color(0xFF00E5FF)),
    Amber("Amber", Color(0xFFFFB300)),
    Green("Green", Color(0xFF00FF9C)),
    Red("Red", Color(0xFFFF3B4F)),
    Violet("Violet", Color(0xFF9D6BFF)),
    White("White", Color(0xFFEAF7FF))
}

// Global app state (in-memory; persisted by other files)
object HudState {
    var theme by mutableStateOf(HudThemeColor.Cyan)
    var accent: Color
        get() = theme.accent
        set(value) {
            val found = HudThemeColor.values().firstOrNull { it.accent == value }
            if (found != null) theme = found
        }
    var page by mutableStateOf(HudPage.Home)
    var menuOpen by mutableStateOf(false)
    var locked by mutableStateOf(false)
    var micOn by mutableStateOf(false)
    var model by mutableStateOf("Fastest")
    var battery by mutableStateOf(100)
    var lastReply by mutableStateOf("")
    var unlockedBySentence by mutableStateOf(true)
}

enum class HudPage(val label: String, val icon: ImageVector) {
    Home("HOME", Icons.Filled.Home),
    Abilities("ABILITIES", Icons.Filled.AutoAwesome),
    Builder("BUILDER", Icons.Filled.Build),
    Notes("NOTES", Icons.Filled.Edit),
    History("HISTORY", Icons.Filled.History),
    Diagnostics("DIAGNOSTICS", Icons.Filled.Memory),
    Settings("SETTINGS", Icons.Filled.Settings)
}

@Composable
fun HudTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            primary = HudState.accent,
            onPrimary = Color.Black,
            secondary = HudAmber,
            background = HudBg,
            surface = HudBg2,
            onBackground = HudWhite,
            onSurface = HudWhite
        )
    ) {
        Box(Modifier.fillMaxSize().background(HudBg)) { content() }
    }
}

// -------------------------------------------------------------
// Backgrounds: grid + scan-lines
// -------------------------------------------------------------
@Composable
fun HudBackground(
    modifier: Modifier = Modifier,
    scanLines: Boolean = true,
    grid: Boolean = true
) {
    val accent = HudState.accent
    val transition = rememberInfiniteTransition()
    val scanY by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200), RepeatMode.Restart)
    )
    val flicker by transition.animateFloat(
        initialValue = 0.82f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(90), RepeatMode.Reverse)
    )
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        // vertical fade like a projector
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color(0xFF02060A),
                0.5f to Color(0xFF04121A),
                1f to Color(0xFF010406)
            ),
        )
        if (grid) {
            val step = 34.dp.toPx()
            val gc = accent.copy(alpha = 0.07f)
            var x = 0f
            while (x < w) {
                drawLine(gc, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                x += step
            }
            var y = 0f
            while (y < h) {
                drawLine(gc, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                y += step
            }
        }
        if (scanLines) {
            var y = 0f
            val lineGap = 4.dp.toPx()
            while (y < h) {
                drawLine(
                    Color(0xFFFFFFFF).copy(alpha = 0.018f * flicker),
                    Offset(0f, y), Offset(w, y), strokeWidth = 1f
                )
                y += lineGap
            }
            // moving bright scan band
            val bandY = h * scanY
            drawRect(
                brush = Brush.verticalGradient(
                    (0f).toColorStop(bandY, h, 0f, accent) to accent.copy(alpha = 0f),
                )
            )
            drawLine(
                accent.copy(alpha = 0.35f),
                Offset(0f, bandY), Offset(w, bandY), strokeWidth = 2f
            )
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.5f to accent.copy(alpha = 0.05f),
                    1f to Color.Transparent
                ),
                topLeft = Offset(0f, bandY - 40.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(w, 80.dp.toPx())
            )
        }
    }
}

private fun Float.toColorStop(a: Float, b: Float, c: Float, d: Color) = 0f

// -------------------------------------------------------------
// Cut-corner panel with thin glowing outline
// -------------------------------------------------------------
@Composable
fun HudPanel(
    modifier: Modifier = Modifier,
    accent: Color = HudState.accent,
    cut: androidx.compose.ui.unit.Dp = 14.dp,
    padding: androidx.compose.ui.unit.Dp = 12.dp,
    fill: Color = HudPanel,
    content: @Composable () -> Unit
) {
    val shape = CutCornerShape(topStart = 0.dp, topEnd = cut, bottomEnd = 0.dp, bottomStart = cut)
    Box(
        modifier
            .clip(shape)
            .background(fill.copy(alpha = 0.86f))
            .border(1.dp, accent.copy(alpha = 0.45f), shape)
            .drawBehind {
                drawRect(
                    color = accent.copy(alpha = 0.10f),
                    topLeft = Offset(0f, 0f),
                    size = size,
                    style = Stroke(width = 1f)
                )
            }
            .padding(padding)
    ) { content() }
}

// -------------------------------------------------------------
// HUD top bar
// -------------------------------------------------------------
@Composable
fun HudTopBar(title: String, onBack: (() -> Unit)? = null, right: @Composable () -> Unit = {}) {
    val accent = HudState.accent
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF020A0E))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            Icon(
                Icons.Filled.ArrowBack, null,
                tint = accent,
                modifier = Modifier
                    .size(28.dp)
                    .clickable { onBack() }
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = title.uppercase(),
            color = accent,
            fontFamily = HudMono,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            letterSpacing = 2.sp,
            modifier = Modifier.weight(1f)
        )
        right()
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(accent.copy(alpha = 0.5f))
    )
}

// -------------------------------------------------------------
// Side rail + expanding radial menu
// -------------------------------------------------------------
@Composable
fun HudRailWithRadial(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val accent = HudState.accent
    Box(modifier.fillMaxSize()) {
        content()
        // slim vertical rail on left edge
        Column(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = 4.dp)
                .clip(CutCornerShape(10.dp))
                .background(Color(0xCC020A0E))
                .border(1.dp, accent.copy(alpha = 0.35f), CutCornerShape(10.dp))
                .padding(vertical = 8.dp, horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HudPage.values().forEach { page ->
                val active = HudState.page == page
                Icon(
                    imageVector = page.icon,
                    contentDescription = page.label,
                    tint = if (active) accent else HudWhite.copy(alpha = 0.55f),
                    modifier = Modifier
                        .size(22.dp)
                        .clickable {
                            HudState.page = page
                            HudState.menuOpen = false
                        }
                )
                if (active) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .height(4.dp)
                            .background(accent)
                    )
                }
            }
        }
        // core button at bottom
        HudCoreButton(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp)
        )
        // radial menu when open
        if (HudState.menuOpen) {
            RadialMenu(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
            )
        }
    }
}

@Composable
private fun RadialMenu(modifier: Modifier = Modifier) {
    val accent = HudState.accent
    val pages = HudPage.values()
    val radius = 150.dp
    Box(modifier.size(300.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = accent.copy(alpha = 0.20f),
                radius = radius.toPx(),
                style = Stroke(width = 1f)
            )
            drawCircle(
                color = accent.copy(alpha = 0.10f),
                radius = (radius.toPx() * 0.62f),
                style = Stroke(width = 1f)
            )
        }
        pages.forEachIndexed { i, page ->
            val angle = (-90f + (360f / pages.size) * i) * (Math.PI / 180f)
            val dx = (Math.cos(angle) * radius.toPx()).toFloat()
            val dy = (Math.sin(angle) * radius.toPx()).toFloat()
            Box(
                Modifier
                    .offsetFromCenter(dx, dy)
                    .size(54.dp)
                    .clip(CutCornerShape(8.dp))
                    .background(Color(0xEE041218))
                    .border(1.dp, accent.copy(alpha = 0.7f), CutCornerShape(8.dp))
                    .clickable {
                        HudState.page = page
                        HudState.menuOpen = false
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(page.icon, page.label, tint = accent, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun androidx.compose.ui.Modifier.offsetFromCenter(dx: Float, dy: Float) =
    this.then(androidx.compose.ui.layout.offset { androidx.compose.ui.unit.IntOffset(dx.toInt(), dy.toInt()) })

@Composable
fun HudCoreButton(modifier: Modifier = Modifier) {
    val accent = HudState.accent
    val transition = rememberInfiniteTransition()
    val pulse by transition.animateFloat(
        initialValue = 0.85f, targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse)
    )
    Box(
        modifier
            .size(58.dp)
            .clip(CutCornerShape(16.dp))
            .background(Color(0xEE041218))
            .border(1.5.dp, accent.copy(alpha = 0.8f), CutCornerShape(16.dp))
            .clickable { HudState.menuOpen = !HudState.menuOpen },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = accent.copy(alpha = 0.35f * pulse.coerceAtMost(1f)),
                radius = size.minDimension * 0.26f,
                style = Stroke(width = 2f)
            )
            drawCircle(color = accent, radius = size.minDimension * 0.12f)
            // four ticks
            val r = size.minDimension * 0.4f
            val c = center
            drawLine(accent, Offset(c.x - r, c.y), Offset(c.x - r * 0.72f, c.y), 2f)
            drawLine(accent, Offset(c.x + r, c.y), Offset(c.x + r * 0.72f, c.y), 2f)
            drawLine(accent, Offset(c.x, c.y - r), Offset(c.x, c.y - r * 0.72f), 2f)
            drawLine(accent, Offset(c.x, c.y + r), Offset(c.x, c.y + r * 0.72f), 2f)
        }
    }
}

// -------------------------------------------------------------
// Small reusable widgets
// -------------------------------------------------------------
@Composable
fun HudChip(text: String, accent: Color = HudState.accent, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(CutCornerShape(6.dp))
            .background(accent.copy(alpha = 0.10f))
            .border(1.dp, accent.copy(alpha = 0.5f), CutCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, color = accent, fontFamily = HudMono, fontSize = 10.sp, letterSpacing = 1.sp)
    }
}

@Composable
fun HudButton(
    text: String,
    modifier: Modifier = Modifier,
    accent: Color = HudState.accent,
    onClick: () -> Unit
) {
    val shape = CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp)
    Box(
        modifier
            .clip(shape)
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.7f), shape)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = accent, fontFamily = HudMono, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.5.sp)
    }
}

@Composable
fun HudSectionTitle(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(3.dp).height(14.dp).background(HudState.accent))
        Spacer(Modifier.width(8.dp))
        Text(
            text.uppercase(), color = HudState.accent, fontFamily = HudMono,
            fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 2.sp
        )
    }
}

@Composable
fun HudDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(HudLine))
}

// -------------------------------------------------------------
// Mini animated grid used as "no picture" fallback
// -------------------------------------------------------------
@Composable
fun AnimatedGridBackground(modifier: Modifier = Modifier) {
    val accent = HudState.accent
    val transition = rememberInfiniteTransition()
    val shift by transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(6000), RepeatMode.Restart)
    )
    Canvas(modifier.fillMaxSize()) {
        drawRect(Color(0xFF020608))
        val step = 46.dp.toPx()
        val w = size.width
        val h = size.height
        val off = step * shift
        var x = -step + off
        while (x < w + step) {
            drawLine(accent.copy(alpha = 0.10f), Offset(x, 0f), Offset(x, h), 1f)
            x += step
        }
        var y = -step + off
        while (y < h + step) {
            drawLine(accent.copy(alpha = 0.10f), Offset(0f, y), Offset(w, y), 1f)
            y += step
        }
        drawCircle(
            brush = Brush.radialGradient(
                0f to accent.copy(alpha = 0.12f),
                1f to Color.Transparent
            ),
            radius = w * 0.7f,
            center = Offset(w / 2f, h / 2f)
        )
    }
}

// -------------------------------------------------------------
// Settings rows (icons are ALWAYS white per spec)
// -------------------------------------------------------------
@Composable
fun HudRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, title, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = HudWhite, fontFamily = HudMono, fontSize = 13.sp)
            if (subtitle != null) {
                Text(subtitle, color = HudDim, fontFamily = HudMono, fontSize = 10.sp)
            }
        }
        trailing()
    }
}

// -------------------------------------------------------------
// Simple angle-cut divider / corner accents for headers
// -------------------------------------------------------------
@Composable
fun HudCornerAccent(modifier: Modifier = Modifier) {
    val accent = HudState.accent
    Canvas(modifier.size(26.dp)) {
        val p = Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, 0f)
            lineTo(size.width, 0f)
        }
        drawPath(p, color = accent, style = Stroke(width = 2f))
    }
}

@Composable
fun HudFooterTag(text: String = "JAR // HUD v1.0") {
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        Text(
            text, color = HudDim.copy(alpha = 0.5f), fontFamily = HudMono,
            fontSize = 9.sp, letterSpacing = 2.sp
        )
    }
}
