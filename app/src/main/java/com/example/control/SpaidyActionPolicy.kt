package com.example.control

/**
 * Enforces safety guardrails for every Phase 7 phone control action:
 * 1. HARD BLOCK passwords, authentication codes/OTPs, banking/payment/UPI/wallet apps,
 *    and device security/lockscreen settings.
 * 2. REQUIRE EXPLICIT CONFIRMATION before sending messages, publishing content,
 *    deleting info, making purchases, submitting forms, sharing personal info,
 *    or changing account settings.
 */
object SpaidyActionPolicy {

    private val BLOCKED_PACKAGE_SUBSTRINGS = listOf(
        "bank",
        "upi",
        "paytm",
        "phonepe",
        "gpay",
        "paisa",
        "bhim",
        "paypal",
        "stripe",
        "razorpay",
        "wallet",
        "venmo",
        "cashapp",
        "binance",
        "coinbase",
        "authenticator",
        "authy",
        "1password",
        "bitwarden",
        "lastpass",
        "keepass",
        "dashlane",
        "keyguard",
    )

    private val BLOCKED_TEXT_RULES = listOf(
        BlockedCategory.PASSWORD_INPUT to Regex(
            "\\b(enter|type|confirm|current|new|reset)\\s+password\\b|\\bpassword\\s+field\\b|\\bpasscode\\b",
            RegexOption.IGNORE_CASE,
        ),
        BlockedCategory.AUTH_CODE to Regex(
            "\\bone[-\\s]?time\\s+(password|passcode|code)\\b|\\botp\\b|\\b2fa\\b|\\bverification\\s+code\\b|\\bauthenticator\\b",
            RegexOption.IGNORE_CASE,
        ),
        BlockedCategory.BANKING_OR_PAYMENT to Regex(
            "\\bupi\\s+pin\\b|\\bcvv\\b|\\bcard\\s+number\\b|\\bdebit\\s+card\\b|\\bcredit\\s+card\\b|\\bnet\\s*banking\\b|\\bmake\\s+payment\\b|\\bpay\\s+now\\b|\\bbank\\s+transfer\\b",
            RegexOption.IGNORE_CASE,
        ),
        BlockedCategory.SECURITY_SETTINGS to Regex(
            "\\bscreen\\s+lock\\b|\\bfingerprint\\b|\\bface\\s+unlock\\b|\\bbiometric\\b|\\bdevice\\s+admin\\b",
            RegexOption.IGNORE_CASE,
        ),
    )

    private val CONFIRMATION_RULES = listOf(
        ConfirmationCategory.SEND_MESSAGE to Regex(
            "\\bsend\\s+(a\\s+|the\\s+)?(message|msg|sms|text|email|mail|whatsapp|reply)\\b|\\bmessage\\s+\\w+\\b",
            RegexOption.IGNORE_CASE,
        ),
        ConfirmationCategory.PUBLISH_CONTENT to Regex(
            "\\b(publish|post|upload|tweet|broadcast)\\b",
            RegexOption.IGNORE_CASE,
        ),
        ConfirmationCategory.DELETE_INFO to Regex(
            "\\b(delete|remove|erase|uninstall|wipe|clear\\s+all)\\b",
            RegexOption.IGNORE_CASE,
        ),
        ConfirmationCategory.MAKE_PURCHASE to Regex(
            "\\b(buy|purchase|order|checkout|place\\s+order|subscribe|add\\s+to\\s+cart)\\b",
            RegexOption.IGNORE_CASE,
        ),
        ConfirmationCategory.SUBMIT_FORM to Regex(
            "\\b(submit|confirm\\s+form|apply\\s+now|register\\s+now|sign\\s+up)\\b",
            RegexOption.IGNORE_CASE,
        ),
        ConfirmationCategory.SHARE_PERSONAL_INFO to Regex(
            "\\bshare\\s+(my\\s+)?(phone|number|email|address|location|contact|profile|personal|id|aadhaar|pan)\\b",
            RegexOption.IGNORE_CASE,
        ),
        ConfirmationCategory.CHANGE_ACCOUNT_SETTINGS to Regex(
            "\\b(change|update|modify|edit)\\s+(my\\s+)?(account|privacy|profile|password|email|phone)\\b|\\blog\\s*out\\b|\\bsign\\s*out\\b",
            RegexOption.IGNORE_CASE,
        ),
    )

    fun evaluatePlan(plan: SpaidyActionPlan): ActionPolicyDecision {
        // 1. Check command text & every planned step for hard-blocked categories first
        val combinedText = buildString {
            append(plan.rawCommand)
            plan.steps.forEach { step ->
                append(' ')
                append(step.summary)
                if (step is SpaidyActionStep.EnterText) {
                    append(' ')
                    append(step.targetHint)
                    append(' ')
                    append(step.text)
                } else if (step is SpaidyActionStep.OpenApp) {
                    append(' ')
                    append(step.appQuery)
                }
            }
        }
        evaluateTextForBlock(combinedText)?.let { return it }

        // Check app query package hints for banking/payment/wallet/authenticator apps
        plan.steps.filterIsInstance<SpaidyActionStep.OpenApp>().forEach { openStep ->
            val lower = openStep.appQuery.lowercase()
            if (BLOCKED_PACKAGE_SUBSTRINGS.any { lower.contains(it) }) {
                return ActionPolicyDecision.Block(
                    category = BlockedCategory.BANKING_OR_PAYMENT,
                    message = "Opening or automating banking, payment, or password apps is blocked for safety.",
                )
            }
        }

        // 2. Require explicit confirmation for consequential categories
        val explicitCategory = plan.requestedConfirmation
            ?: CONFIRMATION_RULES.firstOrNull { (_, regex) -> regex.containsMatchIn(combinedText) }?.first
        if (explicitCategory != null) {
            return ActionPolicyDecision.RequireConfirmation(
                category = explicitCategory,
                message = "${explicitCategory.reason} requires your explicit confirmation before Spaidy acts.",
            )
        }

        return ActionPolicyDecision.Allow
    }

    /**
     * Evaluates the LIVE active screen right before executing a mutating accessibility step
     * (tap or text entry) so mid-plan redirects to password/banking screens stop immediately.
     */
    fun evaluateLiveScreenForStep(
        screen: AccessibleScreenSnapshot?,
        step: SpaidyActionStep,
    ): ActionPolicyDecision {
        val isReadOnly = step is SpaidyActionStep.IdentifyElements ||
            step is SpaidyActionStep.ReadScreenAccessibility ||
            step is SpaidyActionStep.NavigateBack
        if (isReadOnly) return ActionPolicyDecision.Allow

        if (screen != null) {
            val lowerPkg = screen.packageName.lowercase()
            if (BLOCKED_PACKAGE_SUBSTRINGS.any { lowerPkg.contains(it) }) {
                return ActionPolicyDecision.Block(
                    category = BlockedCategory.BANKING_OR_PAYMENT,
                    message = "Paused for safety: banking, payment, or authenticator app detected.",
                )
            }
            if (screen.hasPasswordField && step is SpaidyActionStep.EnterText) {
                return ActionPolicyDecision.Block(
                    category = BlockedCategory.PASSWORD_INPUT,
                    message = BlockedCategory.PASSWORD_INPUT.reason,
                )
            }
            if (step is SpaidyActionStep.TapElement || step is SpaidyActionStep.EnterText) {
                evaluateTextForBlock(screen.visibleText)?.let { return it }
            }
        }

        if (step is SpaidyActionStep.TapElement) {
            val labelLower = step.label.lowercase()
            if (labelLower.contains("password") || labelLower.contains("otp") || labelLower.contains("cvv") || labelLower.contains("pin")) {
                return ActionPolicyDecision.Block(
                    category = BlockedCategory.PASSWORD_INPUT,
                    message = BlockedCategory.PASSWORD_INPUT.reason,
                )
            }
        }

        return ActionPolicyDecision.Allow
    }

    private fun evaluateTextForBlock(text: String): ActionPolicyDecision.Block? {
        if (text.isBlank()) return null
        val match = BLOCKED_TEXT_RULES.firstOrNull { (_, regex) -> regex.containsMatchIn(text) }
        return match?.let { (category, _) ->
            ActionPolicyDecision.Block(category = category, message = category.reason)
        }
    }
}
