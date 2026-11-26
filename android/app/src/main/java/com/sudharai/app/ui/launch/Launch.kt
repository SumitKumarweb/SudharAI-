package com.sudharai.app.ui.launch

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import com.sudharai.app.ui.theme.SColors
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
 */
class LaunchViewModel(private val c: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow<LaunchState>(LaunchState.WakingServer(0))
    val state: StateFlow<LaunchState> = _state
    var config: AppConfigDto? = null; private set

    init { start() }

    fun start() {
        viewModelScope.launch {
            if (!BuildConfig.DEMO_MODE && !c.connectivity.isOnline()) { _state.value = LaunchState.NoInternet; return@launch }
            // Render free tier can take ~30-50s to spin up; poll with backoff for ~60s.
            var attempt = 0
            while (true) {
                _state.value = LaunchState.WakingServer(attempt)
                val ok = apiCall { c.api.health() }.isSuccess
                if (ok) break
                attempt++
                if (attempt >= 8 || (!BuildConfig.DEMO_MODE && !c.connectivity.isOnline())) { _state.value = LaunchState.NoInternet; return@launch }
                delay(minOf(2000L * attempt, 8000L))
            }
            val cfg = apiCall { c.api.config() }.getOrElse { _state.value = LaunchState.NoInternet; return@launch }
            config = cfg
            val version = BuildConfig.VERSION_CODE
            val url = cfg.updateUrl ?: "https://play.google.com/store/apps/details?id=${BuildConfig.APPLICATION_ID}"
            when {
                cfg.maintenanceMode -> {
                    _state.value = LaunchState.Maintenance(
                        cfg.maintenanceMessage ?: "Server maintenance chal raha hai. Thodi der me wapas aao!", cfg.estimatedEta,
                    ); return@launch
                }
                version < cfg.minSupportedVersionCode -> {
                    _state.value = LaunchState.ForceUpdate(
                        cfg.forceUpdateTitle ?: "Critical Update Required",
                        cfg.forceUpdateBody ?: "SudharAI ka naya version available hai. Continue karne ke liye update karo.",
                        url,
                    ); return@launch
                }
            }
            val soft = if (version < cfg.latestVersionCode) url else null
            _state.value = LaunchState.Ready(resolveDestination(), soft)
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
fun LaunchScreen(
    vm: LaunchViewModel,
    onReady: (StartDestination, String?) -> Unit,
    onOpenOffline: () -> Unit,
) {
    val state by vm.state.collectAsState()
    val ctx = LocalContext.current
    LaunchedEffect(state) {
        (state as? LaunchState.Ready)?.let { onReady(it.destination, it.softUpdateUrl) }
    }
    when (val s = state) {
        is LaunchState.WakingServer, is LaunchState.Ready -> ColdStartSkeleton((s as? LaunchState.WakingServer)?.attempt ?: 0)
        LaunchState.NoInternet -> MessageState(
            title = "No Internet",
            body = "Connection nahi mil raha. Retry karo, ya saved practice offline kholo.",
            icon = Icons.Outlined.WifiOff,
            primary = "Retry Connection" to { vm.start() },
            secondary = "Open Offline Saved Practice" to onOpenOffline,
        )
        is LaunchState.Maintenance -> MessageState(
            title = "Maintenance Chal Raha Hai",
            body = s.message + (s.eta?.let { "\n\nExpected back: ${formatEta(it)}" } ?: ""),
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
    val instant = java.time.Instant.parse(iso)
    java.time.format.DateTimeFormatter.ofPattern("d MMM, h:mm a")
        .withZone(java.time.ZoneId.of("Asia/Kolkata")).format(instant)
}.getOrDefault(iso)

@Composable
private fun ColdStartSkeleton(attempt: Int) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("SudharAI", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = SColors.Blue)
        Spacer(Modifier.height(6.dp))
        Text("Error-to-Selection Engine", color = SColors.TextMuted)
        Spacer(Modifier.height(32.dp))
        repeat(3) {
            Surface(color = SColors.Card, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth().height(56.dp).padding(vertical = 4.dp)) {}
        }
        Spacer(Modifier.height(24.dp))
        LinearProgressIndicator(Modifier.fillMaxWidth(0.6f), color = SColors.Blue, trackColor = SColors.Border)
        Spacer(Modifier.height(12.dp))
        Text(
            if (attempt == 0) "Preparing your study sheet..." else "Server jag raha hai, thoda ruko... ($attempt)",
            color = SColors.TextMuted,
        )
    }
}
