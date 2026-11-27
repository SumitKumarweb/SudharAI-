package com.sudharai.app.ui.launch

import com.sudharai.app.core.tr
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sudharai.app.AppContainer
import com.sudharai.app.BuildConfig
import com.sudharai.app.data.remote.AppConfigDto
import com.sudharai.app.data.remote.AppError
import com.sudharai.app.data.remote.apiCall
import com.sudharai.app.data.remote.appError
import com.sudharai.app.ui.components.MessageState
import com.sudharai.app.ui.theme.Body
import com.sudharai.app.ui.theme.Brand
import com.sudharai.app.ui.theme.Display
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

enum class StartDestination { LOGIN, ONBOARDING, DIAGNOSTIC, HOME }

sealed interface LaunchState {
    data class WakingServer(val attempt: Int) : LaunchState
    data object NoInternet : LaunchState
    data class Maintenance(val message: String, val eta: String?) : LaunchState
    data class ForceUpdate(val title: String, val body: String, val url: String) : LaunchState
    data class Ready(val destination: StartDestination, val softUpdateUrl: String?) : LaunchState
}

/**
 * Startup order (PRD §4.1): wake Render (/api/health) -> /api/app/config ->
 * Maintenance -> Force update -> Soft update -> session routing.
 * The animated splash stays at least ~2s so it never just flickers.
 */
class LaunchViewModel(private val c: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow<LaunchState>(LaunchState.WakingServer(0))
    val state: StateFlow<LaunchState> = _state
    var config: AppConfigDto? = null; private set

    init { start() }

    fun start() {
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            suspend fun finish(s: LaunchState) {
                val wait = 2100 - (System.currentTimeMillis() - startedAt)
                if (wait > 0) delay(wait)
                _state.value = s
            }
            _state.value = LaunchState.WakingServer(0)
            if (!BuildConfig.DEMO_MODE && !c.connectivity.isOnline()) { finish(LaunchState.NoInternet); return@launch }
            var attempt = 0
            while (true) {
                val ok = apiCall { c.api.health() }.isSuccess
                if (ok) break
                attempt++
                _state.value = LaunchState.WakingServer(attempt)
                if (attempt >= 8 || (!BuildConfig.DEMO_MODE && !c.connectivity.isOnline())) { finish(LaunchState.NoInternet); return@launch }
                delay(minOf(2000L * attempt, 8000L))
            }
            val cfg = apiCall { c.api.config() }.getOrElse { finish(LaunchState.NoInternet); return@launch }
            config = cfg
            val version = BuildConfig.VERSION_CODE
            val url = cfg.updateUrl ?: "https://play.google.com/store/apps/details?id=${BuildConfig.APPLICATION_ID}"
            when {
                cfg.maintenanceMode -> {
                    finish(LaunchState.Maintenance(cfg.maintenanceMessage ?: tr("Server maintenance chal raha hai. Thodi der me wapas aao!", "Server maintenance is going on. Please come back in a while!"), cfg.estimatedEta)); return@launch
                }
                version < cfg.minSupportedVersionCode -> {
                    finish(LaunchState.ForceUpdate(
                        cfg.forceUpdateTitle ?: "Critical Update Required",
                        cfg.forceUpdateBody ?: tr("SudharAI ka naya version available hai. Continue karne ke liye update karo.", "A new version of SudharAI is available. Update to continue."), url,
                    )); return@launch
                }
            }
            val soft = if (version < cfg.latestVersionCode) url else null
            finish(LaunchState.Ready(resolveDestination(), soft))
        }
    }

    private suspend fun resolveDestination(): StartDestination {
        if (!c.session.isLoggedIn()) return StartDestination.LOGIN
        val user = c.auth.refreshMe().getOrElse { e ->
            return when (e.appError) {
                is AppError.SessionMoved, is AppError.Blocked -> { c.auth.wipeLocal(); StartDestination.LOGIN }
                else -> c.session.currentUser()?.let { if (it.onboarded) StartDestination.HOME else StartDestination.ONBOARDING }
                    ?: StartDestination.LOGIN
            }
        }
        c.billing.restorePending()
        return when {
            !user.onboarded -> StartDestination.ONBOARDING
            !user.diagnosticCompleted -> StartDestination.DIAGNOSTIC
            else -> StartDestination.HOME
        }
    }
}

@Composable
fun LaunchScreen(vm: LaunchViewModel, onReady: (StartDestination, String?) -> Unit, onOpenOffline: () -> Unit) {
    val state by vm.state.collectAsState()
    val ctx = LocalContext.current
    LaunchedEffect(state) { (state as? LaunchState.Ready)?.let { onReady(it.destination, it.softUpdateUrl) } }
    when (val s = state) {
        is LaunchState.WakingServer -> AnimatedSplash(
            if (s.attempt == 0) tr("Tip: Time Trap = target se 40% zyada time lagna", "Tip: Time Trap = taking 40% more than the target time") else tr("Server jag raha hai, thoda ruko… (${s.attempt})", "Waking up the server, please wait… (${s.attempt})"),
        )
        is LaunchState.Ready -> AnimatedSplash(tr("Chalo shuru karte hain!", "Let's get started!"))
        LaunchState.NoInternet -> MessageState(
            title = tr("Internet nahi mila", "No internet"),
            body = tr("Connection check karke retry karo — ya saved practice offline kholo.", "Check your connection and retry — or open saved practice offline."),
            icon = Icons.Outlined.WifiOff,
            primary = "Retry Connection" to { vm.start() },
            secondary = "Open Offline Saved Practice" to onOpenOffline,
        )
        is LaunchState.Maintenance -> MessageState(
            title = tr("Maintenance chal raha hai", "Under maintenance"),
            body = s.message + (s.eta?.let { "\n\nWapas: ${formatEta(it)}" } ?: ""),
            icon = Icons.Outlined.Build,
            primary = "Check Again" to { vm.start() },
        )
        is LaunchState.ForceUpdate -> MessageState(
            title = s.title, body = s.body, icon = Icons.Outlined.SystemUpdate,
            primary = "Update Now" to {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            },
        )
    }
}

private fun formatEta(iso: String): String = runCatching {
    java.time.format.DateTimeFormatter.ofPattern("d MMM, h:mm a")
        .withZone(java.time.ZoneId.of("Asia/Kolkata")).format(java.time.Instant.parse(iso))
}.getOrDefault(iso)

private val S_PATH = "M66,38 C62,33 46,32 44,41 C42,50 66,50 64,62 C62,72 46,72 41,66"
private val CHECK_PATH = "M58,74 L65,81 L79,64"

private data class Glyph(val ch: String, val x: Float, val sizeSp: Int, val durMs: Int, val delayMs: Int, val accent: Boolean)

private val GLYPHS = listOf(
    Glyph("π", .10f, 30, 9000, 0, true), Glyph("√x", .26f, 22, 11000, 1500, false), Glyph("%", .44f, 34, 8000, 600, false),
    Glyph("+2", .62f, 24, 10000, 2400, true), Glyph("A→B", .78f, 18, 12000, 900, false), Glyph("x³", .18f, 26, 10000, 4000, false),
    Glyph("✓", .70f, 30, 9000, 3200, true), Glyph("−½", .36f, 20, 12000, 5000, false), Glyph("sin θ", .54f, 18, 11000, 6000, false),
    Glyph("30s", .86f, 20, 10000, 4600, true),
)

/** Notebook-page splash: grid paper, margin line, floating exam symbols, self-drawing logo, highlighter swipe. */
@Composable
fun AnimatedSplash(tip: String) {
    val sPath = remember { PathParser().parsePathString(S_PATH).toPath() }
    val checkPath = remember { PathParser().parsePathString(CHECK_PATH).toPath() }
    val drawS = remember { Animatable(0f) }
    val drawCheck = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.4f) }
    val textIn = remember { Animatable(0f) }
    val sweep = remember { Animatable(0f) }
    val bar = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { logoScale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow)) }
        launch { delay(300); drawS.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
        launch { delay(1050); drawCheck.animateTo(1f, tween(500, easing = FastOutSlowInEasing)) }
        launch { delay(450); textIn.animateTo(1f, tween(600)) }
        launch { delay(1000); sweep.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
        launch { bar.animateTo(1f, tween(2100, easing = LinearOutSlowInEasing)) }
    }
    val infinite = rememberInfiniteTransition(label = "glyphs")
    val clock by infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(60_000, easing = LinearEasing)), label = "clock")

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Brand.Ink).semantics { contentDescription = "SudharAI loading" }
            .drawBehind {
                val step = 26.dp.toPx(); val line = Color(0x0DFFF8EC)
                var x = 0f; while (x < size.width) { drawLine(line, Offset(x, 0f), Offset(x, size.height), 1f); x += step }
                var y = 0f; while (y < size.height) { drawLine(line, Offset(0f, y), Offset(size.width, y), 1f); y += step }
                drawLine(Brand.MarginRed, Offset(38.dp.toPx(), 0f), Offset(38.dp.toPx(), size.height), 2.dp.toPx())
            },
    ) {
        val h = maxHeight.value
        // floating symbols
        GLYPHS.forEach { g ->
            val t = (((clock * 60_000f) - g.delayMs) / g.durMs).let { it - kotlin.math.floor(it) }
            val alpha = when { t < .15f -> t / .15f * .55f; t > .8f -> (1f - t) / .2f * .55f; else -> .55f }
            Text(
                g.ch, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = g.sizeSp.sp,
                color = if (g.accent) Brand.Marigold else Brand.Cream,
                modifier = Modifier.align(Alignment.BottomStart)
                    .offset(x = maxWidth * g.x, y = (-(t * (h + 80)) + 40).dp)
                    .graphicsLayer { rotationZ = t * 25f }
                    .alpha(alpha),
            )
        }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.scale(logoScale.value).size(104.dp).shadow(24.dp, RoundedCornerShape(30.dp))
                    .background(Brand.Marigold, RoundedCornerShape(30.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(78.dp)) {
                    val k = size.width / 108f
                    scale(k, k, pivot = Offset.Zero) {
                        drawPartial(sPath, drawS.value, Brand.Ink, 8f)
                        drawPartial(checkPath, drawCheck.value, Brand.Cream, 7f)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                buildAnnotatedString { append("Sudhar"); withStyle(SpanStyle(color = Brand.Marigold)) { append("AI") } },
                fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 44.sp, color = Brand.Cream,
                modifier = Modifier.alpha(textIn.value).offset(y = ((1f - textIn.value) * 14).dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.alpha(textIn.value)) {
                Text("Galti pakdo. ", fontFamily = Body, fontSize = 16.sp, color = Brand.Cream.copy(alpha = .85f))
                Text(
                    "Score sudharo.", fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Brand.Cream,
                    modifier = Modifier.drawBehind {
                        drawRect(Brand.Marigold, Offset(0f, size.height * .74f), Size(size.width * sweep.value, size.height * .2f))
                    },
                )
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).padding(start = 44.dp, end = 44.dp, bottom = 52.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().height(4.dp).background(Brand.Cream.copy(alpha = .12f), RoundedCornerShape(4.dp))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(bar.value).background(Brand.Marigold, RoundedCornerShape(4.dp)))
            }
            Spacer(Modifier.height(10.dp))
            Text(tip, fontFamily = Body, fontSize = 12.sp, color = Brand.Cream.copy(alpha = .65f), style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPartial(path: Path, progress: Float, color: Color, width: Float) {
    if (progress <= 0f) return
    val pm = PathMeasure().apply { setPath(path, false) }
    val seg = Path()
    pm.getSegment(0f, pm.length * progress, seg, true)
    drawPath(seg, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
