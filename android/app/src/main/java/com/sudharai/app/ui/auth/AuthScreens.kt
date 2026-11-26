package com.sudharai.app.ui.auth

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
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
import com.sudharai.app.core.Exams
import com.sudharai.app.data.remote.ExamOptionDto
import com.sudharai.app.data.remote.OnboardRequest
import com.sudharai.app.data.remote.UserDto
import com.sudharai.app.data.remote.appError
import com.sudharai.app.ui.components.*
import com.sudharai.app.ui.theme.SColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// ---------------- Login ----------------

class LoginViewModel(private val c: AppContainer) : ViewModel() {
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
    val ctx = LocalContext.current
    val loading by vm.loading.collectAsState()
    val error by vm.error.collectAsState()
    Column(
        Modifier.fillMaxSize().background(SColors.Card).padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("SudharAI", fontSize = 36.sp, fontWeight = FontWeight.Bold, color = SColors.Blue)
        Spacer(Modifier.height(8.dp))
        Text("Galti pakdo. Score sudharo. Selection pao.", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(24.dp))
        SheetCard {
            listOf(
                "Har galti ka reason: Concept Gap, Calculation Trap ya Time Trap",
                "Photo doubt ka 3-step Hinglish solution",
                "PYQ-Twin practice, sirf SSC pattern pe",
                "Daily high-yield current affairs, 30-sec me",
            ).forEach {
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Outlined.CheckCircle, null, tint = SColors.Emerald, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp)); Text(it)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        notice?.let {
            SheetCard(background = SColors.AmberSoft, border = SColors.Amber) { Text(it) }
            Spacer(Modifier.height(12.dp))
        }
        if (com.sudharai.app.BuildConfig.DEMO_MODE) {
            SheetCard(background = SColors.EmeraldSoft, border = SColors.Emerald) {
                Text("Demo mode: dummy SSC content, no server needed. Google login skip hoga.", color = SColors.Text)
            }
            Spacer(Modifier.height(12.dp))
        }
        PrimaryButton(
            if (com.sudharai.app.BuildConfig.DEMO_MODE) "Continue (Demo Login)" else "Continue with Google",
            onClick = { vm.signIn(ctx, onSignedIn) }, loading = loading,
        )
        error?.let { Spacer(Modifier.height(10.dp)); Text(it, color = SColors.Red) }
        Spacer(Modifier.height(16.dp))
        Text(
            "Continue karke aap Terms aur Privacy Policy accept karte ho. Ek account ek hi phone pe active rehta hai.",
            style = MaterialTheme.typography.bodySmall, color = SColors.TextMuted,
        )
    }
}

// ---------------- Onboarding ----------------

class OnboardingViewModel(private val c: AppContainer, val exams: List<ExamOptionDto>) : ViewModel() {
    val saving = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val notified = MutableStateFlow(setOf<String>())

    fun notifyMe(code: String) {
        notified.value = notified.value + code
        viewModelScope.launch { c.auth.notifyMe(code) }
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

@Composable
fun OnboardingScreen(vm: OnboardingViewModel, onDone: (UserDto) -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    var exam by remember { mutableStateOf<String?>(null) }
    var date by remember { mutableStateOf<LocalDate?>(null) }
    var hours by remember { mutableFloatStateOf(4f) }
    val saving by vm.saving.collectAsState()
    val error by vm.error.collectAsState()
    val notified by vm.notified.collectAsState()
    val ctx = LocalContext.current

    Column(Modifier.fillMaxSize().background(SColors.Card).verticalScroll(rememberScrollState()).padding(20.dp)) {
        // Step indicator
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { i -> ProgressBar(if (i <= step) 1f else 0f, SColors.Blue, Modifier.weight(1f)) }
        }
        Spacer(Modifier.height(20.dp))
        SheetCard {
            when (step) {
                0 -> {
                    Text("Kaunsa exam target hai?", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(12.dp))
                    vm.exams.forEach { e ->
                        val selected = exam == e.code
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) SColors.Blue else SColors.Border),
                            color = if (e.active) SColors.Canvas else SColors.Card,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                .clickable(enabled = e.active) { exam = e.code },
                        ) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (!e.active) Icon(Icons.Outlined.Lock, null, tint = SColors.TextMuted, modifier = Modifier.size(18.dp).padding(end = 4.dp))
                                Text(e.name, Modifier.weight(1f), color = if (e.active) SColors.Text else SColors.TextMuted)
                                if (!e.active) {
                                    Chip("Coming Soon", SColors.Amber, SColors.AmberSoft)
                                    Spacer(Modifier.width(8.dp))
                                    TextButton(onClick = { vm.notifyMe(e.code) }, enabled = e.code !in notified) {
                                        Text(if (e.code in notified) "Notified" else "Notify Me")
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton("Next", onClick = { step = 1 }, enabled = exam != null)
                }
                1 -> {
                    Text("Exam date kab hai?", style = MaterialTheme.typography.titleLarge)
                    Text("Pakka nahi pata? Expected date daal do, baad me badal sakte ho.", color = SColors.TextMuted)
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = {
                            val d = date ?: LocalDate.now().plusMonths(4)
                            DatePickerDialog(ctx, { _, y, m, day -> date = LocalDate.of(y, m + 1, day) }, d.year, d.monthValue - 1, d.dayOfMonth)
                                .apply { datePicker.minDate = System.currentTimeMillis() }.show()
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) {
                        Icon(Icons.Outlined.CalendarMonth, null); Spacer(Modifier.width(8.dp))
                        Text(date?.format(DateTimeFormatter.ofPattern("d MMM yyyy")) ?: "Date select karo")
                    }
                    Spacer(Modifier.height(16.dp))
                    Row { SecondaryButton("Back", { step = 0 }); Spacer(Modifier.width(8.dp)); PrimaryButton("Next", { step = 2 }, enabled = date != null) }
                }
                else -> {
                    Text("Roz kitne ghante padh sakte ho?", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(16.dp))
                    Text("${hours.toInt()} ghante / din", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = SColors.Blue)
                    Slider(value = hours, onValueChange = { hours = it }, valueRange = 1f..12f, steps = 10)
                    Spacer(Modifier.height(16.dp))
                    error?.let { Text(it, color = SColors.Red); Spacer(Modifier.height(8.dp)) }
                    PrimaryButton(
                        "Start 10-Min Diagnostic Test",
                        onClick = { vm.save(exam!!, date!!, hours.toInt(), onDone) },
                        loading = saving,
                    )
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton("Back", { step = 1 }, Modifier.fillMaxWidth())
                }
            }
        }
    }
}
