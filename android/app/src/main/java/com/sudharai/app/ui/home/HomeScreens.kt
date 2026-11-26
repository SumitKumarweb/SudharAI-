package com.sudharai.app.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sudharai.app.AppContainer
import com.sudharai.app.core.Exams
import com.sudharai.app.core.Grading
import com.sudharai.app.data.remote.*
import com.sudharai.app.ui.components.*
import com.sudharai.app.ui.theme.SColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class DashboardViewModel(private val c: AppContainer) : ViewModel() {
    val data = MutableStateFlow<DashboardDto?>(null)
    val error = MutableStateFlow<AppError?>(null)
    val refreshing = MutableStateFlow(false)

    init { load() }

    fun load() {
        viewModelScope.launch {
            refreshing.value = true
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
    onDrill: (String) -> Unit,
    onDiagnostic: () -> Unit,
    softUpdateUrl: String?,
    onOpenUpdate: (String) -> Unit,
) {
    val d by vm.data.collectAsState()
    val err by vm.error.collectAsState()
    val refreshing by vm.refreshing.collectAsState()
    var showUpdate by rememberSaveable { mutableStateOf(softUpdateUrl != null) }

    if (d == null && err != null) {
        MessageState("Dashboard load nahi hua", err!!.userMessage, primary = "Retry" to { vm.load() }); return
    }
    if (d == null) { LoadingState(); return }
    val dash = d!!

    PullToRefreshBox(isRefreshing = refreshing, onRefresh = { vm.load() }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (showUpdate && softUpdateUrl != null) item {
                SheetCard(background = SColors.BlueSoft, border = SColors.BlueSoft) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Naya version available hai", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { onOpenUpdate(softUpdateUrl) }) { Text("Update") }
                        TextButton(onClick = { showUpdate = false }) { Text("Later") }
                    }
                }
            }
            // Header
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Namaste, ${dash.greetingName.substringBefore(' ')} 👋", style = MaterialTheme.typography.headlineSmall)
                        dash.daysToExam?.let {
                            Text("$it Days to ${Exams.label(dash.targetExam)}", color = SColors.Blue, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Chip("🔥 ${dash.streakDays} day streak", SColors.Amber, SColors.AmberSoft)
                }
            }
            if (!dash.diagnosticCompleted) item {
                SheetCard(background = SColors.BlueSoft, border = SColors.Blue) {
                    Text("Pehle 10-min diagnostic do", style = MaterialTheme.typography.titleMedium)
                    Text("15 questions se pata chalega aapki asli weak spots kya hain.", color = SColors.TextMuted)
                    Spacer(Modifier.height(10.dp)); PrimaryButton("Start Diagnostic", onDiagnostic)
                }
            }
            // Today's 10-Min Fix
            item {
                SheetCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Bolt, null, tint = SColors.Blue)
                        Spacer(Modifier.width(6.dp))
                        Text("Today's 10-Min Fix", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text("${dash.dailyTarget.completed}/${dash.dailyTarget.total}", color = SColors.TextMuted)
                    }
                    Spacer(Modifier.height(8.dp))
                    ProgressBar(dash.dailyTarget.completed.toFloat() / dash.dailyTarget.total.coerceAtLeast(1))
                    Spacer(Modifier.height(12.dp))
                    val t = dash.todayFixTopic
                    PrimaryButton(if (t != null) "Solve 10 Targeted PYQ Twins for $t" else "Start Today's Practice", { onStartFix(t) })
                }
            }
            // Weakness strip
            if (dash.weakTopics.isNotEmpty()) {
                item { SectionTitle("Subject Weakness & Mistake Strip") }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(dash.weakTopics) { w ->
                            SheetCard(Modifier.width(200.dp).clickable { onDrill(w.topic) }) {
                                Text(w.topic, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                w.subject?.let { Text(it, color = SColors.TextMuted, style = MaterialTheme.typography.bodySmall) }
                                Spacer(Modifier.height(8.dp))
                                val mastery = (1 - w.errorRate).toFloat()
                                ProgressBar(mastery, if (mastery < 0.5f) SColors.Red else SColors.Emerald)
                                Text("${(mastery * 100).toInt()}% mastery", style = MaterialTheme.typography.bodySmall, color = SColors.TextMuted)
                                w.primaryErrorTag?.let { Spacer(Modifier.height(6.dp)); ErrorTagChip(it) }
                            }
                        }
                    }
                }
            }
            // CA capsule
            item { SectionTitle("High-Yield Current Affairs" + (dash.caCapsuleDate?.let { " • $it" } ?: "")) }
            if (dash.highYieldCA.isEmpty()) item {
                Text("Aaj ka capsule abhi publish nahi hua. Shaam tak check karo.", color = SColors.TextMuted)
            }
            items(dash.highYieldCA.take(3)) { ca -> CaCard(ca) }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun CaCard(ca: CaItemDto) {
    var open by remember { mutableStateOf(false) }
    SheetCard(Modifier.clickable { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Chip(ca.priority, if (ca.priority == "HIGH") SColors.Red else SColors.Amber, if (ca.priority == "HIGH") SColors.RedSoft else SColors.AmberSoft)
            Spacer(Modifier.weight(1f))
            Text(if (open) "Static GK ▲" else "Static GK ▼", color = SColors.Blue, fontSize = 13.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(ca.headlineHinglish, fontWeight = FontWeight.Medium)
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 8.dp)) {
                ca.staticGkNotes.forEach { Text("• $it", color = SColors.TextMuted, modifier = Modifier.padding(vertical = 2.dp)) }
            }
        }
    }
}

// ---------------- Practice hub (weak drills + AI Mock Lab) ----------------

class PracticeViewModel(private val c: AppContainer) : ViewModel() {
    val mocks = MutableStateFlow<List<MockInfoDto>?>(null)
    val weak = MutableStateFlow<List<WeakTopicDto>>(emptyList())
    val error = MutableStateFlow<String?>(null)

    init { load() }

    fun load() {
        viewModelScope.launch {
            c.study.mocks().onSuccess { mocks.value = it.mocks }.onFailure { error.value = it.appError.userMessage; mocks.value = emptyList() }
            c.study.dashboard().onSuccess { weak.value = it.weakTopics }
        }
    }
}

@Composable
fun PracticeScreen(vm: PracticeViewModel, onDrill: (String?) -> Unit, onMock: (String, String) -> Unit, onUpgrade: () -> Unit) {
    val mocks by vm.mocks.collectAsState()
    val weak by vm.weak.collectAsState()
    val error by vm.error.collectAsState()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Practice", style = MaterialTheme.typography.headlineSmall) }
        item {
            SheetCard {
                Text("Daily Fix", style = MaterialTheme.typography.titleMedium)
                Text("Aapke weak topics se mixed 10 PYQ-Twins.", color = SColors.TextMuted)
                Spacer(Modifier.height(10.dp)); PrimaryButton("Start Daily Fix", { onDrill(null) })
            }
        }
        if (weak.isNotEmpty()) {
            item { SectionTitle("Weak Topic Drills") }
            items(weak) { w ->
                SheetCard(Modifier.clickable { onDrill(w.topic) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(w.topic, fontWeight = FontWeight.SemiBold)
                            Text("Error rate ${(w.errorRate * 100).toInt()}%" + (w.primaryErrorTag?.let { " • ${Grading.label(it)}" } ?: ""), color = SColors.TextMuted, style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.Outlined.ChevronRight, null, tint = SColors.TextMuted)
                    }
                }
            }
        }
        item { SectionTitle("AI Mock Lab") }
        error?.let { item { Text(it, color = SColors.Red) } }
        if (mocks == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        items(mocks.orEmpty()) { m ->
            SheetCard(Modifier.clickable { if (m.locked) onUpgrade() else onMock(m.mockId, m.title) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.title, fontWeight = FontWeight.SemiBold)
                        Text("${m.questionCount} Qs • ${m.durationMin} min" + if (m.attempted) " • Attempted" else "", color = SColors.TextMuted, style = MaterialTheme.typography.bodySmall)
                    }
                    if (m.locked) Chip("PRO", SColors.Blue, SColors.BlueSoft)
                    else Icon(Icons.Outlined.PlayCircle, null, tint = SColors.Blue)
                }
            }
        }
    }
}
