package com.sudharai.app.ui.test

import com.sudharai.app.core.tr
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sudharai.app.AppContainer
import com.sudharai.app.data.remote.*
import com.sudharai.app.data.repo.TestKind
import com.sudharai.app.sync.Reminders
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.util.UUID

@Serializable
data class SavedProgress(
    val sessionId: String,
    val clientSubmissionId: String,
    val questions: List<QuestionDto>,
    val answers: Map<String, Int> = emptyMap(),
    val timeSpent: Map<String, Int> = emptyMap(),
    val marked: Set<String> = emptySet(),
    val index: Int = 0,
    val remainingSec: Int? = null,
    val savedAt: Long = System.currentTimeMillis(),
)

sealed interface RunnerState {
    data object Loading : RunnerState
    data class Failed(val error: AppError) : RunnerState
    data class Running(
        val questions: List<QuestionDto>,
        val index: Int,
        val answers: Map<String, Int>,
        val timeSpent: Map<String, Int>,
        val marked: Set<String>,
        val remainingSec: Int?,  // whole-test countdown (mock / diagnostic / challenge)
        val submitting: Boolean = false,
        val submitError: String? = null,
    ) : RunnerState {
        val current get() = questions[index]
        val answeredCount get() = answers.size
        val totalElapsed get() = timeSpent.values.sum()
    }
    data class Done(val result: SubmitResponse, val questions: List<QuestionDto>, val gradedOffline: Boolean) : RunnerState
}

/** One runner for Diagnostic, Daily Fix, Weak Drill, Challenge and AI Mocks. */
class TestRunnerViewModel(
    private val c: AppContainer,
    val kind: TestKind,
    private val topic: String?,
    private val mockId: String?,
) : ViewModel() {

    private val _state = MutableStateFlow<RunnerState>(RunnerState.Loading)
    val state: StateFlow<RunnerState> = _state
    val online = MutableStateFlow(true)

    private val progressKey = "${kind.name}:${topic ?: mockId ?: "-"}"
    private var sessionId = ""
    private var clientSubmissionId = UUID.randomUUID().toString()
    private var ticker: Job? = null

    init {
        viewModelScope.launch { c.connectivity.online.collect { online.value = it } }
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.value = RunnerState.Loading
            c.study.loadProgress(progressKey)?.let { saved ->
                val p = runCatching { ApiJson.decodeFromString<SavedProgress>(saved.json) }.getOrNull()
                if (p != null && System.currentTimeMillis() - p.savedAt < 24 * 3600_000L && p.questions.isNotEmpty()) {
                    sessionId = p.sessionId; clientSubmissionId = p.clientSubmissionId
                    _state.value = RunnerState.Running(p.questions, p.index.coerceIn(0, p.questions.lastIndex), p.answers, p.timeSpent, p.marked, p.remainingSec)
                    startTicker(); return@launch
                }
            }
            c.study.load(kind, topic, mockId)
                .onSuccess { res ->
                    if (res.questions.isEmpty()) {
                        _state.value = RunnerState.Failed(AppError.Unknown(tr("Abhi is topic ke questions available nahi hain.", "No questions available for this topic yet.")))
                        return@onSuccess
                    }
                    sessionId = res.sessionId
                    val total = res.durationSec ?: when (kind) { TestKind.DIAGNOSTIC -> 600; TestKind.CHALLENGE -> 180; else -> null }
                    _state.value = RunnerState.Running(res.questions, 0, emptyMap(), emptyMap(), emptySet(), total)
                    persist(); startTicker()
                }
                .onFailure { _state.value = RunnerState.Failed(it.appError) }
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            var n = 0
            while (isActive) {
                delay(1000)
                var timeUp = false
                _state.update { s ->
                    if (s !is RunnerState.Running || s.submitting) return@update s
                    val qid = s.current.questionId
                    val rem = s.remainingSec?.let { (it - 1).coerceAtLeast(0) }
                    if (rem == 0) timeUp = true
                    s.copy(timeSpent = s.timeSpent + (qid to (s.timeSpent[qid] ?: 0) + 1), remainingSec = rem)
                }
                if (timeUp) { submit(); break }
                if (++n % 10 == 0) persist()
            }
        }
    }

    fun select(option: Int) {
        _state.update { s -> if (s is RunnerState.Running) s.copy(answers = s.answers + (s.current.questionId to option)) else s }
        persist()
    }

    fun clearAnswer() {
        _state.update { s -> if (s is RunnerState.Running) s.copy(answers = s.answers - s.current.questionId) else s }
        persist()
    }

    fun toggleMark() {
        _state.update { s ->
            if (s is RunnerState.Running) {
                val id = s.current.questionId
                s.copy(marked = if (id in s.marked) s.marked - id else s.marked + id)
            } else s
        }
        persist()
    }

    fun goTo(i: Int) {
        _state.update { s -> if (s is RunnerState.Running) s.copy(index = i.coerceIn(0, s.questions.lastIndex)) else s }
        persist()
    }

    private fun persist() {
        val s = _state.value as? RunnerState.Running ?: return
        val p = SavedProgress(sessionId, clientSubmissionId, s.questions, s.answers, s.timeSpent, s.marked, s.index, s.remainingSec)
        viewModelScope.launch { c.study.saveProgress(progressKey, ApiJson.encodeToString(p)) }
    }

    fun submit() {
        val s = _state.value as? RunnerState.Running ?: return
        if (s.submitting) return
        _state.value = s.copy(submitting = true, submitError = null)
        viewModelScope.launch {
            val req = SubmitRequest(
                sessionId = sessionId, sessionType = kind.name, clientSubmissionId = clientSubmissionId,
                responses = s.questions.map { q -> AnswerDto(q.questionId, s.answers[q.questionId], s.timeSpent[q.questionId] ?: 0) },
            )
            c.study.submit(kind, req, s.questions)
                .onSuccess { (res, offline) ->
                    ticker?.cancel()
                    c.study.clearProgress(progressKey)
                    c.settings.markStudied(Reminders.todayKey())
                    val withTime = if (res.totalTimeSec == 0) res.copy(totalTimeSec = s.totalElapsed) else res
                    _state.value = RunnerState.Done(withTime, s.questions, offline)
                }
                .onFailure {
                    val cur = _state.value as? RunnerState.Running ?: return@onFailure
                    _state.value = cur.copy(submitting = false, submitError = it.appError.userMessage)
                }
        }
    }

    /** Quit without submitting: drop the saved attempt. */
    fun discard() {
        ticker?.cancel()
        viewModelScope.launch { c.study.clearProgress(progressKey) }
    }

    fun report(questionId: String, reason: String, comment: String?, onDone: (String) -> Unit) {
        viewModelScope.launch {
            c.study.report(questionId, reason, comment)
                .onSuccess { onDone(tr("Report mil gaya. Team check karegi, thanks!", "Report received. Our team will check it, thanks!")) }
                .onFailure { onDone(it.appError.userMessage) }
        }
    }
}
