package com.sudharai.app.ui.test

import com.sudharai.app.core.tr
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sudharai.app.data.remote.AppError
import com.sudharai.app.data.remote.QuestionDto
import com.sudharai.app.data.remote.SubmitResponse
import com.sudharai.app.data.repo.TestKind
import com.sudharai.app.ui.components.*
import com.sudharai.app.ui.theme.AppColors
import com.sudharai.app.ui.theme.AppTheme
import com.sudharai.app.ui.theme.Brand
import com.sudharai.app.ui.theme.Display
import kotlin.random.Random

private fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) { if (ctx is Activity) return ctx; ctx = ctx.baseContext }
    return null
}

@Composable
fun TestRunnerScreen(vm: TestRunnerViewModel, title: String, onExit: () -> Unit, onUpgrade: () -> Unit) {
    val c = AppTheme.colors
    val state by vm.state.collectAsState()
    val online by vm.online.collectAsState()
    var confirmExit by remember { mutableStateOf(false) }
    var confirmSubmit by remember { mutableStateOf(false) }
    var reportFor by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    var snackMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(snackMsg) { snackMsg?.let { snackbar.showSnackbar(it); snackMsg = null } }
    val running = state is RunnerState.Running

    // Mock test runs in landscape; everything else (incl. its result) in the app's default orientation.
    val landscape = vm.kind == TestKind.MOCK && running
    val activity = LocalContext.current.findActivity()
    DisposableEffect(landscape) {
        if (landscape) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            if (landscape) activity?.requestedOrientation =
                if (activity != null && activity.resources.configuration.smallestScreenWidthDp < 600) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    BackHandler(enabled = running) { confirmExit = true }

    Scaffold(containerColor = c.bg, snackbarHost = { SnackbarHost(snackbar) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (!online && running) OfflineBanner()
            when (val s = state) {
                RunnerState.Loading -> QuestionSkeleton()
                is RunnerState.Failed -> MessageState(
                    title = if (s.error is AppError.ProRequired) "Pro feature" else tr("Load nahi hua", "Couldn't load"),
                    body = s.error.userMessage,
                    primary = if (s.error is AppError.ProRequired) "Upgrade to Pro Pass" to onUpgrade else "Retry" to { vm.load() },
                    secondary = tr("Wapas jao", "Go back") to onExit,
                )
                is RunnerState.Running -> if (vm.kind == TestKind.MOCK) MockLandscape(s, vm, title, onClose = { confirmExit = true }, onSubmit = { confirmSubmit = true })
                    else PortraitRunner(s, vm, title, onClose = { confirmExit = true }, onReport = { reportFor = it }, onSubmit = { confirmSubmit = true })
                is RunnerState.Done -> ResultView(s.result, s.questions, s.gradedOffline, title, onReport = { reportFor = it }, onDone = onExit, onUpgrade = onUpgrade)
            }
        }
    }

    if (confirmExit) AlertDialog(
        onDismissRequest = { confirmExit = false }, containerColor = c.surf,
        title = { Text(tr("Test chhodna hai?", "Leave the test?"), color = c.text) },
        text = { Text(tr("Progress save hai — baad me wahi se resume kar sakte ho.", "Your progress is saved — you can resume from here later."), color = c.text) },
        confirmButton = { TextButton(onClick = { confirmExit = false; onExit() }) { Text("Save & Exit", color = c.hlText) } },
        dismissButton = { TextButton(onClick = { confirmExit = false; vm.discard(); onExit() }) { Text("Discard", color = c.red) } },
    )
    if (confirmSubmit) {
        val s = state as? RunnerState.Running
        AlertDialog(
            onDismissRequest = { confirmSubmit = false }, containerColor = c.surf,
            title = { Text(tr("Submit karein?", "Submit now?"), color = c.text) },
            text = {
                Text(
                    "${s?.answeredCount ?: 0}/${s?.questions?.size ?: 0} answered" + (if ((s?.marked?.size ?: 0) > 0) ", ${s?.marked?.size} marked for review" else "") +
                        tr(". Unanswered questions skipped count honge.", ". Unanswered questions will count as skipped."), color = c.text,
                )
            },
            confirmButton = { TextButton(onClick = { confirmSubmit = false; vm.submit() }) { Text("Submit", color = c.hlText) } },
            dismissButton = { TextButton(onClick = { confirmSubmit = false }) { Text("Review", color = c.muted) } },
        )
    }
    reportFor?.let { qid -> ReportDialog(onDismiss = { reportFor = null }) { reason, comment -> reportFor = null; vm.report(qid, reason, comment) { snackMsg = it } } }
}

@Composable
private fun TimerChip(s: RunnerState.Running, big: Boolean = false) {
    val c = AppTheme.colors
    val countdown = s.remainingSec
    val low = countdown != null && countdown < 60
    val pulse = rememberInfiniteTransition(label = "p").animateFloat(1f, .45f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "a")
    Row(
        Modifier.background(if (low) c.redSoft else if (countdown != null) c.priSoft else c.surf2, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp).semantics { contentDescription = if (countdown != null) "Time left ${formatClock(countdown)}" else "Total time ${formatClock(s.totalElapsed)}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Timer, null, tint = if (low) c.red else if (countdown != null) c.hlText else c.muted, modifier = Modifier.size(if (big) 18.dp else 15.dp).alpha(if (low) pulse.value else 1f))
        Spacer(Modifier.width(6.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(if (countdown != null) "Time left" else "Total time", fontSize = 9.sp, color = c.muted)
            Text(formatClock(countdown ?: s.totalElapsed), fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = if (big) 22.sp else 16.sp, color = if (low) c.red else c.text)
        }
    }
}


@Composable
private fun OptionRow(text: String, index: Int, selected: Boolean, compact: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    Surface(
        onClick = onClick, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        color = if (selected) c.priSoft else c.surf, border = BorderStroke(2.dp, if (selected) c.priBtn else c.border),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(if (compact) 26.dp else 30.dp).background(if (selected) c.priBtn else c.surf2, CircleShape), contentAlignment = Alignment.Center) {
                Text("${'A' + index}", color = if (selected) c.onBtn else c.text, fontWeight = FontWeight.Bold, fontSize = if (compact) 12.sp else 14.sp)
            }
            Spacer(Modifier.width(12.dp))
            Text(text, color = c.text, style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun PortraitRunner(s: RunnerState.Running, vm: TestRunnerViewModel, title: String, onClose: () -> Unit, onReport: (String) -> Unit, onSubmit: () -> Unit) {
    val c = AppTheme.colors
    val q = s.current
    val spent = s.timeSpent[q.questionId] ?: 0
    val over = spent > q.targetTimeSec
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconSquareButton(Icons.Outlined.Close, "Exit test", onClose, size = 42.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = c.text, maxLines = 1)
                Text("Question ${s.index + 1} of ${s.questions.size} · ${s.answeredCount} answered", style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            TimerChip(s)
        }
        ProgressBar((s.index + 1f) / s.questions.size, c.hl, Modifier.padding(horizontal = 16.dp), height = 4.dp, track = c.border)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(s.questions) { i, item ->
                val cur = i == s.index; val done = s.answers.containsKey(item.questionId)
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(if (cur) c.priBtn else if (done) c.emSoft else c.surf)
                        .border(2.dp, if (cur) c.priBtn else if (done) c.em else c.border, CircleShape).clickable { vm.goTo(i) }
                        .semantics { contentDescription = "Question ${i + 1}" },
                    contentAlignment = Alignment.Center,
                ) { Text("${i + 1}", color = if (cur) c.onBtn else c.text, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${q.topic} · +2 / −0.5", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.weight(1f))
                Pill("${formatClock(spent)} / ${formatClock(q.targetTimeSec)}", if (over) c.red else c.muted, if (over) c.redSoft else c.surf2)
            }
            Spacer(Modifier.height(10.dp))
            Text(q.questionText, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = c.text)
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                q.options.forEachIndexed { i, opt -> OptionRow(opt, i, s.answers[q.questionId] == i, false, { vm.select(i) }) }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { vm.clearAnswer() }, enabled = s.answers.containsKey(q.questionId)) { Text("Clear answer", color = c.muted) }
                TextButton(onClick = { onReport(q.questionId) }) {
                    Icon(Icons.Outlined.Flag, null, tint = c.muted, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Report question", color = c.muted)
                }
            }
            s.submitError?.let { Text(it, color = c.red) }
        }
        HorizontalDivider(color = c.border)
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Prev", { vm.goTo(s.index - 1) }, Modifier.weight(1f), enabled = s.index > 0)
            if (s.index < s.questions.lastIndex) PrimaryButton("Next", { vm.goTo(s.index + 1) }, Modifier.weight(2f))
            else PrimaryButton("Submit test", onSubmit, Modifier.weight(2f), loading = s.submitting)
        }
    }
}

/** Landscape mock: top bar with sections + big countdown, question left, palette right. */
@Composable
private fun MockLandscape(s: RunnerState.Running, vm: TestRunnerViewModel, title: String, onClose: () -> Unit, onSubmit: () -> Unit) {
    val c = AppTheme.colors
    val q = s.current
    val sections = s.questions.map { it.subject }.distinct()
    val marked = q.questionId in s.marked
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(c.surf).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconSquareButton(Icons.Outlined.Close, "Exit mock", onClose, size = 38.dp)
            Spacer(Modifier.width(10.dp))
            LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(sections) { _, sec ->
                    val on = q.subject == sec
                    Surface(onClick = { vm.goTo(s.questions.indexOfFirst { it.subject == sec }) }, shape = RoundedCornerShape(8.dp), color = if (on) c.priBtn else Color.Transparent) {
                        Text(shortSubject(sec), color = if (on) c.onBtn else c.muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
            }
            TimerChip(s, big = true)
            Spacer(Modifier.width(8.dp))
            Button(onClick = onSubmit, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = c.priBtn, contentColor = c.onBtn), enabled = !s.submitting) {
                Text("Submit", fontWeight = FontWeight.Bold)
            }
        }
        HorizontalDivider(color = c.border)
        Row(Modifier.weight(1f)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp)) {
                Row {
                    Text("$title · Q${s.index + 1} of ${s.questions.size}", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.weight(1f))
                    Text(tr("Is question pe: ${formatClock(s.timeSpent[q.questionId] ?: 0)}", "On this question: ${formatClock(s.timeSpent[q.questionId] ?: 0)}"), style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
                Spacer(Modifier.height(8.dp))
                Text(q.questionText, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = c.text)
                Spacer(Modifier.height(12.dp))
                q.options.chunked(2).forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        row.forEachIndexed { j, opt ->
                            val i = r * 2 + j
                            OptionRow(opt, i, s.answers[q.questionId] == i, true, { vm.select(i) }, Modifier.weight(1f))
                        }
                    }
                }
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Prev", { vm.goTo(s.index - 1) }, enabled = s.index > 0)
                    OutlinedButton(
                        onClick = { vm.toggleMark() }, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, c.am),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = if (marked) c.amSoft else Color.Transparent, contentColor = c.am),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(if (marked) "Marked" else "Mark for review", fontWeight = FontWeight.SemiBold) }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = { vm.goTo(s.index + 1) }, enabled = s.index < s.questions.lastIndex, shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.priBtn, contentColor = c.onBtn), modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Save & Next", fontWeight = FontWeight.Bold) }
                }
                s.submitError?.let { Text(it, color = c.red, modifier = Modifier.padding(top = 8.dp)) }
            }
            Column(Modifier.width(220.dp).fillMaxHeight().background(c.surf).padding(12.dp)) {
                Text("Question palette", style = MaterialTheme.typography.titleSmall, color = c.text)
                Spacer(Modifier.height(8.dp))
                LazyVerticalGrid(GridCells.Fixed(4), Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(s.questions) { i, item ->
                        val cur = i == s.index; val done = item.questionId in s.answers; val mk = item.questionId in s.marked
                        Box(
                            Modifier.height(36.dp).clip(RoundedCornerShape(8.dp))
                                .background(if (mk) c.amSoft else if (done) c.emSoft else c.surf2)
                                .border(2.dp, if (cur) c.priBtn else if (mk) c.am else if (done) c.em else c.border, RoundedCornerShape(8.dp))
                                .clickable { vm.goTo(i) }.semantics { contentDescription = "Question ${i + 1}" },
                            contentAlignment = Alignment.Center,
                        ) { Text("${i + 1}", color = c.text, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Legend(c.em, "Answered · ${s.answers.size}")
                Legend(c.am, "Marked · ${s.marked.size}")
                Legend(c.surf2, "Not answered · ${s.questions.size - s.answers.size}")
            }
        }
    }
}

@Composable
private fun Legend(color: Color, text: String) {
    val c = AppTheme.colors
    Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, RoundedCornerShape(3.dp)).border(1.dp, c.border, RoundedCornerShape(3.dp)))
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 11.sp, color = c.muted)
    }
}

private fun shortSubject(s: String) = when (s) {
    "Quantitative Aptitude" -> "Quant"
    "General Awareness" -> "GA"
    else -> s
}

// ---------------- Result ----------------

@Composable
fun ResultView(
    r: SubmitResponse, questions: List<QuestionDto>, gradedOffline: Boolean, title: String,
    onReport: (String) -> Unit, onDone: () -> Unit, onUpgrade: () -> Unit,
) {
    val c = AppTheme.colors
    val byId = questions.associateBy { it.questionId }
    val pct = (r.score.coerceAtLeast(0.0) / r.maxScore.coerceAtLeast(1.0)).toFloat()
    val cheer = when { pct >= .7f -> tr("Shabaash!", "Well done!"); pct >= .4f -> tr("Achha try!", "Good try!"); else -> tr("Koi baat nahi, sudharte hain", "No worries, let's improve") }
    Box(Modifier.fillMaxSize()) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(340.dp), contentPadding = PaddingValues(16.dp),
            verticalItemSpacing = 12.dp, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize(),
        ) {
            item {
                SheetCard {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(cheer, style = MaterialTheme.typography.headlineSmall, color = c.text, textAlign = TextAlign.Center)
                        Text("$title" + (if (r.xpEarned > 0) " · +${r.xpEarned} XP" else ""), style = MaterialTheme.typography.bodySmall, color = c.hlText)
                        if (r.challengeCompleted) { Spacer(Modifier.height(6.dp)); Pill("Challenge cleared! +50 XP", c.hlText, c.priSoft) }
                        if (gradedOffline) Text(tr("Offline graded — online aate hi sync ho jayega.", "Graded offline — it will sync when you're back online."), color = c.am, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(10.dp))
                        ProgressRing(pct, 132.dp, 12.dp, c.em, c.surf2) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(trim(r.score), fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, color = c.text)
                                Text("/ ${trim(r.maxScore)} marks", style = MaterialTheme.typography.bodySmall, color = c.muted)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth()) {
                            ResultStat("${r.accuracy.toInt()}%", "Accuracy", c.em, Modifier.weight(1f))
                            ResultStat(formatDuration(r.totalTimeSec), "Total time", c.text, Modifier.weight(1f))
                            ResultStat("${r.correct} / ${r.wrong} / ${r.skipped}", "✓ / ✗ / –", c.text, Modifier.weight(1f))
                        }
                    }
                }
            }
            item {
                if (r.detailedAnalytics) SheetCard {
                    Text(tr("Galti kahan hui?", "Where did you go wrong?"), style = MaterialTheme.typography.titleMedium, color = c.text)
                    Spacer(Modifier.height(10.dp))
                    val total = (r.errorBreakdown.conceptGap + r.errorBreakdown.calculationTrap + r.errorBreakdown.timeTrap).coerceAtLeast(1)
                    BreakdownRow("Concept Gap", tr("concept clear nahi", "concept not clear"), r.errorBreakdown.conceptGap, total, c.red)
                    BreakdownRow("Calculation Trap", tr("jaldi me silly galti", "silly mistake in a rush"), r.errorBreakdown.calculationTrap, total, c.am)
                    BreakdownRow("Time Trap", tr("target se 40%+ zyada", "40%+ over target time"), r.errorBreakdown.timeTrap, total, c.pl)
                    val worst = listOf(tr("Concept gap sabse zyada — explanation padho, phir 5 twins solve karo.", "Mostly concept gaps — read the explanation, then solve 5 twins.") to r.errorBreakdown.conceptGap,
                        tr("Jaldi me galti ho rahi hai — option tick karne se pehle 5 sec check karo.", "You're making rushed mistakes — check for 5 sec before ticking an option.") to r.errorBreakdown.calculationTrap,
                        tr("Time zyada lag raha hai — short-trick drills try karo.", "You're taking too long — try the short-trick drills.") to r.errorBreakdown.timeTrap).maxBy { it.second }
                    Spacer(Modifier.height(4.dp))
                    Text(if (worst.second == 0) tr("Sab sahi aur time pe — agla topic try karo!", "All correct and on time — try the next topic!") else worst.first, style = MaterialTheme.typography.bodySmall, color = c.text,
                        modifier = Modifier.fillMaxWidth().background(c.priSoft, RoundedCornerShape(12.dp)).padding(12.dp))
                    if (r.topWeakTopics.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("Weak topics: " + r.topWeakTopics.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                } else SheetCard(background = c.priSoft, border = c.priSoft) {
                    Text(tr("Full error classification Pro me", "Full error classification in Pro"), style = MaterialTheme.typography.titleMedium, color = c.text)
                    Text(tr("Concept Gap vs Calculation Trap vs Time Trap — har question ke liye.", "Concept Gap vs Calculation Trap vs Time Trap — for every question."), color = c.muted, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(10.dp)); PrimaryButton("Upgrade to Pro Pass", onUpgrade)
                }
            }
            item(span = StaggeredGridItemSpan.FullLine) { Text("Solutions", style = MaterialTheme.typography.titleMedium, color = c.text) }
            items(r.results, key = { it.questionId }) { res ->
                val q = byId[res.questionId]
                SheetCard(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(q?.topic ?: "", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.weight(1f))
                        ErrorTagChip(res.errorTag)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(q?.questionText ?: "", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = c.text)
                    Spacer(Modifier.height(6.dp))
                    q?.options?.forEachIndexed { i, o ->
                        val col = when { i == res.correctIndex -> c.em; i == res.selectedIndex -> c.red; else -> c.muted }
                        Text("${'A' + i}. $o" + if (i == res.correctIndex) "  ✓" else if (i == res.selectedIndex) "  (aapka)" else "", color = col, style = MaterialTheme.typography.bodyMedium)
                    }
                    Text("Time: ${res.timeTakenSec}s / target ${res.targetTimeSec}s", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 6.dp))
                    (if (com.sudharai.app.core.Lang.english) res.explanationEnglish ?: res.explanationHinglish else res.explanationHinglish)?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = c.text, modifier = Modifier.fillMaxWidth().background(c.surf2, RoundedCornerShape(10.dp)).padding(10.dp))
                    }
                    TextButton(onClick = { onReport(res.questionId) }, contentPadding = PaddingValues(0.dp)) { Text("Report question", color = c.muted) }
                }
            }
            item(span = StaggeredGridItemSpan.FullLine) { PrimaryButton("Done", onDone) }
        }
        if (pct >= .5f) Confetti(Modifier.fillMaxWidth().height(320.dp))
    }
}

@Composable
private fun ResultStat(value: String, label: String, color: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = color, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = AppTheme.colors.muted)
    }
}

@Composable
private fun BreakdownRow(label: String, hint: String, count: Int, total: Int, color: Color) {
    val c = AppTheme.colors
    Column(Modifier.padding(vertical = 5.dp)) {
        Row {
            Text(label, fontWeight = FontWeight.SemiBold, color = c.text, style = MaterialTheme.typography.bodyMedium)
            Text(" · $hint", color = c.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(top = 1.dp))
            Text("$count", fontWeight = FontWeight.Bold, color = c.text)
        }
        ProgressBar(count.toFloat() / total, color, Modifier.padding(top = 5.dp))
    }
}

private data class Piece(val x: Float, val w: Float, val color: Color, val speed: Float, val delay: Float, val spin: Float, val drift: Float)

/** One-shot confetti burst (decorative, ~3s). */
@Composable
private fun Confetti(modifier: Modifier) {
    val colors = listOf(Brand.Marigold, Color(0xFF2F7D4E), Color(0xFFC53030), Color(0xFF6B46C1), Color(0xFFC05621))
    val pieces = remember { List(42) { Piece(Random.nextFloat(), 6f + Random.nextFloat() * 6f, colors[it % colors.size], .7f + Random.nextFloat() * .6f, Random.nextFloat() * .35f, 360f + Random.nextFloat() * 540f, Random.nextFloat() * 40f - 20f) } }
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(3000, easing = LinearEasing)) }
    if (t.value >= 1f) return
    Canvas(modifier) {
        pieces.forEach { p ->
            val local = ((t.value - p.delay) / (1f - p.delay)).coerceIn(0f, 1f) * p.speed
            if (local <= 0f) return@forEach
            val y = -20f + local * (size.height + 40f)
            val x = p.x * size.width + p.drift * local * 6f
            val alpha = (1f - local).coerceIn(0f, 1f)
            rotate(p.spin * local, Offset(x, y)) {
                drawRect(p.color.copy(alpha = alpha), Offset(x - p.w / 2, y - 6f), Size(p.w * density * 0.6f, 10f * density))
            }
        }
    }
}

@Composable
fun ReportDialog(onDismiss: () -> Unit, onSubmit: (String, String?) -> Unit) {
    val c = AppTheme.colors
    val reasons = listOf("INCORRECT_ANSWER" to "Incorrect answer", "TYPO_FORMATTING" to "Typo / formatting error", "OUT_OF_SYLLABUS" to "Out of syllabus")
    var reason by remember { mutableStateOf(reasons[0].first) }
    var comment by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = c.surf,
        title = { Text("Report question", color = c.text) },
        text = {
            Column {
                reasons.forEach { (code, label) ->
                    Row(Modifier.fillMaxWidth().clickable { reason = code }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = reason == code, onClick = { reason = code }, colors = RadioButtonDefaults.colors(selectedColor = c.priBtn))
                        Text(label, color = c.text)
                    }
                }
                OutlinedTextField(value = comment, onValueChange = { if (it.length <= 300) comment = it }, label = { Text("Comment (optional)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { onSubmit(reason, comment.ifBlank { null }) }) { Text("Send", color = c.hlText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.muted) } },
    )
}

private fun trim(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else d.toString()
