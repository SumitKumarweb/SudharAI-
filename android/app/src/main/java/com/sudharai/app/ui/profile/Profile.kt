package com.sudharai.app.ui.profile

import com.sudharai.app.core.tr
import com.sudharai.app.core.AppLang
import com.sudharai.app.core.Lang
import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import com.sudharai.app.AppContainer
import com.sudharai.app.BuildConfig
import com.sudharai.app.billing.BillingState
import com.sudharai.app.billing.ProPlan
import com.sudharai.app.core.Exams
import com.sudharai.app.core.Gamification
import com.sudharai.app.data.local.AppSettings
import com.sudharai.app.data.local.ThemePref
import com.sudharai.app.data.remote.ProfileStatsDto
import com.sudharai.app.data.remote.UserDto
import com.sudharai.app.data.remote.appError
import com.sudharai.app.sync.Reminders
import com.sudharai.app.ui.components.*
import com.sudharai.app.ui.theme.AppTheme
import com.sudharai.app.ui.theme.Brand
import com.sudharai.app.ui.theme.Display
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfileViewModel(private val c: AppContainer) : ViewModel() {
    val user: StateFlow<UserDto?> = c.session.userFlow.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val settings: StateFlow<AppSettings> = c.settings.flow.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val stats = MutableStateFlow<ProfileStatsDto?>(null)
    val plans = MutableStateFlow<List<ProPlan>>(emptyList())
    val billing: StateFlow<BillingState> get() = c.billing.state
    val message = MutableStateFlow<String?>(null)
    val isDemo = c.demoApi != null

    init {
        viewModelScope.launch { plans.value = c.billing.loadPlans() }
        c.billing.onEntitlementChanged = { refresh() }
    }

    fun refresh() {
        viewModelScope.launch { c.auth.refreshMe() }
        viewModelScope.launch { c.study.profileStats().onSuccess { stats.value = it } }
    }

    fun buy(activity: Activity, plan: ProPlan) = c.billing.buy(activity, plan)
    fun dismissBilling() = c.billing.resetState()
    fun logout(onDone: () -> Unit) = viewModelScope.launch { c.auth.logout(); onDone() }
    fun deleteAccount(onDone: () -> Unit) = viewModelScope.launch {
        c.auth.deleteAccount().onSuccess { onDone() }.onFailure { message.value = it.appError.userMessage }
    }

    fun setTheme(t: ThemePref) = viewModelScope.launch { c.settings.setTheme(t) }
    fun setLanguage(l: AppLang) { Lang.current = l; viewModelScope.launch { c.settings.setLanguage(l) } }
    fun setStudyReminder(on: Boolean) = viewModelScope.launch { c.settings.setStudyReminder(on) }
    fun setReminderTime(h: Int, m: Int) = viewModelScope.launch { c.settings.setReminderTime(h, m) }
    fun setCaAlerts(on: Boolean) = viewModelScope.launch { c.settings.setCaAlerts(on) }
    fun setStreak(on: Boolean) = viewModelScope.launch { c.settings.setStreakReminder(on) }
    fun setMockTips(on: Boolean) = viewModelScope.launch { c.settings.setMockTips(on) }

    fun resetDemo() = viewModelScope.launch {
        c.demoApi?.reset()
        c.db.studyDao().clearAllProgress(); c.db.studyDao().clearCache()
        c.auth.refreshMe()
        stats.value = null; refresh()
        message.value = tr("Demo data reset: Free plan, 0 attempts, diagnostic dobara de sakte ho.", "Demo data reset: Free plan, 0 attempts, you can retake the diagnostic.")
    }
}

private fun badgeIcon(name: String): ImageVector = when (name) {
    "flame" -> Icons.Outlined.LocalFireDepartment
    "trophy" -> Icons.Outlined.EmojiEvents
    "bolt" -> Icons.Outlined.Bolt
    "flag" -> Icons.Outlined.Flag
    "target" -> Icons.Outlined.TrackChanges
    "crown" -> Icons.Outlined.WorkspacePremium
    "check" -> Icons.Outlined.DoneAll
    else -> Icons.Outlined.Star
}

@Composable
fun ProfileScreen(vm: ProfileViewModel, onSettings: () -> Unit, onNotifications: () -> Unit, onLoggedOut: () -> Unit) {
    val c = AppTheme.colors
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    val user by vm.user.collectAsState()
    val stats by vm.stats.collectAsState()
    val plans by vm.plans.collectAsState()
    val billing by vm.billing.collectAsState()
    val ctx = LocalContext.current
    var showPlans by remember { mutableStateOf(false) }
    val u = user ?: run { ProfileSkeleton(); return }
    val lvl = stats?.level ?: Gamification.levelFor(u.xp)

    Column(Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).background(c.priSoft, CircleShape), contentAlignment = Alignment.Center) {
                Text(u.name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.uppercase(), fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = c.hlText)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(u.name, style = MaterialTheme.typography.headlineSmall, color = c.text)
                Text("${Exams.label(u.targetExam)} · Lv ${lvl.level} ${Gamification.levelTitle(lvl.level)}", style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            IconSquareButton(Icons.Outlined.Settings, "Settings", onSettings)
        }

        // Plan card
        Surface(shape = RoundedCornerShape(20.dp), color = c.hero, border = BorderStroke(1.dp, c.heroBorder), modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.background(Brush.radialGradient(listOf(Brand.Marigold.copy(alpha = .25f), Color.Transparent), radius = 500f, center = androidx.compose.ui.geometry.Offset(Float.POSITIVE_INFINITY, 0f))).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.WorkspacePremium, null, tint = Brand.Marigold, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (u.isPro) "Pro Pass active" else "Free plan", color = Brand.Cream, fontWeight = FontWeight.Bold)
                    Text(
                        if (u.isPro) "Valid till ${u.proExpiresAt?.take(10) ?: "—"} · 30 doubts/day" else "3 doubts/day · 10 practice Qs/day · 10 chats",
                        color = Brand.Cream.copy(alpha = .8f), style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (!u.isPro) Button(
                    onClick = { showPlans = true }, shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Brand.Marigold, contentColor = Brand.Ink),
                    enabled = billing !is BillingState.Working,
                ) { Text("Go Pro", fontWeight = FontWeight.Bold) }
            }
        }

        // Level
        SheetCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Level ${lvl.level}", fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = c.text)
                Spacer(Modifier.width(8.dp))
                Pill(Gamification.levelTitle(lvl.level), c.hlText, c.priSoft)
                Spacer(Modifier.weight(1f))
                Text("${lvl.xp} XP", style = MaterialTheme.typography.titleSmall, color = c.hlText)
            }
            ProgressBar(lvl.progress, c.hl, Modifier.padding(top = 10.dp, bottom = 6.dp))
            Text(tr("Level ${lvl.level + 1} ke liye ${lvl.nextLevelXp - lvl.xp} XP aur · sahi jawab = +10 XP", "${lvl.nextLevelXp - lvl.xp} XP more for Level ${lvl.level + 1} · correct answer = +10 XP"), style = MaterialTheme.typography.bodySmall, color = c.muted)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Accuracy", (stats?.accuracy ?: u.overallAccuracy)?.let { "${it.toInt()}%" } ?: "—", "overall", c.em, Modifier.weight(1f))
            StatTile("Questions", "${stats?.solved ?: 0}", "solved", c.text, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Total study", formatDuration(stats?.totalStudySec ?: 0), "since joining", c.hlText, Modifier.weight(1f))
            StatTile("Best streak", "${stats?.bestStreak ?: u.streakDays}", "days", c.am, Modifier.weight(1f))
        }

        // Badges
        if (stats == null) { SkeletonBlock(140.dp); SkeletonBlock(170.dp); SkeletonBlock(150.dp) }
        stats?.let { st ->
            SheetCard {
                Row { Text("Badges", style = MaterialTheme.typography.titleMedium, color = c.text, modifier = Modifier.weight(1f)); Text("${st.badges.count { it.unlocked }} / ${st.badges.size} unlocked", style = MaterialTheme.typography.bodySmall, color = c.muted) }
                Spacer(Modifier.height(12.dp))
                st.badges.chunked(4).forEach { row ->
                    Row(Modifier.padding(bottom = 10.dp)) {
                        row.forEachIndexed { i, b ->
                            val (tint, bg) = when (i % 4) { 0 -> c.am to c.amSoft; 1 -> c.hlText to c.priSoft; 2 -> c.pl to c.plSoft; else -> c.em to c.emSoft }
                            Column(Modifier.weight(1f).alpha(if (b.unlocked) 1f else .45f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier.size(52.dp).rotate(if (b.unlocked) listOf(-6f, 4f, -3f, 5f)[i % 4] else 0f)
                                        .background(if (b.unlocked) bg else c.surf2, RoundedCornerShape(18.dp)),
                                    contentAlignment = Alignment.Center,
                                ) { Icon(badgeIcon(b.icon), b.label, tint = if (b.unlocked) tint else c.muted, modifier = Modifier.size(24.dp)) }
                                Spacer(Modifier.height(6.dp))
                                Text(b.label, style = MaterialTheme.typography.labelMedium, color = c.text, textAlign = TextAlign.Center, maxLines = 2)
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            // Weekly study chart
            SheetCard {
                Row { Text(tr("Study time · is hafte", "Study time · this week"), style = MaterialTheme.typography.titleMedium, color = c.text, modifier = Modifier.weight(1f)); Text("Total ${formatDuration(st.weekStudy.sumOf { it.seconds })}", style = MaterialTheme.typography.bodySmall, color = c.muted) }
                Spacer(Modifier.height(14.dp))
                val max = (st.weekStudy.maxOfOrNull { it.seconds } ?: 1).coerceAtLeast(1)
                Row(Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    st.weekStudy.forEachIndexed { i, d ->
                        val last = i == st.weekStudy.lastIndex
                        Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                            Text(if (d.seconds > 0) formatDuration(d.seconds) else "", fontSize = 9.sp, color = c.muted, maxLines = 1)
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.widthIn(max = 30.dp).fillMaxWidth().height((86 * d.seconds / max).coerceAtLeast(3).dp).background(if (last) c.hl else c.priSoft, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp)))
                            Spacer(Modifier.height(6.dp))
                            Text(d.label, fontSize = 11.sp, color = if (last) c.text else c.muted, fontWeight = if (last) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }

            SheetCard {
                Text("Subject accuracy", style = MaterialTheme.typography.titleMedium, color = c.text)
                Spacer(Modifier.height(12.dp))
                st.subjectAccuracy.forEach { s ->
                    val f = (s.accuracy / 100).toFloat()
                    val col = if (s.attempted == 0) c.muted else if (f < .6f) c.am else if (f < .75f) c.hlText else c.em
                    Row { Text(s.subject, style = MaterialTheme.typography.bodyMedium, color = c.text, modifier = Modifier.weight(1f)); Text(if (s.attempted == 0) "—" else "${s.accuracy.toInt()}%", fontWeight = FontWeight.Bold, color = c.text) }
                    ProgressBar(f, col, Modifier.padding(top = 5.dp, bottom = 12.dp))
                }
            }
        } ?: LinearProgressIndicator(Modifier.fillMaxWidth(), color = c.hl)

        SheetCard(padding = 0.dp) {
            MenuRow(Icons.Outlined.Settings, "Settings", c.text, onSettings)
            HorizontalDivider(color = c.border)
            MenuRow(Icons.Outlined.Notifications, "Notifications", c.text, onNotifications)
            HorizontalDivider(color = c.border)
            MenuRow(Icons.AutoMirrored.Outlined.HelpOutline, "Help & support", c.text) {
                ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:support@sudharai.com?subject=SudharAI%20help")))
            }
            HorizontalDivider(color = c.border)
            MenuRow(Icons.AutoMirrored.Outlined.Logout, "Logout", c.red) { vm.logout(onLoggedOut) }
        }
        Text("SudharAI v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }

    if (showPlans) PlansDialog(plans, onDismiss = { showPlans = false }) { p ->
        showPlans = false
        (ctx as? Activity)?.let { vm.buy(it, p) }
    }
    BillingDialogs(billing, vm::dismissBilling)
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    val c = AppTheme.colors
    Surface(onClick = onClick, color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(label, color = color, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = c.muted)
        }
    }
}

@Composable
private fun PlansDialog(plans: List<ProPlan>, onDismiss: () -> Unit, onPick: (ProPlan) -> Unit) {
    val c = AppTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = c.surf,
        title = { Text("Upgrade to Pro Pass", color = c.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("30 photo doubts / day (free: 3)", "Unlimited doubt chat", "Unlimited PYQ-Twin drills & AI mocks", "Full error classification on every test").forEach {
                    Row { Icon(Icons.Outlined.Check, null, tint = c.em, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(it, color = c.text, style = MaterialTheme.typography.bodyMedium) }
                }
                Spacer(Modifier.height(6.dp))
                if (plans.isEmpty()) Text(tr("Plans Play Store se load ho rahe hain…", "Loading plans from the Play Store…"), color = c.muted)
                plans.forEach { p ->
                    Surface(onClick = { onPick(p) }, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.5.dp, c.priBtn), color = c.surf) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(p.title, color = c.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text(p.price, color = c.hlText, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Baad me", "Later"), color = c.muted) } },
    )
}

@Composable
private fun BillingDialogs(billing: BillingState, dismiss: () -> Unit) {
    val c = AppTheme.colors
    when (billing) {
        is BillingState.Success -> AlertDialog(
            onDismissRequest = dismiss, containerColor = c.surf,
            title = { Text("Pro Pass active!", color = c.text) },
            text = { Text(tr("Ab 30 doubts/day, unlimited chat aur drills milenge.", "You now get 30 doubts/day, unlimited chat and drills.") + (billing.expiresAt?.let { "\nValid till ${it.take(10)}" } ?: ""), color = c.text) },
            confirmButton = { TextButton(onClick = dismiss) { Text(tr("Shabaash!", "Well done!"), color = c.hlText) } },
        )
        is BillingState.Failed -> AlertDialog(
            onDismissRequest = dismiss, containerColor = c.surf,
            title = { Text("Payment", color = c.text) }, text = { Text(billing.message, color = c.text) },
            confirmButton = { TextButton(onClick = dismiss) { Text("OK", color = c.hlText) } },
        )
        else -> {}
    }
}

// ---------------- Settings ----------------

@Composable
fun SettingsScreen(vm: ProfileViewModel, onBack: () -> Unit, onLoggedOut: () -> Unit) {
    val c = AppTheme.colors
    val s by vm.settings.collectAsState()
    val user by vm.user.collectAsState()
    val message by vm.message.collectAsState()
    val ctx = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var canNotify by remember { mutableStateOf(Reminders.canPost(ctx)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = it }
    val web = BuildConfig.BASE_URL.trimEnd('/')
    fun open(path: String) = ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$web$path")))
    fun ensurePermission() { if (!canNotify && Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS) }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        BackHeader("Settings", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Column {
                SectionLabel("Appearance")
                SheetCard {
                    Segmented(
                        listOf(ThemePref.SYSTEM to "System", ThemePref.LIGHT to "Light", ThemePref.DARK to "Dark"), s.theme, { vm.setTheme(it) },
                        icons = listOf(Icons.Outlined.PhoneAndroid, Icons.Outlined.LightMode, Icons.Outlined.DarkMode),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        when (s.theme) {
                            ThemePref.SYSTEM -> tr("Phone ki setting follow ho rahi hai — abhi ${if (c.isDark) "Dark" else "Light"}.", "Following your phone setting — ${if (c.isDark) "Dark" else "Light"} right now.")
                            ThemePref.LIGHT -> tr("Light mode hamesha on rahega.", "Light mode will always stay on.")
                            ThemePref.DARK -> tr("Dark mode hamesha on rahega — raat ki padhai ke liye best.", "Dark mode will always stay on — best for night study.")
                        },
                        style = MaterialTheme.typography.bodySmall, color = c.muted,
                    )
                }
            }
            Column {
                SectionLabel(tr("Bhasha", "Language"))
                SheetCard {
                    Segmented(listOf(AppLang.HINGLISH to "Hinglish", AppLang.ENGLISH to "English"), s.language, { vm.setLanguage(it) },
                        icons = listOf(Icons.Outlined.Translate, Icons.Outlined.Language))
                    Spacer(Modifier.height(10.dp))
                    Text(tr("App, AI jawab aur current affairs Hinglish me dikhenge.", "The app, AI answers and current affairs will be shown in English."),
                        style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
            }
            Column {
                SectionLabel("Notifications")
                if (!canNotify) {
                    SheetCard(background = c.amSoft, border = c.amSoft, onClick = { ensurePermission() }) {
                        Text(tr("Notifications band hain", "Notifications are off"), style = MaterialTheme.typography.titleSmall, color = c.text)
                        Text(tr("Reminders ke liye permission do — tap karo.", "Tap to allow notifications for reminders."), style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                    Spacer(Modifier.height(10.dp))
                }
                SheetCard(padding = 14.dp) {
                    SettingSwitch("Daily study reminder", tr("Roz %d:%02d %s", "Daily at %d:%02d %s").format(if (s.reminderHour % 12 == 0) 12 else s.reminderHour % 12, s.reminderMinute, if (s.reminderHour < 12) "AM" else "PM"), s.studyReminder) {
                        vm.setStudyReminder(it); if (it) ensurePermission()
                    }
                    if (s.studyReminder) {
                        TextButton(onClick = {
                            TimePickerDialog(ctx, { _, h, m -> vm.setReminderTime(h, m) }, s.reminderHour, s.reminderMinute, false).show()
                        }, contentPadding = PaddingValues(0.dp)) { Text(tr("Time badlo", "Change time"), color = c.hlText) }
                    }
                    HorizontalDivider(color = c.border)
                    SettingSwitch("Current affairs alert", tr("Capsule publish hote hi (subah)", "As soon as the capsule is published (morning)"), s.caAlerts) { vm.setCaAlerts(it); if (it) ensurePermission() }
                    HorizontalDivider(color = c.border)
                    SettingSwitch("Streak reminder", tr("Raat 9 baje agar practice baaki ho", "At 9 PM if you haven't practised"), s.streakReminder) { vm.setStreak(it); if (it) ensurePermission() }
                    HorizontalDivider(color = c.border)
                    SettingSwitch("Mock results & tips", tr("Har mock ke baad analysis", "Analysis after every mock"), s.mockTips) { vm.setMockTips(it) }
                }
            }
            Column {
                SectionLabel("Study & account")
                SheetCard(padding = 0.dp) {
                    val u = user
                    listOf(
                        "Target exam" to Exams.label(u?.targetExam).ifBlank { "—" },
                        "Exam date" to (u?.examDate ?: "—"),
                        "Daily time" to (u?.dailyStudyHours?.let { tr("$it ghante", "$it hours") } ?: "—"),
                        "Account" to (u?.email ?: "—"),
                        "Active device" to tr("Ye phone (ek account, ek phone)", "This phone (one account, one phone)"),
                    ).forEachIndexed { i, (k, v) ->
                        if (i > 0) HorizontalDivider(color = c.border)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Text(k, color = c.text, modifier = Modifier.weight(1f))
                            Text(v, color = c.muted, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    HorizontalDivider(color = c.border)
                    MenuRow(Icons.Outlined.Policy, "Privacy Policy", c.text) { open("/privacy") }
                    HorizontalDivider(color = c.border)
                    MenuRow(Icons.Outlined.Description, "Terms of Service", c.text) { open("/terms") }
                    if (vm.isDemo) {
                        HorizontalDivider(color = c.border)
                        MenuRow(Icons.Outlined.RestartAlt, "Reset demo data (testing)", c.text) { vm.resetDemo() }
                    }
                    HorizontalDivider(color = c.border)
                    MenuRow(Icons.AutoMirrored.Outlined.Logout, "Logout", c.text) { vm.logout(onLoggedOut) }
                    HorizontalDivider(color = c.border)
                    MenuRow(Icons.Outlined.DeleteForever, "Delete account", c.red) { confirmDelete = true }
                }
            }
            message?.let { Text(it, color = if (it.startsWith("Demo")) c.em else c.red, style = MaterialTheme.typography.bodySmall) }
            Text("SudharAI v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp), textAlign = TextAlign.Center)
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false }, containerColor = c.surf,
        title = { Text(tr("Account delete karein?", "Delete account?"), color = c.text) },
        text = { Text(tr("Profile, attempts aur doubts history permanently delete ho jayegi. Ye undo nahi hota. Active Play subscription Play Store se alag se cancel karni hogi.", "Your profile, attempts and doubt history will be permanently deleted. This can't be undone. Cancel any active Play subscription separately in the Play Store."), color = c.text) },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteAccount(onLoggedOut) }) { Text("Delete", color = c.red) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = c.muted) } },
    )
}
