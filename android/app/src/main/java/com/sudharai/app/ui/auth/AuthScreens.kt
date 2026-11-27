package com.sudharai.app.ui.auth

import com.sudharai.app.core.tr
import com.sudharai.app.core.AppLang
import com.sudharai.app.core.Lang
import android.Manifest
import android.app.DatePickerDialog
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sudharai.app.AppContainer
import com.sudharai.app.BuildConfig
import com.sudharai.app.core.Exams
import com.sudharai.app.data.remote.ExamOptionDto
import com.sudharai.app.data.remote.OnboardRequest
import com.sudharai.app.data.remote.UserDto
import com.sudharai.app.data.remote.appError
import com.sudharai.app.ui.components.*
import com.sudharai.app.ui.theme.AppTheme
import com.sudharai.app.ui.theme.Display
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val IST = ZoneId.of("Asia/Kolkata")
private val DATE_FMT = DateTimeFormatter.ofPattern("d MMM yyyy")

// ---------------- Login ----------------

class LoginViewModel(private val c: AppContainer) : ViewModel() {
    fun setLanguage(l: AppLang) { Lang.current = l; viewModelScope.launch { c.settings.setLanguage(l) } }
    val loading = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)

    fun signIn(activityContext: Context, onDone: (UserDto) -> Unit) {
        viewModelScope.launch {
            loading.value = true; error.value = null
            c.auth.signInWithGoogle(activityContext)
                .onSuccess(onDone)
                .onFailure { error.value = it.appError.userMessage }
            loading.value = false
        }
    }
}

@Composable
fun LoginScreen(vm: LoginViewModel, notice: String?, onSignedIn: (UserDto) -> Unit) {
    val c = AppTheme.colors
    val ctx = LocalContext.current
    val loading by vm.loading.collectAsState()
    val error by vm.error.collectAsState()
    val float = rememberInfiniteTransition(label = "float")
    val f1 by float.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "f1")
    val f2 by float.animateFloat(0f, 1f, infiniteRepeatable(tween(3800, 600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "f2")

    Column(Modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Segmented(
                listOf(AppLang.HINGLISH to "Hinglish", AppLang.ENGLISH to "English"), Lang.current,
                { vm.setLanguage(it) }, Modifier.width(220.dp),
            )
        }
        Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(24.dp)).background(c.priSoft)) {
            Surface(
                shape = RoundedCornerShape(16.dp), color = c.surf, shadowElevation = 10.dp,
                modifier = Modifier.align(Alignment.Center).width(230.dp).offset(y = (-6 * f1).dp),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("Q7 · Algebra", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    Text("x + 1/x = 3, x³ + 1/x³ = ?", style = MaterialTheme.typography.titleSmall, color = c.text, modifier = Modifier.padding(vertical = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("18" to true, "27" to false, "24" to false).forEach { (o, right) ->
                            Box(
                                Modifier.weight(1f).background(if (right) c.emSoft else c.surf2, RoundedCornerShape(8.dp)).padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) { Text(o, color = if (right) c.em else c.text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
            Pill("Concept Gap", c.red, c.redSoft, Modifier.align(Alignment.TopStart).padding(14.dp).offset(y = (-8 * f2).dp))
            Pill("Time Trap +18s", c.pl, c.plSoft, Modifier.align(Alignment.TopEnd).padding(18.dp).offset(y = (8 * f1).dp))
            Pill("+2 marks", c.em, c.emSoft, Modifier.align(Alignment.BottomEnd).padding(18.dp).offset(y = (-6 * f2).dp))
        }
        Column {
            Text(tr("Har galti ka reason pakdo.", "Find the reason behind every mistake."), style = MaterialTheme.typography.headlineMedium, color = c.text)
            Spacer(Modifier.height(8.dp))
            Text(tr("SSC CGL & CHSL ke liye AI mentor — diagnosis, PYQ-twin practice aur Hinglish doubt solver.", "AI mentor for SSC CGL & CHSL — diagnosis, PYQ-twin practice and a step-by-step doubt solver."), style = MaterialTheme.typography.bodyLarge, color = c.muted)
        }
        listOf(
            Icons.Outlined.TrackChanges to tr("Har galti ka reason: Concept, Calculation ya Time Trap", "Every mistake tagged: Concept, Calculation or Time Trap"),
            Icons.Outlined.Forum to tr("Photo ya chat se doubt — step-by-step Hinglish me", "Ask doubts by photo or chat — step by step"),
            Icons.Outlined.EmojiEvents to tr("XP, levels aur daily challenge — padhai me maza", "XP, levels and a daily challenge — make study fun"),
        ).forEach { (icon, text) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(icon, c.hlText, c.surf2, 38.dp, 18.dp)
                Spacer(Modifier.width(12.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium, color = c.text)
            }
        }
        notice?.let { SheetCard(background = c.amSoft, border = c.am) { Text(it, color = c.text) } }
        if (BuildConfig.DEMO_MODE) {
            SheetCard(background = c.emSoft, border = c.em) { Text(tr("Demo mode: dummy SSC content, server ki zaroorat nahi. Google login skip hoga.", "Demo mode: sample SSC content, no server needed. Google login is skipped."), color = c.text, style = MaterialTheme.typography.bodySmall) }
        }
        Surface(
            onClick = { vm.signIn(ctx, onSignedIn) }, enabled = !loading,
            shape = RoundedCornerShape(14.dp), color = c.surf, border = BorderStroke(1.dp, c.border),
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = c.hl, strokeWidth = 2.dp)
                else {
                    Box(Modifier.size(26.dp).background(c.priBtn, CircleShape), contentAlignment = Alignment.Center) {
                        Text("G", color = c.onBtn, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(if (BuildConfig.DEMO_MODE) "Continue (Demo Login)" else "Continue with Google", style = MaterialTheme.typography.labelLarge, color = c.text)
                }
            }
        }
        error?.let { Text(it, color = c.red, style = MaterialTheme.typography.bodySmall) }
        Text(tr("Continue karke aap Terms & Privacy accept karte ho. Ek account, ek phone.", "By continuing you accept the Terms & Privacy Policy. One account, one phone."), style = MaterialTheme.typography.bodySmall, color = c.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

// ---------------- Onboarding ----------------

class OnboardingViewModel(private val c: AppContainer, val exams: List<ExamOptionDto>) : ViewModel() {
    val saving = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val notified = MutableStateFlow(setOf<String>())

    fun toggleNotify(code: String) {
        val on = code !in notified.value
        notified.value = if (on) notified.value + code else notified.value - code
        if (on) viewModelScope.launch { c.auth.notifyMe(code) }
    }

    fun save(exam: String, date: LocalDate, hours: Int, onDone: (UserDto) -> Unit) {
        viewModelScope.launch {
            saving.value = true; error.value = null
            c.auth.onboard(OnboardRequest(exam, date.toString(), hours, notified.value.toList()))
                .onSuccess(onDone)
                .onFailure { error.value = it.appError.userMessage }
            saving.value = false
        }
    }
}

val DefaultExams = listOf(
    ExamOptionDto(Exams.SSC_CGL, "SSC CGL", true),
    ExamOptionDto(Exams.SSC_CHSL, "SSC CHSL", true),
    ExamOptionDto("BANKING", "Banking (IBPS / SBI)", false),
    ExamOptionDto("RAILWAYS", "Railways (RRB NTPC)", false),
    ExamOptionDto("UPSC", "UPSC", false),
    ExamOptionDto("STATE_PSC", "State PSCs", false),
)

private data class DateOpt(val key: String, val label: String, val months: Long)
private val DATE_OPTS = listOf(DateOpt("m3", tr("3 mahine me", "In 3 months"), 3), DateOpt("m6", tr("6 mahine me", "In 6 months"), 6), DateOpt("y1", tr("1 saal me", "In 1 year"), 12), DateOpt("unsure", tr("Pata nahi abhi", "Not sure yet"), 6))
private val HOURS = listOf(1, 2, 3, 4, 6, 8)
private fun qsPerDay(h: Int) = h * 5

@Composable
fun OnboardingScreen(vm: OnboardingViewModel, userName: String, onDone: (UserDto) -> Unit) {
    val c = AppTheme.colors
    val ctx = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    var exam by rememberSaveable { mutableStateOf<String?>(null) }
    var dateKey by rememberSaveable { mutableStateOf<String?>(null) }
    var customDate by rememberSaveable { mutableStateOf<String?>(null) }
    var hours by rememberSaveable { mutableStateOf<Int?>(null) }
    val saving by vm.saving.collectAsState()
    val error by vm.error.collectAsState()
    val notified by vm.notified.collectAsState()
    val today = LocalDate.now(IST)
    val examDate: LocalDate? = customDate?.let { LocalDate.parse(it) } ?: DATE_OPTS.find { it.key == dateKey }?.let { today.plusMonths(it.months) }
    val canNext = when (step) { 0 -> exam != null; 1 -> examDate != null; 2 -> hours != null; else -> true }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun finish() {
        // Reminders need notification permission on Android 13+: ask in context, right before we start.
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        vm.save(exam!!, examDate!!, hours!!, onDone)
    }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp)) {
                if (step > 0) IconSquareButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", { step-- }, size = 42.dp)
            }
            Spacer(Modifier.width(12.dp))
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(4) { i -> ProgressBar(if (i <= step) 1f else 0f, c.hl, Modifier.weight(1f), height = 6.dp, track = c.border) }
            }
            Text("${step + 1}/4", style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.width(42.dp), textAlign = TextAlign.End)
        }
        AnimatedContent(
            targetState = step, modifier = Modifier.weight(1f),
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(380)) { it / 3 * dir } + fadeIn(tween(380))) togetherWith
                    (slideOutHorizontally(tween(300)) { -it / 3 * dir } + fadeOut(tween(250)))
            },
            label = "onb",
        ) { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 12.dp)) {
                when (s) {
                    0 -> {
                        Text(tr("Kaunsa exam crack karna hai?", "Which exam are you preparing for?"), style = MaterialTheme.typography.headlineMedium, color = c.text)
                        Spacer(Modifier.height(6.dp))
                        Text(tr("Abhi SSC active hai. Baaki exams jaldi aa rahe hain.", "SSC is live now. Other exams are coming soon."), color = c.muted)
                        Spacer(Modifier.height(18.dp))
                        val active = vm.exams.filter { it.active }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            active.forEach { e ->
                                val on = exam == e.code
                                SelectableCard(on, { exam = e.code }, Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(e.name, fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = c.text, modifier = Modifier.weight(1f))
                                        Box(
                                            Modifier.size(22.dp).background(if (on) c.priBtn else Color.Transparent, CircleShape)
                                                .then(if (on) Modifier else Modifier.background(c.surf2, CircleShape)),
                                            contentAlignment = Alignment.Center,
                                        ) { if (on) Icon(Icons.Outlined.Check, null, tint = c.onBtn, modifier = Modifier.size(14.dp)) }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(if (e.code == Exams.SSC_CGL) "Graduate level · Tier 1 & 2" else "12th pass level · Tier 1", style = MaterialTheme.typography.bodySmall, color = c.muted)
                                }
                            }
                        }
                        Spacer(Modifier.height(22.dp))
                        SectionLabel("Coming soon")
                        SheetCard(padding = 0.dp) {
                            vm.exams.filter { !it.active }.forEachIndexed { i, e ->
                                if (i > 0) HorizontalDivider(color = c.border)
                                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.Lock, null, tint = c.muted, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(e.name, color = c.muted, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    val on = e.code in notified
                                    Surface(
                                        onClick = { vm.toggleNotify(e.code) }, shape = RoundedCornerShape(50),
                                        color = if (on) c.emSoft else Color.Transparent, border = BorderStroke(1.dp, if (on) c.em else c.border),
                                    ) {
                                        Text(if (on) "Notified" else "Notify me", color = if (on) c.em else c.text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        Text(tr("Exam kab hai?", "When is your exam?"), style = MaterialTheme.typography.headlineMedium, color = c.text)
                        Spacer(Modifier.height(6.dp))
                        Text(tr("Andaaza bhi chalega — baad me Settings me badal sakte ho.", "A rough guess is fine — you can change it later in Settings."), color = c.muted)
                        Spacer(Modifier.height(18.dp))
                        DATE_OPTS.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                                row.forEach { o ->
                                    SelectableCard(dateKey == o.key && customDate == null, { dateKey = o.key; customDate = null }, Modifier.weight(1f)) {
                                        Text(o.label, style = MaterialTheme.typography.titleMedium, color = c.text)
                                        Text(if (o.key == "unsure") tr("Hum 6 mahine maan lenge", "We'll assume 6 months") else "~" + today.plusMonths(o.months).format(DATE_FMT), style = MaterialTheme.typography.bodySmall, color = c.muted)
                                    }
                                }
                            }
                        }
                        TextButton(onClick = {
                            val d = examDate ?: today.plusMonths(4)
                            DatePickerDialog(ctx, { _, y, m, day -> customDate = LocalDate.of(y, m + 1, day).toString(); dateKey = null }, d.year, d.monthValue - 1, d.dayOfMonth)
                                .apply { datePicker.minDate = System.currentTimeMillis() }.show()
                        }) {
                            Icon(Icons.Outlined.CalendarMonth, null, tint = c.hlText); Spacer(Modifier.width(6.dp))
                            Text(tr("Exact date pata hai? Calendar se chuno", "Know the exact date? Pick it from the calendar"), color = c.hlText)
                        }
                        AnimatedVisibility(examDate != null, enter = scaleIn(spring(dampingRatio = .55f)) + fadeIn()) {
                            val d = examDate ?: today
                            SheetCard(background = c.priSoft, border = c.priSoft, modifier = Modifier.padding(top = 10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.TrackChanges, null, tint = c.hlText, modifier = Modifier.size(28.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text("Target: ${d.format(DATE_FMT)}", style = MaterialTheme.typography.titleMedium, color = c.text)
                                        Text(tr("${ChronoUnit.DAYS.between(today, d)} din · roz thoda-thoda, pakka result", "${ChronoUnit.DAYS.between(today, d)} days · a little every day adds up"), style = MaterialTheme.typography.bodySmall, color = c.muted)
                                    }
                                }
                            }
                        }
                    }
                    2 -> {
                        Text(tr("Roz kitna time de sakte ho?", "How much time can you give daily?"), style = MaterialTheme.typography.headlineMedium, color = c.text)
                        Spacer(Modifier.height(6.dp))
                        Text(tr("Isi hisaab se daily target aur reminders set honge.", "Your daily target and reminders will be set from this."), color = c.muted)
                        Spacer(Modifier.height(18.dp))
                        HOURS.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                                row.forEach { h ->
                                    SelectableCard(hours == h, { hours = h }, Modifier.weight(1f)) {
                                        Text("${h}h", fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = c.text, modifier = Modifier.align(Alignment.CenterHorizontally))
                                        Text(tr("${qsPerDay(h)} Qs/din", "${qsPerDay(h)} Qs/day"), style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.align(Alignment.CenterHorizontally))
                                    }
                                }
                            }
                        }
                        AnimatedVisibility(hours != null, enter = scaleIn(spring(dampingRatio = .55f)) + fadeIn()) {
                            SheetCard(background = c.emSoft, border = c.emSoft, modifier = Modifier.padding(top = 8.dp)) {
                                Text(tr("Aapka daily plan", "Your daily plan"), style = MaterialTheme.typography.titleSmall, color = c.em)
                                Text(tr("${qsPerDay(hours ?: 1)} practice Qs + 1 weak-topic drill + CA capsule roz", "${qsPerDay(hours ?: 1)} practice Qs + 1 weak-topic drill + CA capsule daily"), style = MaterialTheme.typography.bodyMedium, color = c.text)
                            }
                        }
                    }
                    else -> {
                        val pop = remember { Animatable(0.3f) }
                        LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = .45f, stiffness = Spring.StiffnessLow)) }
                        Column(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.scale(pop.value).size(100.dp).background(c.emSoft, CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Check, null, tint = c.em, modifier = Modifier.size(52.dp))
                            }
                            Spacer(Modifier.height(18.dp))
                            Text(tr("Plan ready", "You're all set") + ", ${userName.substringBefore(' ')}!", style = MaterialTheme.typography.headlineMedium, color = c.text, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(6.dp))
                            Text(tr("Ab 10-min diagnostic se aapki asli weak spots pakadte hain. Isse +50 XP bhi milega!", "Now a 10-min diagnostic will find your real weak spots. You also get +50 XP!"), color = c.muted, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(18.dp))
                            SheetCard(padding = 0.dp) {
                                listOf(
                                    "Exam" to Exams.label(exam),
                                    "Target date" to (examDate?.format(DATE_FMT) ?: "—"),
                                    tr("Roz ka time", "Daily time") to tr("${hours ?: 0} ghante", "${hours ?: 0} hours"),
                                ).forEachIndexed { i, (k, v) ->
                                    if (i > 0) HorizontalDivider(color = c.border)
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp)) {
                                        Text(k, color = c.muted, modifier = Modifier.weight(1f))
                                        Text(v, color = c.text, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.padding(start = 22.dp, end = 22.dp, bottom = 20.dp, top = 8.dp)) {
            error?.let { Text(it, color = c.red, style = MaterialTheme.typography.bodySmall); Spacer(Modifier.height(8.dp)) }
            PrimaryButton(
                if (step == 3) "Start 10-min diagnostic" else "Continue",
                onClick = { if (step < 3) step++ else finish() },
                enabled = canNext, loading = saving,
            )
        }
    }
}
