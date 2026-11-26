package com.sudharai.app.ui.profile

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sudharai.app.AppContainer
import com.sudharai.app.BuildConfig
import com.sudharai.app.billing.BillingState
import com.sudharai.app.billing.ProPlan
import com.sudharai.app.core.Exams
import com.sudharai.app.data.remote.UserDto
import com.sudharai.app.data.remote.appError
import com.sudharai.app.ui.components.*
import com.sudharai.app.ui.theme.SColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class ProfileViewModel(private val c: AppContainer) : ViewModel() {
    val user: StateFlow<UserDto?> = MutableStateFlow<UserDto?>(null).also { f ->
        viewModelScope.launch { c.session.userFlow.collect { f.value = it } }
    }
    val plans = MutableStateFlow<List<ProPlan>>(emptyList())
    val billing: StateFlow<BillingState> get() = c.billing.state
    val message = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch { c.auth.refreshMe() }
        viewModelScope.launch { plans.value = c.billing.loadPlans() }
        c.billing.onEntitlementChanged = { viewModelScope.launch { c.auth.refreshMe() } }
    }

    fun buy(activity: Activity, plan: ProPlan) = c.billing.buy(activity, plan)
    fun dismissBilling() = c.billing.resetState()

    fun logout(onDone: () -> Unit) = viewModelScope.launch { c.auth.logout(); onDone() }

    val isDemo = c.demoApi != null
    fun resetDemo() = viewModelScope.launch {
        c.demoApi?.reset()
        c.db.studyDao().clearAllProgress(); c.db.studyDao().clearCache()
        c.auth.refreshMe()
        message.value = "Demo data reset: Free plan, 0 attempts, diagnostic dobara de sakte ho."
    }

    fun deleteAccount(onDone: () -> Unit) = viewModelScope.launch {
        c.auth.deleteAccount().onSuccess { onDone() }.onFailure { message.value = it.appError.userMessage }
    }
}

@Composable
fun ProfileScreen(vm: ProfileViewModel, onLoggedOut: () -> Unit) {
    val user by vm.user.collectAsState()
    val plans by vm.plans.collectAsState()
    val billing by vm.billing.collectAsState()
    val message by vm.message.collectAsState()
    val ctx = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    val webBase = BuildConfig.BASE_URL.trimEnd('/')
    fun open(path: String) = ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$webBase$path")))

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Profile", style = MaterialTheme.typography.headlineSmall)
        val u = user
        if (u == null) { LinearProgressIndicator(Modifier.fillMaxWidth()); return@Column }

        SheetCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(u.name, style = MaterialTheme.typography.titleLarge)
                    Text(u.email, color = SColors.TextMuted)
                    Text("${Exams.label(u.targetExam)} • ${u.examDate ?: "-"}", color = SColors.TextMuted)
                }
                if (u.isPro) Chip("PRO", SColors.Emerald, SColors.EmeraldSoft) else Chip("FREE", SColors.TextMuted, SColors.Card)
            }
            if (u.isPro) u.proExpiresAt?.let { Text("Valid till ${it.take(10)}", color = SColors.Emerald, style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.height(12.dp))
            Row {
                Stat("Accuracy", u.overallAccuracy?.let { "${it}%" } ?: "-", Modifier.weight(1f))
                Stat("Streak", "${u.streakDays} days", Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Text("Photo doubts aaj: ${u.doubtsUsedToday} / ${u.dailyDoubtLimit}", color = SColors.TextMuted)
            Spacer(Modifier.height(4.dp))
            ProgressBar(u.doubtsUsedToday.toFloat() / u.dailyDoubtLimit.coerceAtLeast(1),
                if (u.doubtsUsedToday >= u.dailyDoubtLimit) SColors.Red else SColors.Blue)
        }

        if (!u.isPro) {
            SheetCard(background = SColors.BlueSoft, border = SColors.Blue) {
                Text("Upgrade to Pro Pass", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                listOf(
                    "30 photo doubts / day (free: 3)",
                    "Unlimited PYQ-Twin drills & AI mocks",
                    "Full error classification on every test",
                    "Unlimited re-diagnostics + monthly CA PDFs",
                ).forEach { Text("✓ $it", modifier = Modifier.padding(vertical = 2.dp)) }
                Spacer(Modifier.height(10.dp))
                if (plans.isEmpty()) Text("Plans load ho rahe hain (Play Store se)...", color = SColors.TextMuted)
                plans.forEach { p ->
                    Surface(
                        shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, SColors.Blue),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            .clickable(enabled = billing !is BillingState.Working) { (ctx as? Activity)?.let { vm.buy(it, p) } },
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(p.title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Text(p.price, color = SColors.Blue, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (billing is BillingState.Working) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }

        SheetCard {
            Row2(Icons.Outlined.Policy, "Privacy Policy") { open("/privacy") }
            Row2(Icons.Outlined.Description, "Terms of Service") { open("/terms") }
            Row2(Icons.Outlined.DeleteForever, "Delete Account") { confirmDelete = true }
            if (vm.isDemo) Row2(Icons.Outlined.RestartAlt, "Reset demo data (testing)") { vm.resetDemo() }
            Row2(Icons.AutoMirrored.Outlined.Logout, "Logout") { vm.logout(onLoggedOut) }
        }
        message?.let { Text(it, color = if (it.startsWith("Demo")) SColors.Emerald else SColors.Red) }
        Text("v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = SColors.TextMuted, style = MaterialTheme.typography.bodySmall)
    }

    when (val b = billing) {
        is BillingState.Success -> AlertDialog(
            onDismissRequest = vm::dismissBilling,
            title = { Text("Pro Pass active! 🎉") },
            text = { Text("Ab aapko 30 doubts/day aur unlimited drills milenge." + (b.expiresAt?.let { "\nValid till ${it.take(10)}" } ?: "")) },
            confirmButton = { TextButton(onClick = vm::dismissBilling) { Text("OK") } },
        )
        is BillingState.Failed -> AlertDialog(
            onDismissRequest = vm::dismissBilling,
            title = { Text("Payment") }, text = { Text(b.message) },
            confirmButton = { TextButton(onClick = vm::dismissBilling) { Text("OK") } },
        )
        else -> {}
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Account delete karein?") },
        text = { Text("Aapka profile, attempts aur doubts history permanently delete ho jayegi. Ye undo nahi hota. Active Play subscription Play Store se alag se cancel karni hogi.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteAccount(onLoggedOut) }) { Text("Delete", color = SColors.Red) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = SColors.Blue)
        Text(label, color = SColors.TextMuted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Row2(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = SColors.TextMuted); Spacer(Modifier.width(12.dp)); Text(label)
    }
}
