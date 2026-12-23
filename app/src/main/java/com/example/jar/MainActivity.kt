package com.example.jar

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** All HUD pages. */
enum class JarPage(val label: String, val icon: ImageVector) {
    Home("HOME", Icons.Filled.Home),
    Abilities("ABILITIES", Icons.Filled.AutoAwesome),
    Builder("BUILDER", Icons.Filled.Build),
    Notes("NOTES", Icons.Filled.Edit),
    History("HISTORY", Icons.Filled.History),
    Diagnostics("DIAGNOSTICS", Icons.Filled.NetworkCheck),
    Settings("SETTINGS", Icons.Filled.Settings)
}

/** Theme accent options. */
enum class HudTheme(val label: String, val accent: Color, val accentDim: Color) {
    Cyan("CYAN", Color(0xFF00E5FF), Color(0xFF00B8D4)),
    Amber("AMBER", Color(0xFFFFB300), Color(0xFFFF8F00)),
    Green("GREEN", Color(0xFF00E676), Color(0xFF00C853)),
    Red("RED", Color(0xFFFF5252), Color(0xFFD50000)),
    Violet("VIOLET", Color(0xFFB388FF), Color(0xFF8C5CE0)),
    White("WHITE", Color(0xFFFFFFFF), Color(0xFFCFCFCF))
}

/** HUD palette (dark only). */
data class HudColors(
    val bg: Color = Color(0xFF03070A),
    val bgPanel: Color = Color(0xFF081016),
    val accent: Color = Color(0xFF00E5FF),
    val amber: Color = Color(0xFFFFB300),
    val text: Color = Color(0xFFE0F7FA),
    val textDim: Color = Color(0xFF6FA8B5)
)

/** App-wide state holder for the HUD shell. */
class JarState {
    var page by mutableStateOf(JarPage.Home)
    var menuOpen by mutableStateOf(false)
    var theme by mutableStateOf(HudTheme.Cyan)
    var locked by mutableStateOf(true)
    var micOn by mutableStateOf(false)
    var model by mutableStateOf("FAST PATH")
    var battery by mutableStateOf(100)
    var lastReply by mutableStateOf("")

    fun colors(): HudColors = HudColors(accent = theme.accent)
}

/** Decides labels that are always white in Settings. */
private val WhiteIcons = setOf(
    JarPage.Settings, JarPage.Abilities, JarPage.Builder, JarPage.Notes,
    JarPage.History, JarPage.Diagnostics
)

class MainActivity : ComponentActivity() {

    private val permissions = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state = remember { JarState() }
            var askedOnce by remember { mutableStateOf(false) }

            val launcher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) {
                val mic = it[Manifest.permission.RECORD_AUDIO] ?: false
                state.micOn = mic
                if (!mic) {
                    Toast.makeText(
                        this@MainActivity,
                        "Mic is needed for voice commands. Type instead.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }

            if (!askedOnce) {
                askedOnce = true
                launcher.launch(permissions)
            }

            HudShell(state)
        }
    }
}

/** Root HUD: grid + scan-lines + top status strip + side rail + page content. */
@Composable
private fun HudShell(state: JarState) {
    val colors = state.colors()
    JarHudTheme(colors) {
        Surface(color = colors.bg, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                HudBackground(colors)

                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    StatusStrip(state, colors)

                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        SideRail(state, colors)

                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            when (state.page) {
                                JarPage.Home -> HomePage(state, colors)
                                JarPage.Abilities -> AbilitiesPage(colors)
                                JarPage.Builder -> BuilderPage(colors)
                                JarPage.Notes -> NotesPage(colors)
                                JarPage.History -> HistoryPage(colors)
                                JarPage.Diagnostics -> DiagnosticsPage(colors)
                                JarPage.Settings -> SettingsPage(state, colors)
                            }
                        }
                    }
                }

                if (state.menuOpen) {
                    CoreMenu(state, colors)
                }
            }
        }
    }
}

/** Animated grid, faint scan-lines and corner brackets. */
@Composable
private fun HudBackground(colors: HudColors) {
    val transition = rememberInfiniteTransition(label = "bg")
    val scan by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200), RepeatMode.Restart),
        label = "scan"
    )

    Canvas(Modifier.fillMaxSize()) {
        val grid = Color(0xFF1B2A33)
        val step = 36.dp.toPx()
        var x = 0f
        while (x < size.width) {
            drawLine(grid.copy(alpha = 0.35f), Offset(x, 0f), Offset(x, size.height), 1f)
            x += step
        }
        var y = 0f
        while (y < size.height) {
            drawLine(grid.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), 1f)
            y += step
        }

        val scanY = scan * size.height
        drawRect(
            color = colors.accent.copy(alpha = 0.06f),
            topLeft = Offset(0f, scanY - 40f),
            size = size.copy(height = 40f)
        )
        drawLine(
            color = colors.accent.copy(alpha = 0.55f),
            start = Offset(0f, scanY),
            end = Offset(size.width, scanY),
            strokeWidth = 2f
        )

        drawCornerBrackets(colors.accent.copy(alpha = 0.8f))
    }
}

private fun DrawScope.drawCornerBrackets(color: Color) {
    val len = 26.dp.toPx()
    val inset = 10.dp.toPx()
    val w = size.width
    val h = size.height
    val sw = 2.dp.toPx()

    drawLine(color, Offset(inset, inset), Offset(inset + len, inset), sw)
    drawLine(color, Offset(inset, inset), Offset(inset, inset + len), sw)

    drawLine(color, Offset(w - inset, inset), Offset(w - inset - len, inset), sw)
    drawLine(color, Offset(w - inset, inset), Offset(w - inset, inset + len), sw)

    drawLine(color, Offset(inset, h - inset), Offset(inset + len, h - inset), sw)
    drawLine(color, Offset(inset, h - inset), Offset(inset, h - inset - len), sw)

    drawLine(color, Offset(w - inset, h - inset), Offset(w - inset - len, h - inset), sw)
    drawLine(color, Offset(w - inset, h - inset), Offset(w - inset, h - inset - len), sw)
}

/** Thin top strip: lock state, mic, model, battery. */
@Composable
private fun StatusStrip(state: JarState, colors: HudColors) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse"
    )

    Row(
        Modifier.fillMaxWidth()
            .background(colors.bgPanel.copy(alpha = 0.85f))
            .border(1.dp, colors.accent.copy(alpha = 0.25f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(7.dp)
                    .background(
                        if (state.locked) colors.amber else colors.accent,
                        CutCornerShape(topStart = 2.dp, bottomEnd = 2.dp)
                    )
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (state.locked) "LOCKED" else "UNLOCKED",
                color = if (state.locked) colors.amber else colors.accent,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(7.dp)
                    .background(
                        if (state.micOn) colors.accent.copy(alpha = pulse) else colors.textDim,
                        CutCornerShape(topStart = 2.dp, bottomEnd = 2.dp)
                    )
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = if (state.micOn) "MIC ON" else "MIC OFF",
                color = colors.textDim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        Text(
            text = state.model,
            color = colors.textDim,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1
        )

        Text(
            text = "BAT ${state.battery}%",
            color = colors.accent,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

/** Slim vertical side rail (not a bottom tab bar). */
@Composable
private fun SideRail(state: JarState, colors: HudColors) {
    val pages = JarPage.entries.filter { it != JarPage.Home }

    Column(
        Modifier.width(50.dp)
            .fillMaxHeight()
            .background(colors.bgPanel.copy(alpha = 0.55f))
            .border(1.dp, colors.accent.copy(alpha = 0.18f))
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        pages.forEach { page ->
            val selected = state.page == page
            val tint = if (page in WhiteIcons) Color.White else colors.accent
            Box(
                Modifier.size(38.dp)
                    .background(
                        if (selected) colors.accent.copy(alpha = 0.14f) else Color.Transparent,
                        CutCornerShape(topStart = 6.dp, bottomEnd = 6.dp)
                    )
                    .border(
                        width = if (selected) 1.dp else 0.dp,
                        color = if (selected) colors.accent.copy(alpha = 0.7f) else Color.Transparent,
                        shape = CutCornerShape(topStart = 6.dp, bottomEnd = 6.dp)
                    )
                    .clickable {
                        state.page = page
                        state.menuOpen = false
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = page.icon,
                    contentDescription = page.label,
                    tint = tint.copy(alpha = if (selected) 1f else 0.72f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/** Radial menu that expands from the round core button at the bottom. */
@Composable
private fun CoreMenu(state: JarState, colors: HudColors) {
    val items = JarPage.entries.filter { it != JarPage.Home }

    Box(
        Modifier.fillMaxSize()
            .background(Color(0xCC020508))
            .clickable { state.menuOpen = false }
    ) {
        val cx = 92.dp
        val cy = 92.dp
        val radius = 128.dp

        items.forEachIndexed { index, page ->
            val angle = Math.toRadians(-90.0 + index * (360.0 / items.size * 0.78)).toFloat()
            val x = cx.value + radius.value * kotlin.math.cos(angle)
            val y = cy.value + radius.value * kotlin.math.sin(angle)

            Column(
                Modifier.padding(start = (x - 22).coerceAtLeast(4.dp).dp, top = (y - 22).coerceAtLeast(4.dp).dp)
                    .size(46.dp)
                    .background(colors.bgPanel, CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp))
                    .border(1.dp, colors.accent.copy(alpha = 0.6f), CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp))
                    .clickable {
                        state.page = page
                        state.menuOpen = false
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = page.icon,
                    contentDescription = page.label,
                    tint = if (page in WhiteIcons) Color.White else colors.accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = page.label.take(4),
                    color = colors.textDim,
                    fontSize = 7.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center
                )
            }
        }

        Text(
            text = "SELECT MODULE",
            color = colors.accent.copy(alpha = 0.7f),
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 2.sp,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
        )
    }
}

/** Home page: hologram area, caption, input bar, radial core button. */
@Composable
private fun HomePage(state: JarState, colors: HudColors) {
    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier.weight(1f)
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            HologramStage(colors)
        }

        if (state.lastReply.isNotEmpty()) {
            Text(
                text = "» ${state.lastReply}",
                color = colors.accent,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .background(colors.bgPanel, CutCornerShape(topStart = 6.dp, bottomEnd = 6.dp))
                    .border(1.dp, colors.accent.copy(alpha = 0.3f), CutCornerShape(topStart = 6.dp, bottomEnd = 6.dp))
                    .padding(8.dp)
            )
        }

        Row(
            Modifier.fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoreButton(colors) { state.menuOpen = !state.menuOpen }

            Spacer(Modifier.width(10.dp))

            Row(
                Modifier.weight(1f)
                    .height(46.dp)
                    .background(colors.bgPanel, CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp))
                    .border(1.dp, colors.accent.copy(alpha = 0.5f), CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.AddCircleOutline,
                    contentDescription = "Attach photo",
                    tint = colors.textDim,
                    modifier = Modifier.size(22.dp).clickable { }
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Type or talk…",
                    color = colors.textDim,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Filled.Mic,
                    contentDescription = "Talk",
                    tint = if (state.micOn) colors.accent else colors.textDim,
                    modifier = Modifier.size(22.dp).clickable { state.micOn = !state.micOn }
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Filled.Send,
                    contentDescription = "Send",
                    tint = colors.accent,
                    modifier = Modifier.size(22.dp).clickable { }
                )
            }
        }
    }
}

/** Round core button with glow ring. */
@Composable
private fun CoreButton(colors: HudColors, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "core")
    val glow by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "glow"
    )

    Box(
        Modifier.size(54.dp)
            .background(colors.accent.copy(alpha = 0.12f), CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp))
            .border(2.dp, colors.accent.copy(alpha = glow), CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(16.dp)
                .background(colors.accent.copy(alpha = 0.9f), CutCornerShape(topStart = 4.dp, bottomEnd = 4.dp))
        )
    }
}

/** Placeholder hologram stage (Stage 3 replaces this with the real hologram). */
@Composable
private fun HologramStage(colors: HudColors) {
    val transition = rememberInfiniteTransition(label = "holo")
    val float by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600), RepeatMode.Reverse),
        label = "float"
    )

    Box(
        Modifier.fillMaxSize()
            .background(colors.bgPanel.copy(alpha = 0.35f))
            .border(1.dp, colors.accent.copy(alpha = 0.35f), CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f + (float - 0.5f) * 14.dp.toPx()
            val r = 62.dp.toPx()
            drawCircle(colors.accent.copy(alpha = 0.12f), radius = r * 1.4f, center = Offset(cx, cy))
            drawCircle(colors.accent.copy(alpha = 0.45f), radius = r, center = Offset(cx, cy), style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            drawLine(
                colors.accent.copy(alpha = 0.5f),
                Offset(cx - r * 0.6f, cy),
                Offset(cx + r * 0.6f, cy),
                3f
            )
            drawRect(
                colors.accent.copy(alpha = 0.08f),
                topLeft = Offset(cx - r, cy - r),
                size = androidx.compose.ui.geometry.Size(r * 2f, r * 2f)
            )
        }
        Text(
            text = "HOLOGRAM",
            color = colors.accent.copy(alpha = 0.8f),
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 3.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)
        )
    }
}

/** Abilities page (static list of capabilities). */
@Composable
private fun AbilitiesPage(colors: HudColors) {
    val items = listOf(
        "Open an app" to "open YouTube",
        "Open settings screens" to "open Wi-Fi settings",
        "Torch, volume, brightness" to "torch on",
        "Wi-Fi, Bluetooth, hotspot, airplane" to "turn on Bluetooth",
        "Call a contact" to "call mom",
        "Time, date, battery" to "what time is it",
        "Music control" to "play next song",
        "Lock or unlock" to "lock the app",
        "Notes" to "note kar lo: buy milk",
        "App builder" to "build an app for notes"
    )

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            "ABILITIES",
            color = colors.accent,
            fontSize = 14.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp
        )
        items.forEach { (title, example) ->
            Column(
                Modifier.fillMaxWidth()
                    .background(colors.bgPanel, CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp))
                    .border(1.dp, colors.accent.copy(alpha = 0.25f), CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp))
                    .padding(10.dp)
            ) {
                Text(title, color = colors.text, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                Text("try: \"$example\"", color = colors.amber, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

/** Builder page (stub; Stage 8 fills this). */
@Composable
private fun BuilderPage(colors: HudColors) {
    StubPage(colors, "BUILDER", "Build an app by voice or text. Plan first, then files, then GitHub Actions build.")
}

/** Notes page (stub; Stage 9 fills this). */
@Composable
private fun NotesPage(colors: HudColors) {
    StubPage(colors, "NOTES", "Voice notes land here. Say \"note kar lo\" to save one.")
}

/** History page (stub; Stage 9 fills this). */
@Composable
private fun HistoryPage(colors: HudColors) {
    StubPage(colors, "HISTORY", "Conversations and commands appear here.")
}

/** Diagnostics page (stub; Stage 10 fills this). */
@Composable
private fun DiagnosticsPage(colors: HudColors) {
    StubPage(colors, "DIAGNOSTICS", "Logs, latency, unlock speed, ad-skips and agent steps.")
}

private fun StubPage(colors: HudColors, title: String, body: String) {
    Column(
        Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            color = colors.accent,
            fontSize = 16.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 3.sp
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = body,
            color = colors.textDim,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center
        )
    }
}

/** Settings page: section headers plus theme picker. */
@Composable
private fun SettingsPage(state: JarState, colors: HudColors) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            "SETTINGS",
            color = colors.accent,
            fontSize = 14.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp
        )

        SectionCard(colors, "GENERAL") {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HudTheme.entries.forEach { theme ->
                    val selected = state.theme == theme
                    Column(
                        Modifier.weight(1f)
                            .background(
                                if (selected) theme.accent.copy(alpha = 0.18f) else colors.bgPanel,
                                CutCornerShape(topStart = 6.dp, bottomEnd = 6.dp)
                            )
                            .border(
                                1.dp,
                                if (selected) theme.accent else colors.accent.copy(alpha = 0.2f),
                                CutCornerShape(topStart = 6.dp, bottomEnd = 6.dp)
                            )
                            .clickable { state.theme = theme }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(Modifier.size(14.dp).background(theme.accent, CutCornerShape(topStart = 3.dp, bottomEnd = 3.dp)))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            theme.label,
                            color = Color.White,
                            fontSize = 7.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        SectionCard(colors, "VOICE") {
            Text("Speaking voice, speed, pitch, mic (Stage 4/10)", color = colors.textDim, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        SectionCard(colors, "AI") {
            Text("Provider keys, Voice AI model, Boss name (Stage 4/10)", color = colors.textDim, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        SectionCard(colors, "HOLOGRAM") {
            Text("Character, color, intensity, size, position (Stage 3)", color = colors.textDim, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        SectionCard(colors, "LOCK") {
            Text("Secret sentence, volume-both gesture, unlock (Stage 5)", color = colors.textDim, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        SectionCard(colors, "PHONE CONTROL") {
            Text("Accessibility, overlay, microphone, camera, contacts (Stage 6)", color = colors.textDim, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        SectionCard(colors, "BUILDER") {
            Text("GitHub token, repo, update (Stage 8)", color = colors.textDim, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        SectionCard(colors, "ABOUT") {
            Text("Jar v1.0", color = colors.text, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Text("Boss: Rajesh Kumar", color = colors.textDim, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun SectionCard(colors: HudColors, title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .background(colors.bgPanel, CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp))
            .border(1.dp, colors.accent.copy(alpha = 0.25f), CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp))
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).background(colors.accent, CutCornerShape(topStart = 2.dp, bottomEnd = 2.dp)))
            Spacer(Modifier.width(6.dp))
            Text(
                title,
                color = colors.accent,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/** Minimal HUD theme wrapper. */
@Composable
fun JarHudTheme(colors: HudColors, content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = colors.accent,
        secondary = colors.amber,
        background = colors.bg,
        surface = colors.bgPanel,
        onBackground = colors.text,
        onSurface = colors.text
    )
    val typography = Typography(
        bodyLarge = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace),
        bodyMedium = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace),
        labelLarge = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace)
    )
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
