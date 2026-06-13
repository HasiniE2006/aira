package co.aira.app

import android.util.Log

/**
 * Anti-Deadline Early Warning Buffer — Post-processing intelligence layer.
 */
object DeadlineBufferProcessor {

    private const val TAG = "DeadlineBuffer"
    private const val BUFFER_MS = 2L * 24 * 60 * 60 * 1000
    private const val MIN_HORIZON_MS = BUFFER_MS

    data class BufferResult(
        val content: String,
        val timeMs: Long,
        val isBufferWarning: Boolean,
        val parentId: Long = -1L
    )

    private val PREP_VERBS = Regex("""(?i)\b(?:start|begin|work\s+on|prepare|draft|plan|outline|brainstorm|research)\b""")

    fun process(
        context: android.content.Context,
        result: ReminderTimingEngine.EngineResult,
        rawText: String,
        nowMs: Long = System.currentTimeMillis()
    ): List<BufferResult> {

        // Reverted: Use rawText for everything per user request
        val original = BufferResult(
            content = rawText,
            timeMs = result.timeMs,
            isBufferWarning = false
        )

        if (!SettingsManager.getEarlyDeadlineWarningsEnabled(context)) {
            return listOf(original)
        }

        if (result.recurrenceInfo != null) {
            return listOf(original)
        }

        val horizon = result.timeMs - nowMs
        if (horizon < MIN_HORIZON_MS) {
            return listOf(original)
        }

        if (PREP_VERBS.containsMatchIn(rawText)) {
            return listOf(original)
        }

        val bufferTimeMs = result.timeMs - BUFFER_MS
        if (bufferTimeMs <= nowMs) {
            return listOf(original)
        }

        // Reverted: Use rawText in the warning as well
        val warningText = "⚠️ Early Warning: $rawText"

        val warning = BufferResult(
            content = warningText,
            timeMs = bufferTimeMs,
            isBufferWarning = true
        )

        Log.d(TAG, "Buffer created: warning at $bufferTimeMs, deadline at ${result.timeMs}")
        return listOf(warning, original)
    }
}
