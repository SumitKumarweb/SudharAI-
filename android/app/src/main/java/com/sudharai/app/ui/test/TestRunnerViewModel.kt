package com.sudharai.app.ui.test

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sudharai.app.AppContainer
import com.sudharai.app.data.remote.*
import com.sudharai.app.data.repo.TestKind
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
        val remainingSec: Int?,  // whole-test countdown (mocks/diagnostic)
        val submitting: Boolean = false,
        val submitError: String? = null,
    ) : RunnerState {
        val current get() = questions[index]
        val answeredCount get() = answers.size
    }
    data class Done(val result: SubmitResponse, val questions: List<QuestionDto>, val gradedOffline: Boolean) : RunnerState
}

/** One runner for Diagnostic, Daily Fix, Weak Drill and AI Mocks (PRD Screen 6). */
class TestRunnerViewModel(
    private val c: AppContainer,
    private val kind: TestKind,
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
            // Resume an unfinished attempt (auto-saved on every tap) if it is from the last 24h.
            c.study.loadProgress(progressKey)?.let { saved ->
                val p = runCatching { ApiJson.decodeFromString<SavedProgress>(saved.json) }.getOrNull()
                if (p != null && System.currentTimeMillis() - p.savedAt < 24 * 3600_000L && p.questions.isNotEmpty()) {
                    sessionId = p.sessionId; clientSubmissionId = p.clientSubmissionId
                    _state.value = RunnerState.Running(p.questions, p.index.coerceIn(0, p.questions.lastIndex), p.answers, p.timeSpent, p.remainingSec)
                    startTicker(); return@launch
                }
            }
            c.study.load(kind, topic, mockId)
                .onSuccess { res ->
                    if (res.questions.isEmpty()) {
                        _state.value = RunnerState.Failed(AppError.Unknown("Abhi is topic ke questions available nahi hain."))
                        return@onSuccess
                    }
                    sessionId = res.sessionId
                    val total = res.durationSec ?: if (kind == TestKind.DIAGNOSTIC) 600 else null
                    _state.value = RunnerState.Running(res.questions, 0, emptyMap(), emptyMap(), total)
                    persist(); startTicker()
                }
                .onFailure { _state.value = RunnerState.Failed(it.appError) }
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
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
                // light periodic autosave so timers survive process death
                val s = _state.value
                if (s is RunnerState.Running && (s.timeSpent.values.sum() % 10 == 0)) persist()
            }
        }
    }

    fun select(option: Int) {
        _state.update { s ->
            if (s is RunnerState.Running) s.copy(answers = s.answers + (s.current.questionId to option)) else s
        }
        persist()
    }

    fun clearAnswer() {
        _state.update { s -> if (s is RunnerState.Running) s.copy(answers = s.answers - s.current.questionId) else s }
        persist()
    }

    fun goTo(i: Int) {
        _state.update { s -> if (s is RunnerState.Running) s.copy(index = i.coerceIn(0, s.questions.lastIndex)) else s }
        persist()
    }

    private fun persist() {
        val s = _state.value as? RunnerState.Running ?: return
        val p = SavedProgress(sessionId, clientSubmissionId, s.questions, s.answers, s.timeSpent, s.index, s.remainingSec)
        viewModelScope.launch { c.study.saveProgress(progressKey, ApiJson.encodeToString(p)) }
    }

    fun submit() {
        val s = _state.value as? RunnerState.Running ?: return
        if (s.submitting) return
        _state.value = s.copy(submitting = true, submitError = null)
        viewModelScope.launch {
            val req = SubmitRequest(
                sessionId = sessionId,
                sessionType = kind.name,
                clientSubmissionId = clientSubmissionId,
                responses = s.questions.map { q ->
                    AnswerDto(q.questionId, s.answers[q.questionId], s.timeSpent[q.questionId] ?: 0)
                },
            )
            c.study.submit(kind, req, s.questions)
                .onSuccess { (res, offline) ->
                    ticker?.cancel()
                    c.study.clearProgress(progressKey)
                    _state.value = RunnerState.Done(res, s.questions, offline)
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
                .onSuccess { onDone("Report mil gaya. Team check karegi, thanks!") }
                .onFailure { onDone(it.appError.userMessage) }
        }
    }

}
