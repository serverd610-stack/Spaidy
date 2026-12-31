package com.example.control

/**
 * Scroll direction for accessibility scrolling actions.
 */
enum class ScrollDirection(val displayName: String) {
    DOWN("down"),
    UP("up"),
}

/**
 * Consequential action categories that ALWAYS require explicit user confirmation
 * before execution.
 */
enum class ConfirmationCategory(val reason: String) {
    SEND_MESSAGE("Sending a message"),
    PUBLISH_CONTENT("Publishing or posting content"),
    DELETE_INFO("Deleting information"),
    MAKE_PURCHASE("Making a purchase or order"),
    SUBMIT_FORM("Submitting a form"),
    SHARE_PERSONAL_INFO("Sharing personal information"),
    CHANGE_ACCOUNT_SETTINGS("Changing account settings"),
}

/**
 * Hard-blocked sensitive categories that SPAIDY must NEVER automate.
 */
enum class BlockedCategory(val reason: String) {
    PASSWORD_INPUT("Password entry screens cannot be automated"),
    AUTH_CODE("Authentication codes and OTP screens cannot be automated"),
    BANKING_OR_PAYMENT("Banking, wallet, and payment screens cannot be automated"),
    SECURITY_SETTINGS("Device security, lock screen, or biometric settings cannot be automated"),
}

/**
 * Result of evaluating a command, planned step, or live screen snapshot against [SpaidyActionPolicy].
 */
sealed class ActionPolicyDecision {
    data object Allow : ActionPolicyDecision()
    data class RequireConfirmation(val category: ConfirmationCategory, val message: String) : ActionPolicyDecision()
    data class Block(val category: BlockedCategory, val message: String) : ActionPolicyDecision()
}

/**
 * Individual structured phone control step.
 * Verified accessibility node actions are always preferred over blind coordinates.
 */
sealed class SpaidyActionStep(val summary: String) {
    data class OpenApp(val appQuery: String) : SpaidyActionStep("Open $appQuery")
    data object NavigateBack : SpaidyActionStep("Go back")
    data class Scroll(val direction: ScrollDirection) : SpaidyActionStep("Scroll ${direction.displayName}")
    data object IdentifyElements : SpaidyActionStep("Identify visible buttons and menus")
    data object ReadScreenAccessibility : SpaidyActionStep("Read available screen info")
    data class TapElement(val label: String) : SpaidyActionStep("Tap \"$label\"")
    data class EnterText(val targetHint: String, val text: String) : SpaidyActionStep("Enter \"$text\" into $targetHint")
}

/**
 * Ordered plan parsed from a user command.
 */
data class SpaidyActionPlan(
    val rawCommand: String,
    val understoodCommand: String,
    val steps: List<SpaidyActionStep>,
    val requestedConfirmation: ConfirmationCategory? = null,
    val unsupportedReason: String? = null,
) {
    val requiresAccessibility: Boolean
        get() = steps.any { it !is SpaidyActionStep.OpenApp }
}

/**
 * Lightweight snapshot of the active screen obtained strictly through AccessibilityService.
 * Password field contents are always masked.
 */
data class AccessibleElementInfo(
    val label: String,
    val className: String,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val isScrollable: Boolean,
    val isPassword: Boolean,
)

data class AccessibleScreenSnapshot(
    val packageName: String,
    val visibleText: String,
    val elements: List<AccessibleElementInfo>,
    val hasPasswordField: Boolean,
)

/**
 * Outcome of executing a single [SpaidyActionStep].
 */
sealed class StepExecutionResult {
    data class Success(val message: String) : StepExecutionResult()
    data class Blocked(val reason: String) : StepExecutionResult()
    data class Failure(val reason: String) : StepExecutionResult()
    data object Cancelled : StepExecutionResult()
}

/**
 * High-level lifecycle status displayed to the user for every phone action.
 */
enum class ActionExecutionStatus {
    IDLE,
    PLANNING,
    AWAITING_CONFIRMATION,
    EXECUTING,
    COMPLETED,
    FAILED,
    BLOCKED,
    CANCELLED,
}

/**
 * Historical record of a user-initiated phone control action.
 * Never records raw password or sensitive authentication input.
 */
data class SpaidyActionHistoryEntry(
    val id: Long,
    val command: String,
    val plannedSummary: String,
    val status: ActionExecutionStatus,
    val detailMessage: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Live UI snapshot emitted by [SpaidyActionEngine].
 */
data class SpaidyActionUiState(
    val status: ActionExecutionStatus = ActionExecutionStatus.IDLE,
    val understoodCommand: String = "",
    val plannedSteps: List<String> = emptyList(),
    val currentStepIndex: Int = -1,
    val statusMessage: String = "",
    val completedSteps: List<String> = emptyList(),
    val pendingConfirmation: SpaidyActionPlan? = null,
    val confirmationReason: String? = null,
    val errorMessage: String? = null,
    val accessibilityConnected: Boolean = false,
) {
    val isRunning: Boolean
        get() = status == ActionExecutionStatus.PLANNING || status == ActionExecutionStatus.EXECUTING

    val hasActiveOverlayState: Boolean
        get() = status != ActionExecutionStatus.IDLE
}
