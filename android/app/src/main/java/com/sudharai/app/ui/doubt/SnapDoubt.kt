package com.sudharai.app.ui.doubt

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.canhub.cropper.CropImageContract
import com.canhub.cropper.CropImageContractOptions
import com.canhub.cropper.CropImageOptions
import com.canhub.cropper.CropImageView
import com.sudharai.app.AppContainer
import com.sudharai.app.core.ImageTools
import com.sudharai.app.data.remote.AppError
import com.sudharai.app.data.remote.DoubtResponse
import com.sudharai.app.data.remote.appError
import com.sudharai.app.ui.components.*
import com.sudharai.app.ui.theme.SColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

sealed interface DoubtState {
    data object Idle : DoubtState
    data class Processing(val stage: String) : DoubtState
    data class Solved(
        val res: DoubtResponse,
        val easier: Map<Int, String> = emptyMap(),
        val loadingStep: Int? = null,
        val stepError: String? = null,
    ) : DoubtState
    data class Failed(val error: AppError) : DoubtState
}

val Subjects = listOf("Quantitative Aptitude", "Reasoning", "English", "General Awareness")

class SnapDoubtViewModel(private val c: AppContainer) : ViewModel() {
    val state = MutableStateFlow<DoubtState>(DoubtState.Idle)
    val subject = MutableStateFlow(Subjects[0])
    val quota = MutableStateFlow<Pair<Int, Int>?>(null)

    init {
        viewModelScope.launch { c.session.userFlow.collect { u -> u?.let { quota.value = it.doubtsUsedToday to it.dailyDoubtLimit } } }
    }

    fun solve(context: Context, uri: Uri) {
        viewModelScope.launch {
            state.value = DoubtState.Processing("Photo compress ho rahi hai...")
            val img = runCatching { ImageTools.prepare(context, uri) }.getOrElse {
                state.value = DoubtState.Failed(AppError.Unreadable("Photo read nahi hui. Dobara try karo.")); return@launch
            }
            state.value = DoubtState.Processing("Reading Question & Finding PYQ Pattern...")
            val ocr = ImageTools.ocr(img.bitmap)
            img.bitmap.recycle()
            c.doubts.solve(img.base64DataUrl, ocr, subject.value)
                .onSuccess { res ->
                    quota.value = res.quota.used to res.quota.limit
                    c.session.currentUser()?.let { u -> c.session.saveUser(u.copy(doubtsUsedToday = res.quota.used, dailyDoubtLimit = res.quota.limit)) }
                    state.value = DoubtState.Solved(res)
                }
                .onFailure { state.value = DoubtState.Failed(it.appError) }
        }
    }

    fun explainEasier(step: Int) {
        val s = state.value as? DoubtState.Solved ?: return
        if (s.loadingStep != null || s.easier.containsKey(step)) return
        state.value = s.copy(loadingStep = step, stepError = null)
        viewModelScope.launch {
            c.doubts.explainEasier(s.res.doubtId, step)
                .onSuccess { r ->
                    val cur = state.value as? DoubtState.Solved ?: return@onSuccess
                    state.value = cur.copy(easier = cur.easier + (step to r.simplifiedExplanation), loadingStep = null)
                }
                .onFailure {
                    val cur = state.value as? DoubtState.Solved ?: return@onFailure
                    state.value = cur.copy(loadingStep = null, stepError = it.appError.userMessage)
                }
        }
    }

    fun reset() { state.value = DoubtState.Idle }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnapDoubtScreen(vm: SnapDoubtViewModel, onUpgrade: () -> Unit) {
    val ctx = LocalContext.current
    val state by vm.state.collectAsState()
    val subject by vm.subject.collectAsState()
    val quota by vm.quota.collectAsState()

    val cropper = rememberLauncherForActivityResult(CropImageContract()) { result ->
        if (result.isSuccessful) result.uriContent?.let { vm.solve(ctx, it) }
    }
    fun openCamera() {
        cropper.launch(
            CropImageContractOptions(
                uri = null,
                cropImageOptions = CropImageOptions(
                    imageSourceIncludeCamera = true,
                    imageSourceIncludeGallery = true,
                    guidelines = CropImageView.Guidelines.ON,
                    activityTitle = "Sirf ek question crop karo",
                    cropMenuCropButtonTitle = "Solve",
                    outputRequestWidth = ImageTools.MAX_WIDTH,
                    outputRequestHeight = ImageTools.MAX_WIDTH * 2,
                    outputRequestSizeOptions = CropImageView.RequestSizeOptions.RESIZE_INSIDE,
                ),
            )
        )
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Snap Doubt", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            quota?.let { (used, limit) ->
                Chip("$used/$limit aaj", if (used >= limit) SColors.Red else SColors.Emerald, if (used >= limit) SColors.RedSoft else SColors.EmeraldSoft)
            }
        }
        Spacer(Modifier.height(12.dp))

        when (val s = state) {
            DoubtState.Idle -> {
                Text("Subject", color = SColors.TextMuted)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Subjects.forEach { sub ->
                        FilterChip(
                            selected = subject == sub, onClick = { vm.subject.value = sub },
                            label = { Text(sub.split(' ').first()) },
                        )
                    }
                }
                SheetCard(background = SColors.Card) {
                    Box(
                        Modifier.fillMaxWidth().height(180.dp)
                            .background(SColors.Canvas, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Outlined.CameraAlt, null, tint = SColors.Blue, modifier = Modifier.size(48.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("Question ki photo lo, phir sirf ek question crop karo", color = SColors.TextMuted)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton("Camera / Gallery", ::openCamera)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Tip: Saaf roshni me photo lo. Blurry photo pe quota deduct nahi hota.",
                    color = SColors.TextMuted, style = MaterialTheme.typography.bodySmall,
                )
            }
            is DoubtState.Processing -> {
                SheetCard {
                    ScanningBar()
                    Spacer(Modifier.height(12.dp))
                    Text(s.stage, fontWeight = FontWeight.Medium)
                }
            }
            is DoubtState.Failed -> {
                val quotaHit = s.error is AppError.QuotaExceeded
                MessageState(
                    title = if (quotaHit) "Aaj ka limit khatam" else "Solve nahi hua",
                    body = s.error.userMessage,
                    primary = if (quotaHit) "Upgrade to Pro Pass" to onUpgrade else "Try Again" to { vm.reset(); openCamera() },
                    secondary = "Back" to { vm.reset() },
                )
            }
            is DoubtState.Solved -> SolvedView(s, vm::explainEasier, onNew = { vm.reset(); openCamera() })
        }
    }
}

@Composable
private fun SolvedView(s: DoubtState.Solved, onEasier: (Int) -> Unit, onNew: () -> Unit) {
    SheetCard(background = SColors.Card) {
        Text("Question", color = SColors.TextMuted, style = MaterialTheme.typography.bodySmall)
        Text(s.res.extractedText, fontWeight = FontWeight.Medium)
        if (s.res.cacheHit) Text("⚡ Instant (pehle solve hua question)", color = SColors.Emerald, style = MaterialTheme.typography.bodySmall)
    }
    Spacer(Modifier.height(12.dp))
    s.res.steps.forEachIndexed { i, step ->
        val n = i + 1
        SheetCard(Modifier.padding(vertical = 5.dp)) {
            Chip("Step $n", SColors.Blue, SColors.BlueSoft)
            Spacer(Modifier.height(8.dp))
            Text(step)
            Spacer(Modifier.height(8.dp))
            s.easier[n]?.let {
                Text(it, modifier = Modifier.fillMaxWidth().background(SColors.EmeraldSoft, RoundedCornerShape(8.dp)).padding(10.dp))
            } ?: SecondaryButton(
                if (s.loadingStep == n) "Samjha rahe hain..." else "Explain Step Easier",
                { onEasier(n) }, enabled = s.loadingStep == null,
            )
        }
    }
    s.stepError?.let { Text(it, color = SColors.Red) }
    s.res.shortTrick?.let {
        Spacer(Modifier.height(8.dp))
        SheetCard(background = SColors.AmberSoft, border = SColors.AmberSoft) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Lightbulb, null, tint = SColors.Amber); Spacer(Modifier.width(6.dp))
                Text("Short Trick", fontWeight = FontWeight.SemiBold)
            }
            Text(it)
        }
    }
    Spacer(Modifier.height(16.dp))
    PrimaryButton("Naya Doubt", onNew)
}

@Composable
private fun ScanningBar() {
    val t = rememberInfiniteTransition(label = "scan")
    val x by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse), label = "x")
    Box(Modifier.fillMaxWidth().height(120.dp).background(SColors.Card, RoundedCornerShape(10.dp))) {
        Box(
            Modifier.fillMaxWidth().height(3.dp).offset(y = (117 * x).dp).background(SColors.Blue)
        )
    }
}
