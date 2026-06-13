package co.aira.app

import java.util.Calendar

/**
 * GlanceIntelligence (v22.3)
 * The "Predictive Brain" for the Glance Widget.
 * Generates context-aware greetings, identifies the most relevant task,
 * and provides subtle psychological insights based on the user's schedule.
 */
object GlanceIntelligence {

    data class GlanceData(
        val greeting: String,
        val mainLine: String,
        val insight: String
    )

    fun generate(nowMs: Long, pendingReminders: List<Map<String, Any>>): GlanceData {
        val calendar = Calendar.getInstance().apply { timeInMillis = nowMs }
        val hour = calendar.get(Calendar.HOUR_OF_DAY)

        // 1. Contextual Greeting
        val greeting = when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Good night"
        }

        // 2. Identify Primary Task
        val overdue = pendingReminders.filter { 
            val t = it["reminder_time"] as? Long ?: 0L
            t > 0 && t < nowMs 
        }

        val upcoming = pendingReminders.filter { 
            val t = it["reminder_time"] as? Long ?: 0L
            t >= nowMs
        }.sortedBy { it["reminder_time"] as? Long ?: 0L }

        // 3. Logic Branching
        return when {
            overdue.isNotEmpty() -> {
                val count = overdue.size
                val main = if (count == 1) "1 item needs focus" else "$count items need focus"
                val firstTask = overdue.first()["content"] as? String ?: ""
                GlanceData(
                    greeting = "Attention",
                    mainLine = main,
                    insight = "Next: ${firstTask.take(20)}..."
                )
            }
            upcoming.isNotEmpty() -> {
                val next = upcoming.first()
                val task = next["content"] as? String ?: "Something planned"
                val timeMs = next["reminder_time"] as? Long ?: 0L
                val timeStr = formatTime(timeMs)
                
                val insight = if (upcoming.size > 3) "Busy day ahead" else "You're on track"

                GlanceData(
                    greeting = greeting,
                    mainLine = task.take(30),
                    insight = "$timeStr · $insight"
                )
            }
            else -> {
                val eveningNudge = if (hour >= 21) "Rest well" else "The schedule is clear"
                GlanceData(
                    greeting = greeting,
                    mainLine = "You're free today",
                    insight = eveningNudge
                )
            }
        }
    }

    private fun formatTime(ms: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = ms }
        val h = cal.get(Calendar.HOUR)
        val h12 = if (h == 0) 12 else h
        val m = cal.get(Calendar.MINUTE).toString().padLeft(2, '0')
        val p = if (cal.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"
        return "$h12:$m $p"
    }

    private fun String.padLeft(length: Int, char: Char): String {
        return if (this.length >= length) this else char.toString() + this
    }
}
