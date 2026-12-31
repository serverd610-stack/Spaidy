package com.example.control

/**
 * Deterministic natural-language command planner converting voice/text instructions
 * (English, Hindi, and Gujarati phrases) into verified structured [SpaidyActionPlan] steps.
 *
 * Clearly separates phone control from Phase 6 screen-vision explanation queries
 * (e.g., "Explain what's on my screen.").
 */
object SpaidyActionPlanner {

    private val OPEN_APP_REGEX = Regex(
        "^(?:spaidy[,\\s]+)?(?:please\\s+)?(?:open|launch|start)\\s+(.+?)[.!?]*$",
        RegexOption.IGNORE_CASE,
    )
    private val SEARCH_MULTI_STEP_REGEX = Regex(
        "^(?:spaidy[,\\s]+)?(?:please\\s+)?(?:find\\s+(?:the\\s+)?search\\s+(?:box|bar|field)\\s+(?:and\\s+)?(?:enter|type|search(?:\\s+for)?)|search\\s+for|search)\\s+(.+?)[.!?]*$",
        RegexOption.IGNORE_CASE,
    )
    private val ENTER_TEXT_REGEX = Regex(
        "^(?:spaidy[,\\s]+)?(?:please\\s+)?(?:enter|type)\\s+[\"']?(.+?)[\"']?\\s+(?:in|into)\\s+(?:the\\s+)?(.+?)[.!?]*$",
        RegexOption.IGNORE_CASE,
    )
    private val TAP_ELEMENT_REGEX = Regex(
        "^(?:spaidy[,\\s]+)?(?:please\\s+)?(?:tap|click|press|select)\\s+(?:on\\s+)?(?:the\\s+)?[\"']?(.+?)[\"']?[.!?]*$",
        RegexOption.IGNORE_CASE,
    )
    private val BACK_PHRASES = listOf(
        "go back",
        "navigate back",
        "navigate backwards",
        "press back",
        "back button",
        "back karo",
        "पीछे जाओ",
        "પાછા જાઓ",
    )
    private val SCROLL_DOWN_PHRASES = listOf(
        "scroll down",
        "swipe down",
        "move down",
        "नीचे स्क्रॉल",
        "નીચે સ્ક્રોલ",
    )
    private val SCROLL_UP_PHRASES = listOf(
        "scroll up",
        "swipe up",
        "move up",
        "ऊपर स्क्रॉल",
        "ઉપર સ્ક્રોલ",
    )
    private val IDENTIFY_ELEMENTS_PHRASES = listOf(
        "identify buttons",
        "list buttons",
        "find buttons",
        "visible buttons",
        "buttons and menus",
        "what buttons",
        "list menus",
        "show buttons",
    )
    private val READ_ACCESSIBILITY_PHRASES = listOf(
        "read accessibility",
        "accessibility info",
        "read ui info",
        "read screen controls",
    )
    private val CONSEQUENTIAL_ACTION_VERBS = listOf(
        "send a message",
        "send message",
        "send sms",
        "send email",
        "publish",
        "post ",
        "delete ",
        "remove ",
        "uninstall ",
        "buy ",
        "purchase ",
        "checkout",
        "place order",
        "submit form",
        "submit ",
        "share my phone",
        "share my email",
        "share my address",
        "share my location",
        "change account settings",
        "change my account",
        "update account",
    )

    /**
     * Returns true ONLY for actionable phone-control commands (never hijacks ordinary
     * chat or Phase 6 visual explanation prompts like "Explain what's on my screen.").
     */
    fun isActionCommand(rawText: String): Boolean {
        val clean = normalizeCommand(rawText)
        if (clean.isEmpty()) return false
        val lower = clean.lowercase()

        // Explicit Phase 6 vision explanation commands stay in SpaidyVisionEngine
        if (lower.startsWith("explain") || lower.contains("what is on my screen") || lower.contains("what's on my screen")) {
            return false
        }

        if (BACK_PHRASES.any { lower.contains(it) }) return true
        if (SCROLL_DOWN_PHRASES.any { lower.contains(it) }) return true
        if (SCROLL_UP_PHRASES.any { lower.contains(it) }) return true
        if (IDENTIFY_ELEMENTS_PHRASES.any { lower.contains(it) }) return true
        if (READ_ACCESSIBILITY_PHRASES.any { lower.contains(it) }) return true
        if (OPEN_APP_REGEX.matches(clean)) return true
        if (SEARCH_MULTI_STEP_REGEX.matches(clean)) return true
        if (ENTER_TEXT_REGEX.matches(clean)) return true
        if (TAP_ELEMENT_REGEX.matches(clean)) return true
        if (CONSEQUENTIAL_ACTION_VERBS.any { lower.contains(it) }) return true
        return false
    }

    fun plan(rawCommand: String): SpaidyActionPlan {
        val clean = normalizeCommand(rawCommand)
        val lower = clean.lowercase()

        // 1. Navigate back
        if (BACK_PHRASES.any { lower.contains(it) }) {
            return SpaidyActionPlan(
                rawCommand = rawCommand,
                understoodCommand = "Navigate back",
                steps = listOf(SpaidyActionStep.NavigateBack),
            )
        }

        // 2. Scroll down / up
        if (SCROLL_DOWN_PHRASES.any { lower.contains(it) }) {
            return SpaidyActionPlan(
                rawCommand = rawCommand,
                understoodCommand = "Scroll down",
                steps = listOf(SpaidyActionStep.Scroll(ScrollDirection.DOWN)),
            )
        }
        if (SCROLL_UP_PHRASES.any { lower.contains(it) }) {
            return SpaidyActionPlan(
                rawCommand = rawCommand,
                understoodCommand = "Scroll up",
                steps = listOf(SpaidyActionStep.Scroll(ScrollDirection.UP)),
            )
        }

        // 3. Identify visible buttons and menus
        if (IDENTIFY_ELEMENTS_PHRASES.any { lower.contains(it) }) {
            return SpaidyActionPlan(
                rawCommand = rawCommand,
                understoodCommand = "Identify visible buttons and menus",
                steps = listOf(SpaidyActionStep.IdentifyElements),
            )
        }

        // 4. Read accessibility information
        if (READ_ACCESSIBILITY_PHRASES.any { lower.contains(it) }) {
            return SpaidyActionPlan(
                rawCommand = rawCommand,
                understoodCommand = "Read available accessibility info",
                steps = listOf(SpaidyActionStep.ReadScreenAccessibility),
            )
        }

        // 5. Multi-step: Find search box and enter query
        SEARCH_MULTI_STEP_REGEX.matchEntire(clean)?.let { match ->
            val query = match.groupValues[1].trim().trim('"', '\'')
            if (query.isNotEmpty()) {
                return SpaidyActionPlan(
                    rawCommand = rawCommand,
                    understoodCommand = "Find search box and enter \"$query\"",
                    steps = listOf(
                        SpaidyActionStep.TapElement("Search"),
                        SpaidyActionStep.EnterText(targetHint = "search", text = query),
                    ),
                )
            }
        }

        // 6. Enter ordinary text into a named field
        ENTER_TEXT_REGEX.matchEntire(clean)?.let { match ->
            val text = match.groupValues[1].trim()
            val target = match.groupValues[2].trim()
            if (text.isNotEmpty() && target.isNotEmpty()) {
                return SpaidyActionPlan(
                    rawCommand = rawCommand,
                    understoodCommand = "Enter \"$text\" into $target",
                    steps = listOf(
                        SpaidyActionStep.EnterText(targetHint = target, text = text),
                    ),
                )
            }
        }

        // 7. Open installed application (multi-step supported if chained with "and search ...")
        OPEN_APP_REGEX.matchEntire(clean)?.let { match ->
            val rawTarget = match.groupValues[1].trim()
            val chainedSearch = Regex("^(.+?)\\s+and\\s+(?:search(?:\\s+for)?|find)\\s+(.+)$", RegexOption.IGNORE_CASE)
                .matchEntire(rawTarget)
            if (chainedSearch != null) {
                val appName = chainedSearch.groupValues[1].trim()
                val query = chainedSearch.groupValues[2].trim().trim('"', '\'')
                return SpaidyActionPlan(
                    rawCommand = rawCommand,
                    understoodCommand = "Open $appName and search \"$query\"",
                    steps = listOf(
                        SpaidyActionStep.OpenApp(appName),
                        SpaidyActionStep.TapElement("Search"),
                        SpaidyActionStep.EnterText(targetHint = "search", text = query),
                    ),
                )
            }
            return SpaidyActionPlan(
                rawCommand = rawCommand,
                understoodCommand = "Open $rawTarget",
                steps = listOf(SpaidyActionStep.OpenApp(rawTarget)),
            )
        }

        // 8. Tap supported interface element
        TAP_ELEMENT_REGEX.matchEntire(clean)?.let { match ->
            val label = match.groupValues[1].trim()
            if (label.isNotEmpty()) {
                return SpaidyActionPlan(
                    rawCommand = rawCommand,
                    understoodCommand = "Tap \"$label\"",
                    steps = listOf(SpaidyActionStep.TapElement(label)),
                )
            }
        }

        // 9. Consequential commands (send/delete/publish/buy/submit/share/account settings)
        // Map into a confirmable tap intent so SpaidyActionPolicy enforces confirmation before acting.
        if (CONSEQUENTIAL_ACTION_VERBS.any { lower.contains(it) }) {
            val category = detectConfirmationHint(lower)
            val fallbackLabel = when (category) {
                ConfirmationCategory.SEND_MESSAGE -> "Send"
                ConfirmationCategory.PUBLISH_CONTENT -> "Post"
                ConfirmationCategory.DELETE_INFO -> "Delete"
                ConfirmationCategory.MAKE_PURCHASE -> "Buy"
                ConfirmationCategory.SUBMIT_FORM -> "Submit"
                ConfirmationCategory.SHARE_PERSONAL_INFO -> "Share"
                ConfirmationCategory.CHANGE_ACCOUNT_SETTINGS -> "Account"
                null -> clean
            }
            return SpaidyActionPlan(
                rawCommand = rawCommand,
                understoodCommand = clean,
                steps = listOf(SpaidyActionStep.TapElement(fallbackLabel)),
                requestedConfirmation = category,
            )
        }

        return SpaidyActionPlan(
            rawCommand = rawCommand,
            understoodCommand = clean,
            steps = emptyList(),
            unsupportedReason = "I didn't recognize a supported phone control action in \"$clean\".",
        )
    }

    private fun detectConfirmationHint(lower: String): ConfirmationCategory? = when {
        lower.contains("send") -> ConfirmationCategory.SEND_MESSAGE
        lower.contains("publish") || lower.contains("post ") -> ConfirmationCategory.PUBLISH_CONTENT
        lower.contains("delete") || lower.contains("remove") || lower.contains("uninstall") -> ConfirmationCategory.DELETE_INFO
        lower.contains("buy") || lower.contains("purchase") || lower.contains("checkout") || lower.contains("order") -> ConfirmationCategory.MAKE_PURCHASE
        lower.contains("submit") -> ConfirmationCategory.SUBMIT_FORM
        lower.contains("share my") -> ConfirmationCategory.SHARE_PERSONAL_INFO
        lower.contains("account") -> ConfirmationCategory.CHANGE_ACCOUNT_SETTINGS
        else -> null
    }

    private fun normalizeCommand(raw: String): String =
        raw.trim()
            .replace(Regex("^spaidy[,:\\s]+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
}
