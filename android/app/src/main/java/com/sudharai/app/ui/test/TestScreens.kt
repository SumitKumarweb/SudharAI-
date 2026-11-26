package com.sudharai.app.ui.test

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sudharai.app.data.remote.AppError
import com.sudharai.app.data.remote.QuestionDto
import com.sudharai.app.data.remote.SubmitResponse
import com.sudharai.app.ui.components.*
import com.sudharai.app.ui.theme.SColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TestRunnerScreen(
    vm: TestRunnerViewModel,
    title: String,
    onExit: () -> Unit,
    onUpgrade: () -> Unit,
) {
    val state by vm.state.collectAsState()
    val online by vm.online.collectAsState()
    var confirmExit by remember { mutableStateOf(false) }
    var confirmSubmit by remember { mutableStateOf(false) }
    var reportFor by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    var snackMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(snackMsg) { snackMsg?.let { snackbar.showSnackbar(it); snackMsg = null } }

    BackHandler(enabled = state is RunnerState.Running) { confirmExit = true }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = { if (state is RunnerState.Running) confirmExit = true else onExit() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    (state as? RunnerState.Running)?.remainingSec?.let { rem ->
                        Chip(fmt(rem), if (rem < 60) SColors.Red else SColors.Blue, if (rem < 60) SColors.RedSoft else SColors.BlueSoft)
                        Spacer(Modifier.width(12.dp))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SColors.Canvas),
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (!online && state is RunnerState.Running) OfflineBanner()
            when (val s = state) {
                RunnerState.Loading -> LoadingState("Questions aa rahe hain...")
                is RunnerState.Failed -> MessageState(
                    title = if (s.error is AppError.ProRequired) "Pro Feature" else "Load nahi hua",
                    body = s.error.userMessage,
                    primary = if (s.error is AppError.ProRequired) "Upgrade to Pro Pass" to onUpgrade else "Retry" to { vm.load() },
                    secondary = "Wapas jao" to onExit,
                )
                is RunnerState.Running -> RunningView(s, vm, onReport = { reportFor = it }, onSubmit = { confirmSubmit = true })
                is RunnerState.Done -> ResultView(s.result, s.questions, s.gradedOffline, onReport = { reportFor = it }, onDone = onExit, onUpgrade = onUpgrade)
            }
        }
    }

    if (confirmExit) AlertDialog(
        onDismissRequest = { confirmExit = false },
        title = { Text("Test chhodna hai?") },
        text = { Text("Progress save hai, baad me wahi se resume kar sakte ho.") },
        confirmButton = { TextButton(onClick = { confirmExit = false; onExit() }) { Text("Save & Exit") } },
        dismissButton = {
            TextButton(onClick = { confirmExit = false; vm.discard(); onExit() }) { Text("Discard", color = SColors.Red) }
        },
    )
    if (confirmSubmit) {
        val s = state as? RunnerState.Running
        AlertDialog(
            onDismissRequest = { confirmSubmit = false },
            title = { Text("Submit karein?") },
            text = { Text("${s?.answeredCount ?: 0}/${s?.questions?.size ?: 0} answered. Unanswered questions skipped count honge.") },
            confirmButton = { TextButton(onClick = { confirmSubmit = false; vm.submit() }) { Text("Submit") } },
            dismissButton = { TextButton(onClick = { confirmSubmit = false }) { Text("Review") } },
        )
    }
    reportFor?.let { qid ->
        ReportDialog(onDismiss = { reportFor = null }) { reason, comment ->
            reportFor = null
            vm.report(qid, reason, comment) { snackMsg = it }
        }
    }
}

@Composable
private fun RunningView(s: RunnerState.Running, vm: TestRunnerViewModel, onReport: (String) -> Unit, onSubmit: () -> Unit) {
    val q = s.current
    val spent = s.timeSpent[q.questionId] ?: 0
    val left = q.targetTimeSec - spent
    Column(Modifier.fillMaxSize()) {
        ProgressBar((s.index + 1f) / s.questions.size, SColors.Blue, Modifier.padding(horizontal = 16.dp))
        // Question palette
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(s.questions) { i, item ->
                val answered = s.answers.containsKey(item.questionId)
                Box(
                    Modifier.size(34.dp).background(
                        when { i == s.index -> SColors.Blue; answered -> SColors.EmeraldSoft; else -> SColors.Card }, CircleShape,
                    ).clickable { vm.goTo(i) },
                    contentAlignment = Alignment.Center,
                ) { Text("${i + 1}", color = if (i == s.index) Color.White else SColors.Text, fontSize = 13.sp) }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Q${s.index + 1} • ${q.topic}", color = SColors.TextMuted, modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.Timer, null, tint = if (left < 0) SColors.Red else SColors.TextMuted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    if (left >= 0) "${left}s" else "+${-left}s",
                    color = if (left < 0) SColors.Red else SColors.TextMuted, fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(q.questionText, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(16.dp))
            q.options.forEachIndexed { i, opt ->
                val selected = s.answers[q.questionId] == i
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) SColors.Blue else SColors.Border),
                    color = if (selected) SColors.BlueSoft else SColors.Canvas,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable { vm.select(i) },
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(28.dp).background(if (selected) SColors.Blue else SColors.Card, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Text("${'A' + i}", color = if (selected) Color.White else SColors.Text, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.width(12.dp))
                        Text(opt)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { vm.clearAnswer() }, enabled = s.answers.containsKey(q.questionId)) { Text("Clear answer") }
                TextButton(onClick = { onReport(q.questionId) }) {
                    Icon(Icons.Outlined.Flag, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Report Question")
                }
            }
            s.submitError?.let { Text(it, color = SColors.Red) }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Prev", { vm.goTo(s.index - 1) }, Modifier.weight(1f), enabled = s.index > 0)
            if (s.index < s.questions.lastIndex) {
                PrimaryButton("Next", { vm.goTo(s.index + 1) }, Modifier.weight(1f))
            } else {
                PrimaryButton("Submit", onSubmit, Modifier.weight(1f), loading = s.submitting)
            }
        }
    }
}

@Composable
fun ResultView(
    r: SubmitResponse,
    questions: List<QuestionDto>,
    gradedOffline: Boolean,
    onReport: (String) -> Unit,
    onDone: () -> Unit,
    onUpgrade: () -> Unit,
) {
    val byId = questions.associateBy { it.questionId }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SheetCard {
                Text("Diagnosis Card", style = MaterialTheme.typography.titleLarge)
                if (gradedOffline) Text("Offline graded — online aate hi sync ho jayega.", color = SColors.Amber, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(trim(r.score), fontSize = 40.sp, fontWeight = FontWeight.Bold, color = SColors.Blue)
                    Text(" / ${trim(r.maxScore)} marks", color = SColors.TextMuted, modifier = Modifier.padding(bottom = 8.dp))
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${r.accuracy}%", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = SColors.Emerald)
                        Text("accuracy", color = SColors.TextMuted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("✓ ${r.correct} correct   ✗ ${r.wrong} wrong   – ${r.skipped} skipped  (+2 / −0.5)", color = SColors.TextMuted)
            }
        }
        if (r.detailedAnalytics) {
            item {
                SheetCard {
                    Text("Galti kahan ho rahi hai?", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    val total = (r.errorBreakdown.conceptGap + r.errorBreakdown.calculationTrap + r.errorBreakdown.timeTrap).coerceAtLeast(1)
                    BreakdownRow("Concept Gap", "Concept clear nahi", r.errorBreakdown.conceptGap, total, SColors.Red)
                    BreakdownRow("Calculation Trap", "Jaldi me silly mistake", r.errorBreakdown.calculationTrap, total, SColors.Amber)
                    BreakdownRow("Time Trap", "Target time se 40%+ zyada", r.errorBreakdown.timeTrap, total, SColors.Blue)
                }
            }
            if (r.topWeakTopics.isNotEmpty()) item {
                SheetCard(background = SColors.RedSoft, border = SColors.RedSoft) {
                    Text("Top Weak Topics", style = MaterialTheme.typography.titleMedium)
                    r.topWeakTopics.forEachIndexed { i, t -> Text("${i + 1}. $t", modifier = Modifier.padding(top = 6.dp)) }
                }
            }
        } else item {
            SheetCard(background = SColors.BlueSoft, border = SColors.BlueSoft) {
                Text("Full error classification Pro me", style = MaterialTheme.typography.titleMedium)
                Text("Concept Gap vs Calculation Trap vs Time Trap, har question ke liye.", color = SColors.TextMuted)
                Spacer(Modifier.height(10.dp)); PrimaryButton("Upgrade to Pro Pass", onUpgrade)
            }
        }
        item { SectionTitle("Solutions") }
        items(r.results) { res ->
            val q = byId[res.questionId]
            SheetCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(q?.topic ?: "", color = SColors.TextMuted, modifier = Modifier.weight(1f))
                    ErrorTagChip(res.errorTag)
                }
                Spacer(Modifier.height(6.dp))
                Text(q?.questionText ?: "", fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                q?.options?.forEachIndexed { i, o ->
                    val color = when {
                        i == res.correctIndex -> SColors.Emerald
                        i == res.selectedIndex -> SColors.Red
                        else -> SColors.TextMuted
                    }
                    Text("${'A' + i}. $o" + if (i == res.correctIndex) "  ✓" else if (i == res.selectedIndex) "  (aapka)" else "", color = color)
                }
                Text("Time: ${res.timeTakenSec}s / target ${res.targetTimeSec}s", style = MaterialTheme.typography.bodySmall, color = SColors.TextMuted, modifier = Modifier.padding(top = 6.dp))
                res.explanationHinglish?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, modifier = Modifier.fillMaxWidth().background(SColors.Card, RoundedCornerShape(8.dp)).padding(10.dp))
                }
                TextButton(onClick = { onReport(res.questionId) }) { Text("Report Question") }
            }
        }
        item { PrimaryButton("Done", onDone) }
    }
}

@Composable
private fun BreakdownRow(label: String, hint: String, count: Int, total: Int, color: Color) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Row {
            Box(Modifier.size(10.dp).background(color, CircleShape).align(Alignment.CenterVertically))
            Spacer(Modifier.width(8.dp))
            Text(label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("$count")
        }
        Text(hint, style = MaterialTheme.typography.bodySmall, color = SColors.TextMuted)
        Spacer(Modifier.height(4.dp))
        ProgressBar(count.toFloat() / total, color)
    }
}

@Composable
fun ReportDialog(onDismiss: () -> Unit, onSubmit: (String, String?) -> Unit) {
    val reasons = listOf(
        "INCORRECT_ANSWER" to "Incorrect Answer",
        "TYPO_FORMATTING" to "Typo / Formatting Error",
        "OUT_OF_SYLLABUS" to "Out of Syllabus",
    )
    var reason by remember { mutableStateOf(reasons[0].first) }
    var comment by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report Question") },
        text = {
            Column {
                reasons.forEach { (code, label) ->
                    Row(Modifier.fillMaxWidth().clickable { reason = code }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = reason == code, onClick = { reason = code }); Text(label)
                    }
                }
                OutlinedTextField(
                    value = comment, onValueChange = { if (it.length <= 300) comment = it },
                    label = { Text("Comment (optional)") }, modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSubmit(reason, comment.ifBlank { null }) }) { Text("Send") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun fmt(sec: Int) = "%d:%02d".format(sec / 60, sec % 60)
private fun trim(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else d.toString()
