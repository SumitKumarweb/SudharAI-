package com.sudharai.app.ui.doubt

import com.sudharai.app.core.tr
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.canhub.cropper.CropImageContract
import com.canhub.cropper.CropImageContractOptions
import com.canhub.cropper.CropImageOptions
import com.canhub.cropper.CropImageView
import com.sudharai.app.AppContainer
import com.sudharai.app.core.ImageTools
import com.sudharai.app.data.remote.AppError
import com.sudharai.app.data.remote.ChatTurnDto
import com.sudharai.app.data.remote.DoubtResponse
import com.sudharai.app.data.remote.appError
import com.sudharai.app.ui.components.*
import com.sudharai.app.ui.theme.AppTheme
import com.sudharai.app.ui.theme.Brand
import com.sudharai.app.ui.theme.Display
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface DoubtState {
    data object Idle : DoubtState
    data class Processing(val stage: String) : DoubtState
    data class Solved(val res: DoubtResponse, val easier: Map<Int, String> = emptyMap(), val loadingStep: Int? = null, val stepError: String? = null) : DoubtState
    data class Failed(val error: AppError) : DoubtState
}

data class ChatMsg(
    val id: String = UUID.randomUUID().toString(),
    val fromUser: Boolean,
    val text: String = "",
    val steps: List<String> = emptyList(),
    val photo: Bitmap? = null,
    val photoCaption: String? = null,
    val failed: Boolean = false,
)

enum class DoubtMode { PHOTO, CHAT }

val Subjects = listOf("Quantitative Aptitude", "Reasoning", "English", "General Awareness")
private fun chipsStart() = listOf(tr("Percentage ki short trick?", "Short trick for percentage?"), tr("Time & Work kaise karu?", "How do I solve Time & Work?"), tr("Mera weak topic kya hai?", "What is my weak topic?"), tr("Similar question do", "Give a similar question"))
private fun chipsFollow() = listOf(tr("Aur aasaan karo", "Explain more simply"), tr("Similar question do", "Give a similar question"), "Short trick?")

class DoubtsViewModel(private val c: AppContainer) : ViewModel() {
    val mode = MutableStateFlow(DoubtMode.PHOTO)
    val state = MutableStateFlow<DoubtState>(DoubtState.Idle)
    val subject = MutableStateFlow(Subjects[0])
    val quota = MutableStateFlow<Pair<Int, Int>?>(null)

    val chat = MutableStateFlow(listOf(ChatMsg(fromUser = false, text = tr("Namaste! Koi bhi doubt poocho — type karo ya question ki photo bhejo. Main Hinglish me step-by-step samjhaunga.", "Hi! Ask any doubt — type it or send a photo of the question. I'll explain it step by step."))))
    val typing = MutableStateFlow(false)
    val chips = MutableStateFlow(chipsStart())
    val chatQuota = MutableStateFlow<Pair<Int, Int>?>(null)
    val chatError = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch { c.session.userFlow.collect { u -> u?.let { quota.value = it.doubtsUsedToday to it.dailyDoubtLimit } } }
    }

    // ---- Photo mode ----
    fun solve(context: Context, uri: Uri) {
        viewModelScope.launch {
            state.value = DoubtState.Processing(tr("Photo compress ho rahi hai...", "Compressing photo..."))
            val img = runCatching { ImageTools.prepare(context, uri) }.getOrElse {
                state.value = DoubtState.Failed(AppError.Unreadable(tr("Photo read nahi hui. Dobara try karo.", "Couldn't read the photo. Please try again."))); return@launch
            }
            state.value = DoubtState.Processing("Reading question & finding PYQ pattern...")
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
                .onSuccess { r -> (state.value as? DoubtState.Solved)?.let { cur -> state.value = cur.copy(easier = cur.easier + (step to r.simplifiedExplanation), loadingStep = null) } }
                .onFailure { e -> (state.value as? DoubtState.Solved)?.let { cur -> state.value = cur.copy(loadingStep = null, stepError = e.appError.userMessage) } }
        }
    }

    fun reset() { state.value = DoubtState.Idle }

    /** Continue a solved photo doubt as a conversation. */
    fun askInChat() {
        val s = state.value as? DoubtState.Solved ?: return
        mode.value = DoubtMode.CHAT
        chat.value = chat.value + ChatMsg(fromUser = true, photoCaption = s.res.extractedText) +
            ChatMsg(fromUser = false, text = tr("Ye wahi question hai jo aapne abhi solve karwaya. Kis step pe confusion hai — 1, 2 ya 3? Ya short trick chahiye?", "This is the question you just solved. Which step is confusing — 1, 2 or 3? Or do you want a short trick?"))
        chips.value = listOf(tr("Step 2 samajh nahi aaya", "I didn't get step 2"), "Short trick?", tr("Similar question do", "Give a similar question"))
    }

    // ---- Chat mode ----
    private fun history(): List<ChatTurnDto> = chat.value.filter { !it.failed }.takeLast(6).map {
        ChatTurnDto(if (it.fromUser) "user" else "ai", (it.text + (it.photoCaption?.let { p -> "\n[Photo question] $p" } ?: "") + it.steps.joinToString("\n", prefix = if (it.steps.isEmpty()) "" else "\n")).trim())
    }

    fun send(text: String) {
        val msg = text.trim()
        if (msg.isEmpty() || typing.value) return
        val hist = history()
        chat.value = chat.value + ChatMsg(fromUser = true, text = msg)
        reply { c.doubts.chat(msg, hist) }
    }

    fun sendPhoto(context: Context, uri: Uri) {
        if (typing.value) return
        viewModelScope.launch {
            val img = runCatching { ImageTools.prepare(context, uri) }.getOrElse { chatError.value = tr("Photo read nahi hui.", "Couldn't read the photo."); return@launch }
            val ocr = ImageTools.ocr(img.bitmap)
            val thumb = Bitmap.createScaledBitmap(img.bitmap, 440, (440f * img.bitmap.height / img.bitmap.width).toInt().coerceIn(120, 700), true)
            if (thumb !== img.bitmap) img.bitmap.recycle()
            val hist = history()
            chat.value = chat.value + ChatMsg(fromUser = true, photo = thumb)
            reply { c.doubts.chat(null, hist, img.base64DataUrl, ocr, subject.value) }
        }
    }

    private fun reply(call: suspend () -> Result<com.sudharai.app.data.remote.ChatResponse>) {
        typing.value = true; chatError.value = null
        viewModelScope.launch {
            call()
                .onSuccess { r ->
                    chat.value = chat.value + ChatMsg(fromUser = false, text = r.reply.text, steps = r.reply.steps)
                    chatQuota.value = r.quota.used to r.quota.limit
                    chips.value = chipsFollow()
                }
                .onFailure { e ->
                    chat.value = chat.value + ChatMsg(fromUser = false, text = e.appError.userMessage, failed = true)
                }
            typing.value = false
        }
    }
}

@Composable
fun DoubtsScreen(vm: DoubtsViewModel, onUpgrade: () -> Unit) {
    val c = AppTheme.colors
    val mode by vm.mode.collectAsState()
    val quota by vm.quota.collectAsState()
    val chatQuota by vm.chatQuota.collectAsState()
    Column(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Doubt Solver", style = MaterialTheme.typography.headlineSmall, color = c.text, modifier = Modifier.weight(1f))
                if (mode == DoubtMode.PHOTO) quota?.let { (u, l) -> Pill(tr("$u / $l photos aaj", "$u / $l photos today"), if (u >= l) c.red else c.em, if (u >= l) c.redSoft else c.emSoft) }
                else chatQuota?.let { (u, l) -> Pill(if (l >= 200) "Unlimited chat" else "${(l - u).coerceAtLeast(0)} msgs left", if (u >= l) c.red else c.em, if (u >= l) c.redSoft else c.emSoft) }
            }
            Segmented(listOf(DoubtMode.PHOTO to "Photo", DoubtMode.CHAT to "Chat"), mode, { vm.mode.value = it }, icons = listOf(Icons.Outlined.CameraAlt, Icons.Outlined.Forum))
        }
        if (mode == DoubtMode.PHOTO) PhotoMode(vm, onUpgrade) else ChatMode(vm)
    }
}

@Composable
private fun rememberCropper(onUri: (Uri) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(CropImageContract()) { result -> if (result.isSuccessful) result.uriContent?.let(onUri) }
    return {
        launcher.launch(
            CropImageContractOptions(
                uri = null,
                cropImageOptions = CropImageOptions(
                    imageSourceIncludeCamera = true, imageSourceIncludeGallery = true,
                    guidelines = CropImageView.Guidelines.ON, activityTitle = tr("Sirf ek question crop karo", "Crop just one question"),
                    cropMenuCropButtonTitle = "Solve", outputRequestWidth = ImageTools.MAX_WIDTH, outputRequestHeight = ImageTools.MAX_WIDTH * 2,
                    outputRequestSizeOptions = CropImageView.RequestSizeOptions.RESIZE_INSIDE,
                ),
            ),
        )
    }
}

@Composable
private fun PhotoMode(vm: DoubtsViewModel, onUpgrade: () -> Unit) {
    val c = AppTheme.colors
    val ctx = LocalContext.current
    val state by vm.state.collectAsState()
    val subject by vm.subject.collectAsState()
    val openCamera = rememberCropper { vm.solve(ctx, it) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        when (val s = state) {
            DoubtState.Idle -> {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Subjects.forEach { sub -> ChoiceChip(sub.split(' ').first(), subject == sub, { vm.subject.value = sub }) }
                }
                Box(Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(22.dp)).background(Brand.Ink), contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxWidth(.76f).fillMaxHeight(.64f).border(2.dp, Brand.Cream.copy(alpha = .5f), RoundedCornerShape(14.dp)))
                    Text(tr("Sirf ek question frame ke andar rakho", "Keep just one question inside the frame"), color = Brand.Cream, style = MaterialTheme.typography.bodyMedium)
                }
                PrimaryButton("Camera / Gallery", openCamera, icon = Icons.Outlined.CameraAlt)
                Text(tr("Blurry photo pe quota deduct nahi hota. Follow-up sawaal Chat me poocho.", "Blurry photos don't use your quota. Ask follow-ups in Chat."), style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
            is DoubtState.Processing -> {
                val t = rememberInfiniteTransition(label = "scan")
                val y by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "y")
                BoxWithConstraints(Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(22.dp)).background(Brand.Ink)) {
                    Box(Modifier.fillMaxWidth().height(3.dp).offset(y = maxHeight * (.08f + .84f * y)).background(Brand.Marigold))
                }
                Text(s.stage, style = MaterialTheme.typography.titleSmall, color = c.text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            is DoubtState.Failed -> {
                val quotaHit = s.error is AppError.QuotaExceeded
                SheetCard(background = if (quotaHit) c.amSoft else c.redSoft, border = Color.Transparent) {
                    Text(if (quotaHit) tr("Aaj ke photo doubts khatam", "Today's photo doubts are used up") else tr("Solve nahi hua", "Couldn't solve it"), style = MaterialTheme.typography.titleMedium, color = c.text)
                    Text(s.error.userMessage, style = MaterialTheme.typography.bodyMedium, color = c.text)
                    if (quotaHit) Text(tr("Tab tak Chat me type karke poocho — wo alag limit hai.", "Meanwhile, type it in Chat — that has a separate limit."), style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
                if (quotaHit) PrimaryButton("Upgrade to Pro Pass", onUpgrade) else PrimaryButton("Try again", { vm.reset(); openCamera() })
                SecondaryButton(if (quotaHit) tr("Chat me poocho", "Ask in Chat") else "Back", { if (quotaHit) { vm.reset(); vm.mode.value = DoubtMode.CHAT } else vm.reset() }, Modifier.fillMaxWidth())
            }
            is DoubtState.Solved -> {
                SheetCard(background = c.surf2, border = c.surf2) {
                    Text("Question", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    Text(s.res.extractedText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = c.text)
                    if (s.res.cacheHit) Text(tr("Instant · pehle solve hua question", "Instant · solved before"), style = MaterialTheme.typography.bodySmall, color = c.em)
                }
                s.res.steps.forEachIndexed { i, step ->
                    val n = i + 1
                    SheetCard {
                        Text("STEP $n", style = MaterialTheme.typography.labelSmall, color = c.hlText)
                        Spacer(Modifier.height(6.dp))
                        Text(step, style = MaterialTheme.typography.bodyMedium, color = c.text)
                        Spacer(Modifier.height(10.dp))
                        val easy = s.easier[n]
                        if (easy != null) Text(easy, style = MaterialTheme.typography.bodyMedium, color = c.text, modifier = Modifier.fillMaxWidth().background(c.emSoft, RoundedCornerShape(12.dp)).padding(12.dp))
                        else SecondaryButton(if (s.loadingStep == n) tr("Samjha rahe hain...", "Explaining...") else "Explain step easier", { vm.explainEasier(n) }, enabled = s.loadingStep == null)
                    }
                }
                s.stepError?.let { Text(it, color = c.red) }
                s.res.shortTrick?.let {
                    SheetCard(background = c.amSoft, border = c.amSoft) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Lightbulb, null, tint = c.am); Spacer(Modifier.width(6.dp))
                            Text("Short trick", style = MaterialTheme.typography.titleSmall, color = c.am)
                        }
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = c.text)
                    }
                }
                SecondaryButton(tr("Is question pe chat me poocho", "Ask about this question in Chat"), { vm.askInChat() }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Forum)
                PrimaryButton(tr("Naya doubt", "New doubt"), { vm.reset(); openCamera() })
            }
        }
    }
}

@Composable
private fun ChatMode(vm: DoubtsViewModel) {
    val c = AppTheme.colors
    val ctx = LocalContext.current
    val msgs by vm.chat.collectAsState()
    val typing by vm.typing.collectAsState()
    val chips by vm.chips.collectAsState()
    var input by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    val attachPhoto = rememberCropper { vm.sendPhoto(ctx, it) }
    LaunchedEffect(msgs.size, typing) { list.animateScrollToItem((msgs.size + if (typing) 1 else 0).coerceAtLeast(1) - 1) }
    fun send(t: String) { vm.send(t); input = "" }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), state = list, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(msgs, key = { it.id }) { m -> Bubble(m) }
            if (typing) item(key = "typing") { TypingBubble() }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            chips.forEach { ch ->
                Surface(onClick = { send(ch) }, enabled = !typing, shape = RoundedCornerShape(50), color = c.surf, border = BorderStroke(1.dp, c.border)) {
                    Text(ch, style = MaterialTheme.typography.labelMedium, color = c.text, modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp))
                }
            }
        }
        HorizontalDivider(color = c.border)
        Row(Modifier.fillMaxWidth().background(c.bg).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(onClick = attachPhoto, enabled = !typing, shape = CircleShape, color = c.surf, border = BorderStroke(1.dp, c.border), modifier = Modifier.size(46.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.CameraAlt, tr("Question ki photo bhejo", "Send a photo of the question"), tint = c.text) }
            }
            Spacer(Modifier.width(8.dp))
            OutlinedTextField(
                value = input, onValueChange = { if (it.length <= 500) input = it },
                placeholder = { Text(tr("Doubt likho… Hinglish chalega", "Type your doubt…"), color = c.muted) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp), shape = RoundedCornerShape(24.dp), maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send(input) }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.priBtn, unfocusedBorderColor = c.border, focusedContainerColor = c.surf, unfocusedContainerColor = c.surf,
                    focusedTextColor = c.text, unfocusedTextColor = c.text, cursorColor = c.hlText,
                ),
            )
            Spacer(Modifier.width(8.dp))
            val canSend = input.isNotBlank() && !typing
            Surface(onClick = { send(input) }, enabled = canSend, shape = CircleShape, color = if (canSend) c.priBtn else c.surf2, modifier = Modifier.size(46.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Outlined.Send, "Send", tint = if (canSend) c.onBtn else c.muted) }
            }
        }
    }
}

@Composable
private fun Avatar() {
    Box(Modifier.size(30.dp).background(Brand.Marigold, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
        Text("S", fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = Brand.Ink)
    }
}

@Composable
private fun Bubble(m: ChatMsg) {
    val c = AppTheme.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Bottom) {
        if (!m.fromUser) { Avatar(); Spacer(Modifier.width(8.dp)) }
        Column(Modifier.widthIn(max = 300.dp), horizontalAlignment = if (m.fromUser) Alignment.End else Alignment.Start, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            m.photo?.let { bmp ->
                Image(bmp.asImageBitmap(), "Question photo", Modifier.width(220.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, c.border, RoundedCornerShape(16.dp)), contentScale = ContentScale.FillWidth)
            }
            m.photoCaption?.let {
                Column(Modifier.width(230.dp).clip(RoundedCornerShape(16.dp)).background(Brand.Ink).padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Image, null, tint = Brand.Marigold, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp))
                        Text("Photo question", fontSize = 11.sp, color = Brand.Marigold)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(it, fontSize = 12.sp, color = Brand.Cream, maxLines = 5)
                }
            }
            if (m.text.isNotBlank()) {
                Text(
                    m.text, style = MaterialTheme.typography.bodyMedium,
                    color = if (m.fromUser) c.onBtn else if (m.failed) c.red else c.text,
                    modifier = Modifier
                        .background(if (m.fromUser) c.priBtn else if (m.failed) c.redSoft else c.surf, if (m.fromUser) RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp) else RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp))
                        .then(if (m.fromUser) Modifier else Modifier.border(1.dp, c.border, RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)))
                        .padding(horizontal = 13.dp, vertical = 10.dp),
                )
            }
            if (m.steps.isNotEmpty()) {
                Column(Modifier.background(c.surf, RoundedCornerShape(16.dp)).border(1.dp, c.border, RoundedCornerShape(16.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    m.steps.forEachIndexed { i, st ->
                        Row {
                            Box(Modifier.size(22.dp).background(c.priSoft, CircleShape), contentAlignment = Alignment.Center) { Text("${i + 1}", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = c.hlText) }
                            Spacer(Modifier.width(10.dp))
                            Text(st, style = MaterialTheme.typography.bodySmall, color = c.text)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TypingBubble() {
    val c = AppTheme.colors
    val t = rememberInfiniteTransition(label = "dots")
    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.semantics { contentDescription = tr("Mentor likh raha hai", "Mentor is typing") }) {
        Avatar(); Spacer(Modifier.width(8.dp))
        Row(Modifier.background(c.surf, RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)).border(1.dp, c.border, RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)).padding(horizontal = 14.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(3) { i ->
                val a by t.animateFloat(.3f, 1f, infiniteRepeatable(tween(500, delayMillis = i * 160), RepeatMode.Reverse), label = "d$i")
                Box(Modifier.size(7.dp).alpha(a).background(c.muted, CircleShape))
            }
        }
    }
}
