package com.sudharai.app.ui.home

import com.sudharai.app.core.tr
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import com.sudharai.app.AppContainer
import com.sudharai.app.core.Exams
import com.sudharai.app.core.Gamification
import com.sudharai.app.data.remote.*
import com.sudharai.app.ui.components.*
import com.sudharai.app.ui.theme.AppTheme
import com.sudharai.app.ui.theme.Brand
import com.sudharai.app.ui.theme.Display
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class DashboardViewModel(private val c: AppContainer) : ViewModel() {
    val data = MutableStateFlow<DashboardDto?>(null)
    val error = MutableStateFlow<AppError?>(null)
    val refreshing = MutableStateFlow(false)

    fun load() {
        viewModelScope.launch {
            refreshing.value = data.value != null
            c.study.dashboard()
                .onSuccess { data.value = it; error.value = null }
                .onFailure { error.value = it.appError }
            refreshing.value = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    vm: DashboardViewModel,
    onStartFix: (String?) -> Unit,
    onChallenge: (String) -> Unit,
    onDrill: (String) -> Unit,
    onDiagnostic: () -> Unit,
    onMock: () -> Unit,
    onDoubts: () -> Unit,
    onNotifications: () -> Unit,
    onSettings: () -> Unit,
    softUpdateUrl: String?,
    onOpenUpdate: (String) -> Unit,
    onOpenCa: () -> Unit = {},
) {
    val c = AppTheme.colors
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.load() }
    val d by vm.data.collectAsState()
    val err by vm.error.collectAsState()
    val refreshing by vm.refreshing.collectAsState()
    var showUpdate by rememberSaveable { mutableStateOf(softUpdateUrl != null) }
    var openCa by rememberSaveable { mutableIntStateOf(0) }

    if (d == null && err != null) { MessageState(tr("Dashboard load nahi hua", "Couldn't load the dashboard"), err!!.userMessage, primary = "Retry" to { vm.load() }); return }
    val dash = d ?: run { DashboardSkeleton(); return }

    PullToRefreshBox(isRefreshing = refreshing, onRefresh = { vm.load() }) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(340.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalItemSpacing = 14.dp,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(span = StaggeredGridItemSpan.FullLine) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (showUpdate && softUpdateUrl != null) {
                        SheetCard(background = c.priSoft, border = c.priSoft, padding = 10.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(tr("Naya version available hai", "A new version is available"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = c.text)
                                TextButton(onClick = { onOpenUpdate(softUpdateUrl) }) { Text("Update", color = c.hlText) }
                                TextButton(onClick = { showUpdate = false }) { Text("Later", color = c.muted) }
                            }
                        }
                    }
                    HomeHeader(dash, onNotifications, onSettings)
                }
            }
            item { HeroCard(dash, onStartFix) }
            if (!dash.diagnosticCompleted) item {
                SheetCard(background = c.priSoft, border = c.hl, onClick = onDiagnostic) {
                    Text(tr("Pehle 10-min diagnostic do", "Take the 10-min diagnostic first"), style = MaterialTheme.typography.titleMedium, color = c.text)
                    Text(tr("15 sawaal se aapki asli weak spots pata chalengi. +50 XP", "15 questions reveal your real weak spots. +50 XP"), style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
            }
            dash.challenge?.let { ch -> item { ChallengeCard(ch) { onChallenge(ch.topic) } } }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile("Accuracy", dash.accuracy?.let { "${it.toInt()}%" } ?: "—", "overall", c.em, Modifier.weight(1f))
                        StatTile("Solved", "${dash.solved}", "questions", c.text, Modifier.weight(1f))
                        StatTile(tr("Is hafte", "This week"), formatDuration(dash.weekStudySec), "study time", c.hlText, Modifier.weight(1f))
                    }
                    StreakCard(dash)
                }
            }
            item { MistakeCard(dash.mistakeShare) }
            if (dash.weakTopics.isNotEmpty()) item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Weak topics", style = MaterialTheme.typography.titleMedium, color = c.text)
                    dash.weakTopics.take(3).forEach { w -> WeakTopicRow(w) { onDrill(w.topic) } }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickAction(Icons.Outlined.Timer, "Mock test", "Full timer · landscape", c.text, c.surf2, Modifier.weight(1f), onMock)
                    QuickAction(Icons.Outlined.Forum, "Doubts", tr("${dash.doubtsLeft} photo left · chat", "${dash.doubtsLeft} photos left · chat"), c.em, c.emSoft, Modifier.weight(1f), onDoubts)
                }
            }
            item {
                SheetCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Aaj ke current affairs", "Today's current affairs"), style = MaterialTheme.typography.titleMedium, color = c.text, modifier = Modifier.weight(1f))
                        TextButton(onClick = onOpenCa) { Text(tr("Sab dekho + quiz", "See all + quiz"), color = c.hlText) }
                    }
                    if (dash.highYieldCA.isEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(tr("Aaj ka capsule abhi publish nahi hua. Shaam tak check karo.", "Today's capsule isn't published yet. Check back later today."), color = c.muted, style = MaterialTheme.typography.bodyMedium)
                    }
                    dash.highYieldCA.take(5).forEachIndexed { i, ca ->
                        if (i > 0) HorizontalDivider(color = c.border)
                        CaRow(ca, openCa == i) { openCa = if (openCa == i) -1 else i }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(d: DashboardDto, onNotifications: () -> Unit, onSettings: () -> Unit) {
    val c = AppTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(tr("Namaste, ${d.greetingName.substringBefore(' ')}", "Hi, ${d.greetingName.substringBefore(' ')}"), style = MaterialTheme.typography.headlineSmall, color = c.text)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill("Lv ${d.level.level}", c.onBtn, c.priBtn)
                Spacer(Modifier.width(8.dp))
                ProgressBar(d.level.progress, c.hl, Modifier.width(90.dp), height = 6.dp)
                Spacer(Modifier.width(8.dp))
                Text("${d.level.xp} / ${d.level.nextLevelXp} XP", style = MaterialTheme.typography.labelMedium, color = c.muted)
            }
        }
        IconSquareButton(Icons.Outlined.Notifications, "Notifications", onNotifications, badge = d.unreadNotifications)
        Spacer(Modifier.width(8.dp))
        IconSquareButton(Icons.Outlined.Settings, "Settings", onSettings)
    }
}

@Composable
private fun HeroCard(d: DashboardDto, onStartFix: (String?) -> Unit) {
    val c = AppTheme.colors
    val frac = d.dailyTarget.completed.toFloat() / d.dailyTarget.total.coerceAtLeast(1)
    Surface(
        shape = RoundedCornerShape(24.dp), color = c.hero, border = BorderStroke(1.dp, c.heroBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.background(Brush.radialGradient(listOf(Brand.Marigold.copy(alpha = .22f), Color.Transparent), radius = 600f, center = androidx.compose.ui.geometry.Offset(Float.POSITIVE_INFINITY, 0f)))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressRing(frac, 86.dp, 9.dp, Brand.Marigold, Brand.Cream.copy(alpha = .14f)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${d.dailyTarget.completed}/${d.dailyTarget.total}", color = Brand.Cream, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text("aaj", color = Brand.Cream.copy(alpha = .8f), fontSize = 10.sp)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text((Exams.label(d.targetExam).ifBlank { "SSC" } + " Tier-1").uppercase(), color = Brand.Marigold, style = MaterialTheme.typography.labelSmall)
                    Text(d.daysToExam?.let { tr("$it din baaki", "$it days left") } ?: tr("Exam date set karo", "Set your exam date"), fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, color = Brand.Cream)
                    Text(tr("Aaj study: ${formatDuration(d.studySecToday)} · Target ${d.studyTargetSec / 3600}h", "Studied today: ${formatDuration(d.studySecToday)} · Target ${d.studyTargetSec / 3600}h"), color = Brand.Cream.copy(alpha = .8f), style = MaterialTheme.typography.bodySmall)
                }
            }
            Button(
                onClick = { onStartFix(d.todayFixTopic) },
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Brand.Marigold, contentColor = Brand.Ink),
            ) {
                Icon(Icons.Outlined.Bolt, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                Text("Today's 10-Min Fix" + (d.todayFixTopic?.let { " · $it" } ?: ""), fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ChallengeCard(ch: ChallengeDto, onAccept: () -> Unit) {
    val c = AppTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.priSoft)
            .drawBehind {
                drawRoundRect(c.hl, cornerRadius = CornerRadius(20.dp.toPx()), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))))
            }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(if (ch.done) Icons.Outlined.Check else Icons.Outlined.EmojiEvents, Brand.Ink, c.hl, 44.dp, 22.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(tr("AAJ KA CHALLENGE", "TODAY'S CHALLENGE"), style = MaterialTheme.typography.labelSmall, color = c.hlText)
            Text(if (ch.done) "Challenge cleared! +${ch.rewardXp} XP" else ch.title, style = MaterialTheme.typography.titleSmall, color = c.text)
            Text(if (ch.done) tr("Kal naya challenge milega", "A new challenge comes tomorrow") else ch.subtitle, style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
        if (!ch.done) {
            Button(onClick = onAccept, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = c.priBtn, contentColor = c.onBtn), contentPadding = PaddingValues(horizontal = 14.dp)) {
                Text("Accept", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun StreakCard(d: DashboardDto) {
    val c = AppTheme.colors
    val flick = rememberInfiniteTransition(label = "flame")
    val s by flick.animateFloat(0.92f, 1.12f, infiniteRepeatable(tween(600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s")
    val days = (6 downTo 0).map { LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(it.toLong()).dayOfWeek.name.take(1) }
    SheetCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(c.amSoft, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.LocalFireDepartment, null, tint = c.am, modifier = Modifier.size(24.dp).scale(if (d.streakDays > 0) s else 1f))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (d.streakDays > 0) "${d.streakDays}-day streak" else tr("Streak shuru karo", "Start a streak"), style = MaterialTheme.typography.titleSmall, color = c.text)
                Text(tr("Best: ${d.bestStreak} din", "Best: ${d.bestStreak} days"), style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                days.forEachIndexed { i, day ->
                    val on = d.weekActive.getOrNull(i) == true
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(18.dp).background(if (on) c.em else Color.Transparent, CircleShape).border(2.dp, if (on) c.em else if (i == 6) c.am else c.border, CircleShape))
                        Text(day, fontSize = 10.sp, color = c.muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun MistakeCard(m: MistakeShareDto) {
    val c = AppTheme.colors
    SheetCard {
        Text(tr("Galti kahan ho rahi hai?", "Where are mistakes happening?"), style = MaterialTheme.typography.titleMedium, color = c.text)
        Text(if (m.total == 0) tr("Abhi data nahi — kuch practice karo", "No data yet — do some practice") else tr("Last 7 din · ${m.total} galtiyan", "Last 7 days · ${m.total} mistakes"), style = MaterialTheme.typography.bodySmall, color = c.muted)
        Spacer(Modifier.height(12.dp))
        val total = m.total.coerceAtLeast(1).toFloat()
        Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(8.dp)).background(c.surf2), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (m.conceptGap > 0) Box(Modifier.weight(m.conceptGap / total).fillMaxHeight().background(c.red))
            if (m.calculationTrap > 0) Box(Modifier.weight(m.calculationTrap / total).fillMaxHeight().background(c.am))
            if (m.timeTrap > 0) Box(Modifier.weight(m.timeTrap / total).fillMaxHeight().background(c.pl))
        }
        Spacer(Modifier.height(10.dp))
        listOf(
            Triple("Concept Gap", tr("concept clear nahi", "concept not clear"), m.conceptGap to c.red),
            Triple("Calculation Trap", tr("jaldi me galti", "rushed mistake"), m.calculationTrap to c.am),
            Triple("Time Trap", tr("time zyada", "took too long"), m.timeTrap to c.pl),
        ).forEach { (label, hint, pair) ->
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(pair.second, RoundedCornerShape(3.dp)))
                Spacer(Modifier.width(8.dp))
                Text("$label · ", style = MaterialTheme.typography.bodyMedium, color = c.text)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.weight(1f))
                Text("${(pair.first * 100 / total).toInt()}%", fontWeight = FontWeight.Bold, color = c.text)
            }
        }
    }
}

@Composable
fun WeakTopicRow(w: WeakTopicDto, onClick: () -> Unit) {
    val c = AppTheme.colors
    val mastery = (1 - w.errorRate).toFloat().coerceIn(0f, 1f)
    val color = if (mastery < .5f) c.red else if (mastery < .65f) c.am else c.em
    SheetCard(onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row {
                    Text(w.topic, style = MaterialTheme.typography.titleSmall, color = c.text, modifier = Modifier.weight(1f))
                    Text("${(mastery * 100).toInt()}%", style = MaterialTheme.typography.titleSmall, color = color)
                }
                ProgressBar(mastery, color, Modifier.padding(vertical = 8.dp), height = 6.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text((w.subject ?: "") + (if (w.primaryErrorTag != null) " · mostly " else ""), style = MaterialTheme.typography.bodySmall, color = c.muted)
                    w.primaryErrorTag?.let { val t = tagStyle(it); Text(t.label, color = t.color, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold) }
                }
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = c.muted)
        }
    }
}

@Composable
private fun QuickAction(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, tint: Color, bg: Color, modifier: Modifier, onClick: () -> Unit) {
    val c = AppTheme.colors
    SheetCard(modifier, onClick = onClick, padding = 14.dp) {
        IconBadge(icon, tint, bg, 38.dp, 18.dp)
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = c.text)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
    }
}

@Composable
private fun CaRow(ca: CaItemDto, open: Boolean, onToggle: () -> Unit) {
    val c = AppTheme.colors
    val high = ca.priority == "HIGH"
    Column(Modifier.fillMaxWidth()) {
        Surface(onClick = onToggle, color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
                Pill(ca.priority, if (high) c.red else c.am, if (high) c.redSoft else c.amSoft)
                Spacer(Modifier.width(10.dp))
                Text(ca.title, style = MaterialTheme.typography.bodyMedium, color = c.text, modifier = Modifier.weight(1f))
                Text(if (open) "Hide" else "GK", color = c.hlText, style = MaterialTheme.typography.labelMedium)
            }
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 56.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ca.staticGkNotes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = c.muted) }
            }
        }
    }
}

// ---------------- Notifications ----------------

class NotificationsViewModel(private val c: AppContainer) : ViewModel() {
    val items = MutableStateFlow<List<NotificationDto>?>(null)
    val error = MutableStateFlow<String?>(null)

    init { load() }

    fun load() = viewModelScope.launch {
        c.study.notifications().onSuccess { items.value = it.items; error.value = null }.onFailure { error.value = it.appError.userMessage }
    }

    fun markRead(id: String) {
        items.value = items.value?.map { if (it.id == id) it.copy(read = true) else it }
        viewModelScope.launch { c.study.markRead(listOf(id)) }
    }

    fun markAll() {
        items.value = items.value?.map { it.copy(read = true) }
        viewModelScope.launch { c.study.markRead(emptyList(), all = true) }
    }
}

@Composable
fun NotificationsScreen(vm: NotificationsViewModel, onBack: () -> Unit, onOpen: (NotificationDto) -> Unit) {
    val c = AppTheme.colors
    val items by vm.items.collectAsState()
    val error by vm.error.collectAsState()
    var filter by rememberSaveable { mutableStateOf("all") }
    val all = items.orEmpty()
    val unread = all.count { !it.read }
    val list = all.filter { filter == "all" || (filter == "unread" && !it.read) || (filter == "exam" && (it.type == "CA" || it.type == "EXAM")) }
    val today = LocalDate.now(ZoneId.of("Asia/Kolkata"))

    Column(Modifier.fillMaxSize().background(c.bg)) {
        BackHeader("Notifications", onBack) {
            TextButton(onClick = { vm.markAll() }, enabled = unread > 0) { Text("Mark all read", color = if (unread > 0) c.hlText else c.muted) }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChip("All", filter == "all", { filter = "all" })
            ChoiceChip("Unread ($unread)", filter == "unread", { filter = "unread" })
            ChoiceChip("Exam & CA", filter == "exam", { filter = "exam" })
        }
        when {
            items == null && error != null -> MessageState(tr("Load nahi hua", "Couldn't load"), error!!, primary = "Retry" to { vm.load() })
            items == null -> ListSkeleton(6, header = false)
            list.isEmpty() -> MessageState(tr("Sab padh liya!", "All caught up!"), tr("Naye updates yahan dikhenge.", "New updates will show up here."), icon = Icons.Outlined.DoneAll)
            else -> androidx.compose.foundation.lazy.LazyColumn(
                contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                var lastGroup = ""
                list.forEach { n ->
                    val date = runCatching { java.time.Instant.parse(n.createdAt).atZone(ZoneId.of("Asia/Kolkata")).toLocalDate() }.getOrDefault(today)
                    val group = if (date == today) "Today" else "Earlier"
                    if (group != lastGroup) {
                        lastGroup = group
                        item(key = "g_$group") { SectionLabel(group, Modifier.padding(top = 8.dp)) }
                    }
                    item(key = n.id) { NotificationRow(n, date, today) { vm.markRead(n.id); onOpen(n) } }
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(n: NotificationDto, date: LocalDate, today: LocalDate, onClick: () -> Unit) {
    val c = AppTheme.colors
    val (icon, tint, bg) = when (n.type) {
        "CA" -> Triple(Icons.Outlined.Newspaper, c.hlText, c.priSoft)
        "STREAK" -> Triple(Icons.Outlined.LocalFireDepartment, c.am, c.amSoft)
        "RESULT" -> Triple(Icons.Outlined.EmojiEvents, c.em, c.emSoft)
        "EXAM" -> Triple(Icons.Outlined.TrackChanges, c.red, c.redSoft)
        "REPORT" -> Triple(Icons.Outlined.Flag, c.muted, c.surf2)
        "PRO" -> Triple(Icons.Outlined.WorkspacePremium, c.hlText, c.priSoft)
        else -> Triple(Icons.Outlined.Notifications, c.pl, c.plSoft)
    }
    val time = runCatching {
        val z = java.time.Instant.parse(n.createdAt).atZone(ZoneId.of("Asia/Kolkata"))
        if (date == today) z.format(DateTimeFormatter.ofPattern("h:mm a")) else if (date == today.minusDays(1)) "Yesterday" else z.format(DateTimeFormatter.ofPattern("d MMM"))
    }.getOrDefault("")
    SheetCard(onClick = onClick, background = if (n.read) c.surf else c.priSoft, border = if (n.read) c.border else c.hl, padding = 14.dp) {
        Row {
            IconBadge(icon, tint, bg)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row {
                    Text(n.title, style = MaterialTheme.typography.titleSmall, fontWeight = if (n.read) FontWeight.Medium else FontWeight.Bold, color = c.text, modifier = Modifier.weight(1f))
                    Text(time, style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
                Spacer(Modifier.height(3.dp))
                Text(n.body, style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            if (!n.read) { Spacer(Modifier.width(8.dp)); Box(Modifier.padding(top = 6.dp).size(8.dp).background(c.hl, CircleShape)) }
        }
    }
}

// ---------------- Practice hub (drills + AI Mock Lab) ----------------

class PracticeViewModel(private val c: AppContainer) : ViewModel() {
    val mocks = MutableStateFlow<List<MockInfoDto>?>(null)
    val dash = MutableStateFlow<DashboardDto?>(null)
    val error = MutableStateFlow<String?>(null)

    fun load() {
        viewModelScope.launch {
            c.study.mocks().onSuccess { mocks.value = it.mocks; error.value = null }.onFailure { error.value = it.appError.userMessage; if (mocks.value == null) mocks.value = emptyList() }
            c.study.dashboard().onSuccess { dash.value = it }
        }
    }
}

private val DEFAULT_DRILLS = listOf("Percentage", "Algebra", "Time & Work", "Trigonometry", "Number Series", "Coding-Decoding", "Synonyms", "Indian Polity")

@Composable
fun PracticeScreen(vm: PracticeViewModel, onDailyFix: () -> Unit, onChallenge: (String) -> Unit, onDrill: (String) -> Unit, onMock: (String, String) -> Unit, onUpgrade: () -> Unit) {
    val c = AppTheme.colors
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.load() }
    val mocks by vm.mocks.collectAsState()
    val dash by vm.dash.collectAsState()
    val error by vm.error.collectAsState()
    val weak = dash?.weakTopics.orEmpty()
    val drills = (weak.map { it.topic } + DEFAULT_DRILLS).distinct().take(8)

    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Adaptive(340.dp), modifier = Modifier.fillMaxSize().background(c.bg),
        contentPadding = PaddingValues(16.dp), verticalItemSpacing = 12.dp, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = StaggeredGridItemSpan.FullLine) { Text("Practice", style = MaterialTheme.typography.headlineSmall, color = c.text) }
        item {
            SheetCard(background = c.priSoft, border = c.priSoft) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Daily Fix", style = MaterialTheme.typography.titleMedium, color = c.text)
                        Text(tr("Weak topics se 10 PYQ-twins · ~10 min", "10 PYQ-twins from your weak topics · ~10 min"), style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                    Button(onClick = onDailyFix, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = c.priBtn, contentColor = c.onBtn)) { Text("Start", fontWeight = FontWeight.Bold) }
                }
            }
        }
        dash?.challenge?.let { ch -> if (!ch.done) item { ChallengeCard(ch) { onChallenge(ch.topic) } } }
        item(span = StaggeredGridItemSpan.FullLine) { Text("Mock Lab", style = MaterialTheme.typography.titleMedium, color = c.text) }
        error?.let { item(span = StaggeredGridItemSpan.FullLine) { Text(it, color = c.red, style = MaterialTheme.typography.bodySmall) } }
        if (mocks == null) item(span = StaggeredGridItemSpan.FullLine) { InlineSkeleton(3) }
        mocks.orEmpty().forEach { m ->
            item {
                SheetCard(onClick = { if (m.locked) onUpgrade() else onMock(m.mockId, m.title) }, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(if (m.locked) Icons.Outlined.Lock else if (m.attempted) Icons.Outlined.EmojiEvents else Icons.Outlined.Timer, if (m.locked) c.muted else c.hlText, if (m.locked) c.surf2 else c.priSoft)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(m.title, style = MaterialTheme.typography.titleSmall, color = c.text)
                            Text("${m.questionCount} Qs · ${m.durationMin} min · landscape" + if (m.attempted) " · attempted" else "", style = MaterialTheme.typography.bodySmall, color = c.muted)
                        }
                        if (m.locked) Pill("PRO", c.hlText, c.priSoft) else Pill("FREE", c.em, c.emSoft)
                    }
                }
            }
        }
        item(span = StaggeredGridItemSpan.FullLine) { Text("Topic drills", style = MaterialTheme.typography.titleMedium, color = c.text) }
        item(span = StaggeredGridItemSpan.FullLine) {
            val rows = drills.chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { topic ->
                            val w = weak.find { it.topic == topic }
                            val mastery = w?.let { (1 - it.errorRate).toFloat() }
                            val color = when { mastery == null -> c.muted; mastery < .5f -> c.red; mastery < .65f -> c.am; else -> c.em }
                            SheetCard(Modifier.weight(1f), onClick = { onDrill(topic) }, padding = 12.dp) {
                                Text(topic, style = MaterialTheme.typography.titleSmall, color = c.text, maxLines = 1)
                                ProgressBar(mastery ?: 0f, color, Modifier.padding(vertical = 8.dp), height = 5.dp)
                                Text(mastery?.let { "${(it * 100).toInt()}% mastery" } ?: tr("Abhi try nahi kiya", "Not tried yet"), style = MaterialTheme.typography.bodySmall, color = c.muted)
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
