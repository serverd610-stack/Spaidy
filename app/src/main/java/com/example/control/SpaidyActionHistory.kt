package com.example.control

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

/**
 * Bounded in-memory log of recent phone control commands, confirmations,
 * completions, failures, blocks, and cancellations.
 * Never persists sensitive user input or passwords.
 */
class SpaidyActionHistory(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
) {
    private val idGenerator = AtomicLong(1L)
    private val _entries = MutableStateFlow<List<SpaidyActionHistoryEntry>>(emptyList())
    val entries: StateFlow<List<SpaidyActionHistoryEntry>> = _entries.asStateFlow()

    fun record(
        command: String,
        plannedSummary: String,
        status: ActionExecutionStatus,
        detailMessage: String,
    ): SpaidyActionHistoryEntry {
        val entry = SpaidyActionHistoryEntry(
            id = idGenerator.getAndIncrement(),
            command = command.trim().take(120),
            plannedSummary = plannedSummary.trim().take(160),
            status = status,
            detailMessage = detailMessage.trim().take(240),
        )
        _entries.update { current ->
            (listOf(entry) + current).take(maxEntries)
        }
        return entry
    }

    fun clear() {
        _entries.value = emptyList()
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 25
        val shared: SpaidyActionHistory = SpaidyActionHistory()
    }
}
