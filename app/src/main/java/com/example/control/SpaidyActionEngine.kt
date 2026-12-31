package com.example.control

import com.example.ai.AIResponseHandler
import com.example.ui.animation.SpaidyCharacterController
import com.example.ui.model.SpaidyVisualState
import com.example.voice.SpaidyVoiceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Orchestrates Phase 7 real Android phone control:
 * command -> [SpaidyActionPlanner] -> [SpaidyActionPolicy] -> optional user confirmation ->
 * step-by-step [SpaidyActionExecutor] -> [SpaidyActionHistory] + voice & character feedback.
 *
 * Guarantees immediate cancellation and never claims success unless confirmed by execution.
 */
class SpaidyActionEngine(
    private val scope: CoroutineScope,
    private val executor: SpaidyActionExecutor,
    val history: SpaidyActionHistory,
    private val responseHandler: AIResponseHandler,
    private val voiceEngine: SpaidyVoiceEngine,
    private val characterController: SpaidyCharacterController,
    private val isAccessibilityConnected: () -> Boolean = { SpaidyAccessibilityService.currentInstance() != null },
) {
    private val _uiState = MutableStateFlow(
        SpaidyActionUiState(accessibilityConnected = isAccessibilityConnected()),
    )
    val uiState: StateFlow<SpaidyActionUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    fun refreshAccessibilityStatus(enabledInSettings: Boolean = isAccessibilityConnected()) {
        _uiState.update { it.copy(accessibilityConnected = enabledInSettings || isAccessibilityConnected()) }
    }

    fun handleCommand(rawCommand: String, speakResponse: Boolean = true) {
        val clean = rawCommand.trim()
        if (clean.isEmpty()) return

        cancelActiveAction(silent = true)

        val plan = SpaidyActionPlanner.plan(clean)
        val connected = isAccessibilityConnected()

        if (plan.unsupportedReason != null || plan.steps.isEmpty()) {
            val msg = plan.unsupportedReason ?: "Unsupported phone control command."
            recordAndEmit(
                plan = plan,
                status = ActionExecutionStatus.FAILED,
                message = msg,
                error = msg,
                connected = connected,
                speakResponse = speakResponse,
            )
            return
        }

        when (val decision = SpaidyActionPolicy.evaluatePlan(plan)) {
            is ActionPolicyDecision.Block -> {
                recordAndEmit(
                    plan = plan,
                    status = ActionExecutionStatus.BLOCKED,
                    message = decision.message,
                    error = decision.message,
                    connected = connected,
                    speakResponse = speakResponse,
                )
            }
            is ActionPolicyDecision.RequireConfirmation -> {
                _uiState.value = SpaidyActionUiState(
                    status = ActionExecutionStatus.AWAITING_CONFIRMATION,
                    understoodCommand = plan.understoodCommand,
                    plannedSteps = plan.steps.map { it.summary },
                    currentStepIndex = -1,
                    statusMessage = "Waiting for your confirmation before executing.",
                    pendingConfirmation = plan,
                    confirmationReason = decision.message,
                    accessibilityConnected = connected,
                )
                voiceEngine.finishProcessing()
                characterController.transitionTo(SpaidyVisualState.IDLE)
                if (speakResponse) {
                    speak("${decision.message} Please tap Confirm or Cancel.")
                }
            }
            ActionPolicyDecision.Allow -> {
                runPlan(plan, speakResponse = speakResponse)
            }
        }
    }

    fun approvePendingAction(speakResponse: Boolean = true) {
        val pending = _uiState.value.pendingConfirmation ?: return
        runPlan(pending, speakResponse = speakResponse)
    }

    fun cancelPendingAction(speakResponse: Boolean = false) {
        val pending = _uiState.value.pendingConfirmation ?: return
        val msg = "Action cancelled before execution."
        recordAndEmit(
            plan = pending,
            status = ActionExecutionStatus.CANCELLED,
            message = msg,
            error = null,
            connected = isAccessibilityConnected(),
            speakResponse = speakResponse,
        )
    }

    fun cancelActiveAction(silent: Boolean = false) {
        val wasRunning = activeJob?.isActive == true
        val hadPending = _uiState.value.pendingConfirmation != null
        activeJob?.cancel()
        activeJob = null

        if (!silent && (wasRunning || hadPending)) {
            val prev = _uiState.value
            history.record(
                command = prev.understoodCommand.ifBlank { "Phone action" },
                plannedSummary = prev.plannedSteps.joinToString(" → "),
                status = ActionExecutionStatus.CANCELLED,
                detailMessage = "Cancelled by user.",
            )
            _uiState.update {
                it.copy(
                    status = ActionExecutionStatus.CANCELLED,
                    statusMessage = "Cancelled.",
                    pendingConfirmation = null,
                    confirmationReason = null,
                    errorMessage = null,
                    accessibilityConnected = isAccessibilityConnected(),
                )
            }
            voiceEngine.finishProcessing()
            characterController.transitionTo(SpaidyVisualState.IDLE)
        }
    }

    fun clearStatus() {
        if (!_uiState.value.isRunning) {
            _uiState.value = SpaidyActionUiState(accessibilityConnected = isAccessibilityConnected())
        }
    }

    private fun runPlan(plan: SpaidyActionPlan, speakResponse: Boolean) {
        activeJob?.cancel()
        val connected = isAccessibilityConnected()

        _uiState.value = SpaidyActionUiState(
            status = ActionExecutionStatus.EXECUTING,
            understoodCommand = plan.understoodCommand,
            plannedSteps = plan.steps.map { it.summary },
            currentStepIndex = 0,
            statusMessage = "Running: ${plan.steps.first().summary}",
            completedSteps = emptyList(),
            pendingConfirmation = null,
            confirmationReason = null,
            errorMessage = null,
            accessibilityConnected = connected,
        )
        characterController.updateAudioLevel(0f)
        characterController.transitionTo(SpaidyVisualState.THINKING)

        activeJob = scope.launch {
            val completed = mutableListOf<String>()
            var lastSuccessMessage = ""

            try {
                for ((index, step) in plan.steps.withIndex()) {
                    _uiState.update {
                        it.copy(
                            currentStepIndex = index,
                            statusMessage = "Running step ${index + 1}/${plan.steps.size}: ${step.summary}",
                            accessibilityConnected = isAccessibilityConnected(),
                        )
                    }

                    when (val result = executor.executeStep(step, isFollowUpStep = index > 0)) {
                        is StepExecutionResult.Success -> {
                            completed.add(result.message)
                            lastSuccessMessage = result.message
                            _uiState.update {
                                it.copy(completedSteps = completed.toList())
                            }
                        }
                        is StepExecutionResult.Blocked -> {
                            recordAndEmit(
                                plan = plan,
                                status = ActionExecutionStatus.BLOCKED,
                                message = result.reason,
                                error = result.reason,
                                completed = completed,
                                connected = isAccessibilityConnected(),
                                speakResponse = speakResponse,
                            )
                            return@launch
                        }
                        is StepExecutionResult.Failure -> {
                            recordAndEmit(
                                plan = plan,
                                status = ActionExecutionStatus.FAILED,
                                message = result.reason,
                                error = result.reason,
                                completed = completed,
                                connected = isAccessibilityConnected(),
                                speakResponse = speakResponse,
                            )
                            return@launch
                        }
                        StepExecutionResult.Cancelled -> {
                            recordAndEmit(
                                plan = plan,
                                status = ActionExecutionStatus.CANCELLED,
                                message = "Cancelled.",
                                error = null,
                                completed = completed,
                                connected = isAccessibilityConnected(),
                                speakResponse = false,
                            )
                            return@launch
                        }
                    }
                }

                val summary = if (completed.size == 1) {
                    lastSuccessMessage
                } else {
                    completed.joinToString(" ")
                }
                recordAndEmit(
                    plan = plan,
                    status = ActionExecutionStatus.COMPLETED,
                    message = summary,
                    error = null,
                    completed = completed,
                    connected = isAccessibilityConnected(),
                    speakResponse = speakResponse,
                )
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        status = ActionExecutionStatus.CANCELLED,
                        statusMessage = "Cancelled.",
                        pendingConfirmation = null,
                        confirmationReason = null,
                        accessibilityConnected = isAccessibilityConnected(),
                    )
                }
                voiceEngine.finishProcessing()
                characterController.transitionTo(SpaidyVisualState.IDLE)
            } finally {
                activeJob = null
            }
        }
    }

    private fun recordAndEmit(
        plan: SpaidyActionPlan,
        status: ActionExecutionStatus,
        message: String,
        error: String?,
        completed: List<String> = emptyList(),
        connected: Boolean,
        speakResponse: Boolean,
    ) {
        history.record(
            command = plan.understoodCommand.ifBlank { plan.rawCommand },
            plannedSummary = plan.steps.joinToString(" → ") { it.summary },
            status = status,
            detailMessage = message,
        )
        _uiState.value = SpaidyActionUiState(
            status = status,
            understoodCommand = plan.understoodCommand,
            plannedSteps = plan.steps.map { it.summary },
            currentStepIndex = -1,
            statusMessage = message,
            completedSteps = completed,
            pendingConfirmation = null,
            confirmationReason = null,
            errorMessage = error,
            accessibilityConnected = connected,
        )

        if (status == ActionExecutionStatus.FAILED || status == ActionExecutionStatus.BLOCKED) {
            voiceEngine.finishProcessing()
            characterController.triggerError()
            if (speakResponse) speak(message)
        } else if (speakResponse) {
            speak(message)
        } else {
            voiceEngine.finishProcessing()
            characterController.transitionTo(SpaidyVisualState.IDLE)
        }
    }

    private fun speak(text: String) {
        val preferredLanguage = voiceEngine.snapshot.value.settings.language
        val processed = responseHandler.process(text, preferredLanguage)
        responseHandler.speak(processed)
    }
}
