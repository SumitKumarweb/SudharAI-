package com.sudharai.app.ui.ca

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sudharai.app.AppContainer
import com.sudharai.app.core.Lang
import com.sudharai.app.core.tr
import com.sudharai.app.data.remote.CaDayDto
import com.sudharai.app.data.remote.CaItemDto
import com.sudharai.app.data.remote.CaMcqDto
import com.sudharai.app.data.remote.appError
import com.sudharai.app.ui.components.*
import com.sudharai.app.ui.theme.AppTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class CurrentAffairsViewModel(private val c: AppContainer) : ViewModel() {
    val day = MutableStateFlow<CaDayDto?>(null)
    val loading = MutableStateFlow(true)
    val error = MutableStateFlow<String?>(null)
    val selectedDate = MutableStateFlow<String?>(null)
    /** questionId -> chosen option index (local only; CA quiz is free practice). */
    val answers = MutableStateFlow<Map<String, Int>>(emptyMap())
    val toast = MutableStateFlow<String?>(null)
    private var loadedLang = Lang.current

    init { load() }

    fun load(date: String? = selectedDate.value) {
        loading.value = true; error.value = null
        loadedLang = Lang.current
        viewModelScope.launch {
            c.study.currentAffairs(date)
                .onSuccess { d ->
                    if (d.dateKey != day.value?.dateKey) answers.value = emptyMap()
                    day.value = d; selectedDate.value = d.dateKey
                }
                .onFailure { error.value = it.appError.userMessage }
            loading.value = false
        }
    }

    /** Reload when the user switched language in Settings (server sends text in that language). */
    fun reloadIfLanguageChanged() { if (loadedLang != Lang.current) load() }

    fun pickDate(d: String) { if (d != selectedDate.value) { selectedDate.value = d; day.value = day.value?.copy(items = emptyList()); load(d) } }

    fun answer(q: CaMcqDto, index: Int) { if (!answers.value.containsKey(q.id)) answers.value = answers.value + (q.id to index) }

    fun report(item: CaItemDto, mcqId: String?, reason: String, comment: String?) {
        val date = day.value?.dateKey ?: return
        viewModelScope.launch {
            c.study.reportCa(date, item.id, mcqId, reason, comment)
                .onSuccess { toast.value = it.message ?: tr("Report bhej diya. Thanks!", "Report sent. Thanks!") }
                .onFailure { toast.value = it.appError.userMessage }
        }
    }
}

private val CATEGORY_LABELS = mapOf(
    "POLITY" to ("Polity" to "Polity"), "ECONOMY" to ("Economy" to "Economy"), "SCHEMES" to ("Yojana" to "Schemes"),
    "APPOINTMENTS" to ("Appointments" to "Appointments"), "AWARDS" to ("Awards" to "Awards"), "SPORTS" to ("Sports" to "Sports"),
    "DEFENCE" to ("Defence" to "Defence"), "SCIENCE" to ("Science & Space" to "Science & Space"), "INTERNATIONAL" to ("International" to "International"),
    "STATES" to ("Rajya" to "States"), "ENVIRONMENT" to ("Paryavaran" to "Environment"), "REPORTS" to ("Reports & Index" to "Reports & Indices"), "OTHER" to ("Other" to "Other"),
)
private fun catLabel(code: String) = CATEGORY_LABELS[code]?.let { tr(it.first, it.second) } ?: code.lowercase().replaceFirstChar { it.uppercase() }

private enum class CaTab { CAPSULE, QUIZ }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrentAffairsScreen(vm: CurrentAffairsViewModel) {
    val c = AppTheme.colors
    val day by vm.day.collectAsState()
    val loading by vm.loading.collectAsState()
    val error by vm.error.collectAsState()
    val selected by vm.selectedDate.collectAsState()
    val answers by vm.answers.collectAsState()
    val toast by vm.toast.collectAsState()
    var tab by rememberSaveable { mutableStateOf(CaTab.CAPSULE) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var reportTarget by remember { mutableStateOf<Pair<CaItemDto, String?>?>(null) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(Lang.current) { vm.reloadIfLanguageChanged() }
    LaunchedEffect(toast) { toast?.let { snack.showSnackbar(it); vm.toast.value = null } }

    Scaffold(containerColor = c.bg, snackbarHost = { SnackbarHost(snack) }, contentWindowInsets = WindowInsets(0)) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            // Header
            Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Current Affairs", style = MaterialTheme.typography.headlineSmall, color = c.text)
                        Text(tr("Roz subah update · official sources se", "Updated every morning · from official sources"), style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                    Pill(tr("100% Free", "100% Free"), c.em, c.emSoft)
                }
                DateStrip(day?.dates.orEmpty(), selected) { vm.pickDate(it) }
                val items = day?.items.orEmpty()
                val quizCount = items.sumOf { it.mcqs.size }
                Segmented(
                    listOf(CaTab.CAPSULE to tr("Capsule (${items.size})", "Capsule (${items.size})"), CaTab.QUIZ to tr("Quiz ($quizCount)", "Quiz ($quizCount)")),
                    tab, { tab = it }, icons = listOf(Icons.Outlined.Newspaper, Icons.Outlined.Quiz),
                )
            }
            Spacer(Modifier.height(10.dp))

            val items = day?.items.orEmpty()
            when {
                loading && items.isEmpty() -> CaSkeleton()
                error != null && items.isEmpty() -> MessageState(
                    tr("Current affairs load nahi hue", "Couldn't load current affairs"), error!!,
                    icon = Icons.Outlined.CloudOff, primary = tr("Dobara try karo", "Retry") to { vm.load() },
                )
                items.isEmpty() -> MessageState(
                    tr("Aaj ka capsule abhi aa raha hai", "Today's capsule is on its way"),
                    tr("Har subah ~7 baje naya capsule publish hota hai. Tab tak pichle din dekho.", "A new capsule is published every morning around 7 AM. Meanwhile, check previous days."),
                    icon = Icons.Outlined.Schedule, primary = tr("Refresh", "Refresh") to { vm.load() },
                )
                else -> PullToRefreshBox(isRefreshing = loading, onRefresh = { vm.load() }, modifier = Modifier.weight(1f)) {
                    if (tab == CaTab.CAPSULE) {
                        val cats = items.map { it.category }.distinct()
                        val shown = items.filter { category == null || it.category == category }
                        LazyColumn(contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (cats.size > 1) item(key = "cats") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    item { ChoiceChip(tr("Sab", "All"), category == null, { category = null }) }
                                    items(cats) { k -> ChoiceChip(catLabel(k), category == k, { category = if (category == k) null else k }) }
                                }
                            }
                            itemsIndexed(shown, key = { _, it -> it.id }) { i, item ->
                                CaCard(i + 1, item, onReport = { reportTarget = item to null })
                            }
                            item(key = "footer") { SourcesFooter(day?.sources.orEmpty()) }
                        }
                    } else {
                        val all = items.flatMap { it.mcqs.map { q -> it to q } }
                        val done = all.count { answers.containsKey(it.second.id) }
                        val right = all.count { (_, q) -> answers[q.id] == q.correctIndex }
                        LazyColumn(contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            item(key = "score") { QuizScore(done, right, all.size) }
                            itemsIndexed(all, key = { _, p -> p.second.id }) { i, (item, q) ->
                                QuizCard(i + 1, item, q, answers[q.id], onAnswer = { vm.answer(q, it) }, onReport = { reportTarget = item to q.id })
                            }
                            item(key = "footer") { SourcesFooter(day?.sources.orEmpty()) }
                        }
                    }
                }
            }
        }
    }

    reportTarget?.let { (item, mcqId) ->
        CaReportDialog(isQuestion = mcqId != null, onDismiss = { reportTarget = null }) { reason, comment ->
            vm.report(item, mcqId, reason, comment); reportTarget = null
        }
    }
}

private val IST = ZoneId.of("Asia/Kolkata")
private val DAY_FMT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val WEEKDAY_FMT = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)

@Composable
private fun DateStrip(dates: List<String>, selected: String?, onPick: (String) -> Unit) {
    val c = AppTheme.colors
    if (dates.isEmpty()) return
    val today = LocalDate.now(IST)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(dates) { d ->
            val date = runCatching { LocalDate.parse(d) }.getOrNull() ?: return@items
            val on = d == selected
            val top = when (date) { today -> tr("Aaj", "Today"); today.minusDays(1) -> tr("Kal", "Yesterday"); else -> date.format(WEEKDAY_FMT) }
            Surface(
                onClick = { onPick(d) }, shape = RoundedCornerShape(14.dp),
                color = if (on) c.priBtn else c.surf, border = if (on) null else BorderStroke(1.dp, c.border),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(top, style = MaterialTheme.typography.labelSmall, color = if (on) c.onBtn.copy(alpha = .8f) else c.muted)
                    Text(date.format(DAY_FMT), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (on) c.onBtn else c.text)
                }
            }
        }
    }
}

@Composable
private fun CaCard(n: Int, item: CaItemDto, onReport: () -> Unit) {
    val c = AppTheme.colors
    val ctx = LocalContext.current
    var open by rememberSaveable(item.id) { mutableStateOf(n <= 2) }
    val high = item.priority == "HIGH"
    SheetCard(onClick = { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).background(c.priSoft, CircleShape), contentAlignment = Alignment.Center) {
                Text("$n", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = c.hlText)
            }
            Spacer(Modifier.width(10.dp))
            Pill(catLabel(item.category), c.pl, c.plSoft)
            if (high) { Spacer(Modifier.width(6.dp)); Pill(tr("High-yield", "High-yield"), c.red, c.redSoft) }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onReport, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.Flag, tr("Report karo", "Report"), tint = c.muted, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(item.title, style = MaterialTheme.typography.titleMedium, color = c.text)
        item.summary?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = c.muted)
        }
        AnimatedVisibility(open && item.staticGkNotes.isNotEmpty()) {
            Column(
                Modifier.padding(top = 10.dp).fillMaxWidth().background(c.amSoft, RoundedCornerShape(14.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Lightbulb, null, tint = c.am, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                    Text(tr("Static GK (exam me poocha jata hai)", "Static GK (often asked)"), style = MaterialTheme.typography.labelMedium, color = c.am)
                }
                item.staticGkNotes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = c.text) }
            }
        }
        if (!open && item.staticGkNotes.isNotEmpty()) {
            Text(tr("+ Static GK dekho", "+ Show static GK"), style = MaterialTheme.typography.labelMedium, color = c.hlText, modifier = Modifier.padding(top = 8.dp))
        }
        item.sourceUrl?.let { url ->
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.clickable(role = Role.Button) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Verified, null, tint = c.em, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                Text(tr("Source: ", "Source: ") + (item.sourceName ?: Uri.parse(url).host ?: url), style = MaterialTheme.typography.labelMedium, color = c.em)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Outlined.OpenInNew, tr("Source kholo", "Open source"), tint = c.em, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun QuizScore(done: Int, right: Int, total: Int) {
    val c = AppTheme.colors
    SheetCard(background = c.priSoft, border = c.priSoft) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Aaj ka CA quiz", "Today's CA quiz"), style = MaterialTheme.typography.titleMedium, color = c.text)
                Text(
                    if (done == 0) tr("Option tap karo — turant answer aur explanation milega", "Tap an option to see the answer and explanation")
                    else tr("$done/$total kiye · $right sahi", "$done/$total done · $right correct"),
                    style = MaterialTheme.typography.bodySmall, color = c.muted,
                )
            }
            Text("$right/$total", style = MaterialTheme.typography.headlineSmall, color = c.hlText)
        }
        Spacer(Modifier.height(10.dp))
        ProgressBar(if (total == 0) 0f else done / total.toFloat(), c.priBtn)
    }
}

@Composable
private fun QuizCard(n: Int, item: CaItemDto, q: CaMcqDto, chosen: Int?, onAnswer: (Int) -> Unit, onReport: () -> Unit) {
    val c = AppTheme.colors
    SheetCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Q$n", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = c.hlText)
            Spacer(Modifier.width(8.dp))
            Pill(catLabel(item.category), c.pl, c.plSoft)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onReport, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.Flag, tr("Question report karo", "Report question"), tint = c.muted, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(q.questionText, style = MaterialTheme.typography.titleSmall, color = c.text)
        Spacer(Modifier.height(10.dp))
        q.options.forEachIndexed { i, opt ->
            val answered = chosen != null
            val isRight = i == q.correctIndex
            val (bg, border, fg) = when {
                answered && isRight -> Triple(c.emSoft, c.em, c.em)
                answered && i == chosen -> Triple(c.redSoft, c.red, c.red)
                else -> Triple(c.surf, c.border, c.text)
            }
            Row(
                Modifier.padding(bottom = 8.dp).fillMaxWidth().background(bg, RoundedCornerShape(14.dp)).border(1.dp, border, RoundedCornerShape(14.dp))
                    .clickable(enabled = !answered, role = Role.RadioButton) { onAnswer(i) }.padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${'A' + i}", fontWeight = FontWeight.ExtraBold, color = fg, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(10.dp))
                Text(opt, color = c.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                if (answered && isRight) Icon(Icons.Outlined.CheckCircle, tr("Sahi", "Correct"), tint = c.em, modifier = Modifier.size(18.dp))
                else if (answered && i == chosen) Icon(Icons.Outlined.Cancel, tr("Galat", "Wrong"), tint = c.red, modifier = Modifier.size(18.dp))
            }
        }
        AnimatedVisibility(chosen != null && q.explanation.isNotBlank()) {
            Text(q.explanation, style = MaterialTheme.typography.bodySmall, color = c.text,
                modifier = Modifier.fillMaxWidth().background(c.surf2, RoundedCornerShape(12.dp)).padding(12.dp))
        }
    }
}

@Composable
private fun SourcesFooter(sources: List<String>) {
    val c = AppTheme.colors
    Row(Modifier.padding(top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Outlined.Shield, null, tint = c.muted, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(8.dp))
        Text(
            tr(
                "Sirf verified official sources${if (sources.isEmpty()) "" else " (${sources.joinToString()})"} se. Har item ka source link upar hai. Galti dikhe to 🚩 se report karo — team 24 ghante me check karti hai.",
                "Only verified official sources${if (sources.isEmpty()) "" else " (${sources.joinToString()})"}. Each item links to its source. Spot a mistake? Report it with 🚩 — the team checks within 24 hours.",
            ),
            style = MaterialTheme.typography.bodySmall, color = c.muted,
        )
    }
}

@Composable
private fun CaSkeleton() {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { repeat(4) { Box(Modifier.width(70.dp).height(34.dp).shimmer(17.dp)) } }
        repeat(4) { SkeletonCard(3) }
    }
}

@Composable
private fun CaReportDialog(isQuestion: Boolean, onDismiss: () -> Unit, onSubmit: (String, String?) -> Unit) {
    val c = AppTheme.colors
    val reasons = buildList {
        add("WRONG_FACT" to tr("Fact galat hai", "Wrong fact"))
        if (isQuestion) add("WRONG_ANSWER" to tr("Answer galat hai", "Wrong answer"))
        add("OUTDATED" to tr("Purani / outdated news", "Outdated news"))
        add("TYPO" to tr("Typo / spelling", "Typo / spelling"))
        add("BROKEN_LINK" to tr("Source link nahi khul raha", "Source link broken"))
        add("OTHER" to tr("Kuch aur", "Something else"))
    }
    var reason by remember { mutableStateOf(reasons[0].first) }
    var comment by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = c.surf,
        title = { Text(if (isQuestion) tr("Question report karo", "Report question") else tr("News item report karo", "Report news item"), color = c.text) },
        text = {
            Column {
                reasons.forEach { (code, label) ->
                    Row(Modifier.fillMaxWidth().clickable { reason = code }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = reason == code, onClick = { reason = code }, colors = RadioButtonDefaults.colors(selectedColor = c.priBtn))
                        Text(label, color = c.text)
                    }
                }
                OutlinedTextField(
                    value = comment, onValueChange = { if (it.length <= 300) comment = it },
                    label = { Text(tr("Sahi jaankari / comment (optional)", "Correct info / comment (optional)")) }, modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSubmit(reason, comment.ifBlank { null }) }) { Text(tr("Bhejo", "Send"), color = c.hlText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "Cancel"), color = c.muted) } },
    )
}
