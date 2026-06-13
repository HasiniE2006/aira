package co.aira.app

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.nl.entityextraction.*
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentifier
import java.util.*
import java.util.concurrent.TimeUnit

/**
 * AIRA ML-Powered Scheduling Engine — v18.3 "Future-Safe"
 * Adds intelligent future-bumping for past times (e.g., "7pm" entered at 10pm).
 */
object ReminderTimingEngine {

    private const val TAG = "TimingEngine"

    enum class Intent {
        EXACT_TIME, DEFAULT
    }

    data class RecurrenceInfo(
        val type: String, // "HOURLY", "DAILY", "WEEKLY", "MONTHLY", "YEARLY"
        val interval: Int = 1,
        val daysOfWeek: List<Int> = emptyList(), // Calendar.MONDAY, etc.
        val limitCount: Int = 0,
        val endDateMs: Long = 0L
    ) {
        fun toDbString(): String {
            val daysStr = daysOfWeek.joinToString(",")
            return "$type|$interval|$daysStr|$limitCount|$endDateMs"
        }

        companion object {
            fun fromDbString(s: String): RecurrenceInfo? {
                if (s.isBlank()) return null
                val parts = s.split("|")
                if (parts.size >= 5) {
                    val type = parts[0]
                    val interval = parts[1].toIntOrNull() ?: 1
                    val daysStr = parts[2]
                    val days = if (daysStr.isBlank()) emptyList() else daysStr.split(",").mapNotNull { it.toIntOrNull() }
                    val count = parts[3].toIntOrNull() ?: 0
                    val until = parts[4].toLongOrNull() ?: 0L
                    return RecurrenceInfo(type, interval, days, count, until)
                }
                return null
            }
        }
    }

    data class EngineResult(
        val timeMs: Long,
        val confidence: Float,
        val cleanedTask: String,
        val recurrenceInfo: RecurrenceInfo?,
        val intent: Intent = Intent.DEFAULT,
        val isCancellation: Boolean = false,
        val detectedLanguage: String = "und",
        val detectedEntities: List<EntityAnnotation> = emptyList()
    )

    private val extractors = mutableMapOf<String, EntityExtractor>()
    private var languageIdentifier: LanguageIdentifier? = null

    private fun getLanguageIdentifier(): LanguageIdentifier {
        if (languageIdentifier == null) {
            languageIdentifier = LanguageIdentification.getClient()
        }
        return languageIdentifier!!
    }

    private fun getExtractor(language: String): EntityExtractor {
        return extractors.getOrPut(language) {
            EntityExtraction.getClient(
                EntityExtractorOptions.Builder(language).build()
            )
        }
    }

    /** Maps detected BCP-47 tag to ML Kit Entity Extraction constants. */
    private fun mapToSupportedLanguage(tag: String): String {
        return when (tag.lowercase(Locale.ROOT)) {
            "en" -> EntityExtractorOptions.ENGLISH
            "es" -> EntityExtractorOptions.SPANISH
            "fr" -> EntityExtractorOptions.FRENCH
            "de" -> EntityExtractorOptions.GERMAN
            "it" -> EntityExtractorOptions.ITALIAN
            "pt" -> EntityExtractorOptions.PORTUGUESE
            "nl" -> EntityExtractorOptions.DUTCH
            "zh" -> EntityExtractorOptions.CHINESE
            "ja" -> EntityExtractorOptions.JAPANESE
            "ko" -> EntityExtractorOptions.KOREAN
            "ru" -> EntityExtractorOptions.RUSSIAN
            "tr" -> EntityExtractorOptions.TURKISH
            "ar" -> EntityExtractorOptions.ARABIC
            "th" -> EntityExtractorOptions.THAI
            "pl" -> EntityExtractorOptions.POLISH
            else -> EntityExtractorOptions.ENGLISH // Fallback
        }
    }

    private fun ensureModelDownloaded(language: String, timeoutSeconds: Long = 30): Boolean {
        val extractor = getExtractor(language)
        return try {
            Tasks.await(extractor.downloadModelIfNeeded(), timeoutSeconds, TimeUnit.SECONDS)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to download/load ML Kit model for $language after $timeoutSeconds s", e)
            false
        }
    }

    /** Proactively download typical hardware-supported models (English fallback always). */
    fun preDownloadModel() {
        // Run in background without blocking the caller (called from Coroutine Scope)
        val defaultLang = EntityExtractorOptions.ENGLISH
        try {
            getExtractor(defaultLang).downloadModelIfNeeded()
                .addOnSuccessListener { 
                    Log.i(TAG, "Pre-downloaded $defaultLang model success")
                    AnalyticsManager.logEvent("ml_model_download_success", android.os.Bundle().apply {
                        putString("language", defaultLang)
                        putBoolean("pre_download", true)
                    })
                }
                .addOnFailureListener { e -> 
                    Log.w(TAG, "Pre-download failed for $defaultLang", e)
                    AnalyticsManager.logEvent("ml_model_download_failure", android.os.Bundle().apply {
                        putString("language", defaultLang)
                        putString("error", e.message ?: "unknown")
                    })
                }
        } catch (e: Exception) {
            Log.e(TAG, "Pre-download error", e)
        }
    }

    private fun detectLanguage(text: String): String {
        return try {
            Tasks.await(getLanguageIdentifier().identifyLanguage(text), 2, TimeUnit.SECONDS)
        } catch (e: Exception) {
            Log.e(TAG, "Language identification failed", e)
            "und"
        }
    }

    fun calculate(context: Context, text: String, now: Long = System.currentTimeMillis()): Long {
        return calculateWithResult(context, text, now).timeMs
    }

    fun calculateWithResult(
        context: Context, 
        text: String, 
        now: Long = System.currentTimeMillis(),
        timeoutSeconds: Long = 30
    ): EngineResult {
        // --- Woah Engine v18: Pre-processing (Sanitizer) ---
        val sanitizedText = normalizeText(text)
        
        val detectedTag = detectLanguage(sanitizedText)
        val supportedLanguage = mapToSupportedLanguage(detectedTag)
        
        Log.d(TAG, "Detected language: $detectedTag, Using model: $supportedLanguage")

        if (!ensureModelDownloaded(supportedLanguage, timeoutSeconds)) {
            Log.w(TAG, "Model check failed/timed out. Using fast fallback.")
            if (supportedLanguage != EntityExtractorOptions.ENGLISH) {
                // Try a very quick check on English
                if (ensureModelDownloaded(EntityExtractorOptions.ENGLISH, 1)) {
                    return runExtraction(context, sanitizedText, now, EntityExtractorOptions.ENGLISH, detectedTag)
                }
            }
            return EngineResult(now + 3600000, 0.1f, sanitizedText, null, detectedLanguage = detectedTag)
        }

        return runExtraction(context, sanitizedText, now, supportedLanguage, detectedTag)
    }

    private fun normalizeText(text: String): String {
        var result = text.lowercase(Locale.ROOT)
        
        // 1. Strip True Fillers (exactly, about, roughly, etc.)
        // Restored prepositions (on, the, at). ML Kit needs them for natural language context.
        val fillers = listOf("exactly", "about", "roughly", "approximately", "please", "asap", "hey", "aira", "change it to", "move to")
        for (f in fillers) {
            result = result.replace(Regex("""\b$f\b"""), "")
        }

        // 2. Normalize Number Words (one -> 1, six -> 6, etc.)
        val numMap = mapOf(
            "one" to "1", "two" to "2", "three" to "3", "four" to "4", "five" to "5",
            "six" to "6", "seven" to "7", "eight" to "8", "nine" to "9", "ten" to "10",
            "eleven" to "11", "twelve" to "12"
        )
        for ((word, digit) in numMap) {
            result = result.replace(Regex("""\b$word\b"""), digit)
        }

        return result.replace(Regex("""\s+"""), " ").trim()
    }

    private fun runExtraction(
        context: Context,
        text: String,
        now: Long,
        language: String,
        originalTag: String
    ): EngineResult {
        val params = EntityExtractionParams.Builder(text)
            .setReferenceTime(now)
            .setEntityTypesFilter(setOf(
                com.google.mlkit.nl.entityextraction.Entity.TYPE_DATE_TIME,
                com.google.mlkit.nl.entityextraction.Entity.TYPE_ADDRESS,
                com.google.mlkit.nl.entityextraction.Entity.TYPE_FLIGHT_NUMBER
            ))
            .build()

        return try {
            val annotations = Tasks.await(getExtractor(language).annotate(params), 5, TimeUnit.SECONDS)
            processAnnotations(text, annotations, now, context, originalTag)
        } catch (e: Exception) {
            Log.e(TAG, "Error during entity extraction for $language", e)
            EngineResult(now + 3600000, 0f, text, null, detectedLanguage = originalTag)
        }
    }

    private fun processAnnotations(
        rawText: String,
        annotations: List<EntityAnnotation>,
        now: Long,
        context: Context,
        languageTag: String
    ): EngineResult {
        var bestTime = 0L
        var cleanedTask = rawText
        var confidence = 0.5f

        val recurrenceMatch = findRecurrence(rawText.lowercase())
        val recurrenceInfo = recurrenceMatch?.first
        val recurrenceRange = recurrenceMatch?.second

        if (annotations.isNotEmpty()) {
            val dateTimeEntities = mutableListOf<com.google.mlkit.nl.entityextraction.DateTimeEntity>()
            
            for (ann in annotations) {
                for (entity in ann.entities) {
                    if (entity is com.google.mlkit.nl.entityextraction.DateTimeEntity) {
                        dateTimeEntities.add(entity)
                    }
                }
            }

            if (dateTimeEntities.isNotEmpty()) {
                // --- Entity Merging Strategy ---
                val cal = Calendar.getInstance().apply { timeInMillis = now }
                var dateFound = false
                var timeFound = false
                
                // Sort by granularity: Year=0, Month=1, Week=2, Day=3, Hour=4, Minute=5, Second=6
                // IMPORTANT: Sort ASCENDING so we establish the base date (Broad) first, then refine with Time (Specific).
                val sortedEntities = dateTimeEntities.sortedBy { it.dateTimeGranularity }

                for (entity in sortedEntities) {
                    val eCal = Calendar.getInstance().apply { timeInMillis = entity.timestampMillis }
                    val gran = entity.dateTimeGranularity
                    
                    // Specific Time (Hour or Minute)
                    if (gran >= 4) {
                        if (!timeFound) {
                            cal.set(Calendar.HOUR_OF_DAY, eCal.get(Calendar.HOUR_OF_DAY))
                            cal.set(Calendar.MINUTE, eCal.get(Calendar.MINUTE))
                            cal.set(Calendar.SECOND, 0)
                            cal.set(Calendar.MILLISECOND, 0)
                            timeFound = true
                        }
                        // ALSO set the date if we haven't found a separate explicit date entity yet
                        // (High-precision entities like "tomorrow at 3pm" carry date context too)
                        if (!dateFound) {
                            cal.set(Calendar.YEAR, eCal.get(Calendar.YEAR))
                            cal.set(Calendar.MONTH, eCal.get(Calendar.MONTH))
                            cal.set(Calendar.DAY_OF_MONTH, eCal.get(Calendar.DAY_OF_MONTH))
                            dateFound = true
                        }
                    }
                    
                    // Specific Date (Day or Week)
                    if (gran >= 2 && gran <= 3) {
                        if (!dateFound) {
                            cal.set(Calendar.YEAR, eCal.get(Calendar.YEAR))
                            cal.set(Calendar.MONTH, eCal.get(Calendar.MONTH))
                            cal.set(Calendar.DAY_OF_MONTH, eCal.get(Calendar.DAY_OF_MONTH))
                            dateFound = true
                        }
                    }
                }
                
                bestTime = if (dateFound || timeFound) cal.timeInMillis else dateTimeEntities[0].timestampMillis
                
                // --- Smart Future Bump (v18.3) ---
                // If the time is in the past and no explicit date (weekday/day) was found,
                // we assume it's for the next occurrence (tomorrow).
                if (bestTime > 0 && bestTime < (now - 60000)) {
                    if (!dateFound) {
                        bestTime += 24 * 60 * 60 * 1000L
                    }
                }
                
                confidence = 0.95f
            }
            
            val sb = StringBuilder(rawText)
            val rangesToRemove = annotations.map { IntRange(it.start, it.end) }.toMutableList()
            if (recurrenceRange != null) {
                rangesToRemove.add(recurrenceRange)
            }
            
            val sortedRanges = rangesToRemove.sortedByDescending { it.first }
            for (range in sortedRanges) {
                val start = range.first.coerceIn(0, sb.length)
                val end = range.last.coerceIn(start, sb.length)
                sb.delete(start, end)
            }
            cleanedTask = sb.toString().replace(Regex("\\s+"), " ").trim()
            
            // Post-cleaning: Strip trailing/leading prepositions
            val preps = Regex("(?i)^(on|at|for|the|to|in|by)\\s+|\\s+(on|at|for|the|to|in|by)$")
            cleanedTask = cleanedTask.replace(preps, "").trim()
            
        } else if (recurrenceInfo != null) {
            bestTime = calculateRecurrenceBase(now, recurrenceInfo)
            confidence = 0.8f
            val sb = StringBuilder(rawText)
            recurrenceRange?.let {
                sb.delete(it.first, it.last)
            }
            cleanedTask = sb.toString().replace(Regex("\\s+"), " ").trim()

            // Also bump recurrence base if in past (unlikely but safe)
            if (bestTime > 0 && bestTime < now) {
                bestTime += 24 * 60 * 60 * 1000L
            }
        }

        // --- Robust Multilingual Fallback for long-horizon relative dates ---
        if (bestTime == 0L) {
            val relativeTime = findRelativeOffset(rawText.lowercase())
            if (relativeTime != null) {
                bestTime = relativeTime
                confidence = 0.85f
                cleanedTask = rawText.replace(Regex("""\b(?:in|en|में|dans|nach|em|tra|fra)\b.*"""), "").replaceFirstChar { it.uppercase() }.trim()
            }
        }

        val finalTime = if (bestTime > 0) bestTime else (now + 3600000)
        val isCancellation = rawText.lowercase().contains(Regex("cancel|never mind|forget it"))

        return EngineResult(
            timeMs = finalTime,
            confidence = confidence,
            cleanedTask = cleanedTask.ifBlank { rawText }.replaceFirstChar { it.uppercase() },
            recurrenceInfo = recurrenceInfo,
            intent = if (bestTime > 0) Intent.EXACT_TIME else Intent.DEFAULT,
            isCancellation = isCancellation,
            detectedLanguage = languageTag,
            detectedEntities = annotations
        )
    }

    private fun findRelativeOffset(text: String): Long? {
        // Universal Token Mapping for Multi-Language Support
        val unitMap = mapOf(
            Calendar.MONTH to Regex("""\b(month|months|mes|meses|महीने|महीना|monat|monate|mois|mês|mese|mesi)\b"""),
            Calendar.WEEK_OF_YEAR to Regex("""\b(week|weeks|semana|semanas|हफ्ते|हफ्ता|woche|wochen|semaine|settimana|settimane)\b"""),
            Calendar.DATE to Regex("""\b(day|days|día|dias|दिन|tag|tage|jour|giorno|giorni)\b"""),
            Calendar.HOUR_OF_DAY to Regex("""\b(hour|hours|hora|horas|घंटे|घंटा|stunde|stunden|heure|ora|ore)\b"""),
            Calendar.MINUTE to Regex("""\b(minute|minutes|min|minutos|मिनट|minuten|minuto|minuti)\b""")
        )

        val cal = Calendar.getInstance()
        var foundAny = false

        // Support for Compound Offsets (e.g., "1 month and 2 weeks")
        for ((field, regex) in unitMap) {
            // Find [number] [unit]
            val compoundRegex = Regex("""(\d+)\s+""" + regex.pattern)
            val matches = compoundRegex.findAll(text)
            for (match in matches) {
                val amount = match.groupValues[1].toIntOrNull() ?: continue
                cal.add(field, amount)
                foundAny = true
            }
        }

        return if (foundAny) cal.timeInMillis else null
    }

    private fun findRecurrence(text: String): Pair<RecurrenceInfo, IntRange>? {
        val patterns = mapOf(
            Regex("""\b(?:every|each)\s+(?:day|daily)\b""") to Pair("DAILY", 1),
            Regex("""\b(?:every|each)\s+(?:week|weekly)\b""") to Pair("WEEKLY", 1),
            Regex("""\b(?:every|each)\s+(?:month|monthly)\b""") to Pair("MONTHLY", 1),
            Regex("""\b(?:every|each)\s+(?:year|yearly)\b""") to Pair("YEARLY", 1),
            Regex("""\bidaily\b""") to Pair("DAILY", 1),
            Regex("""\biweekly\b""") to Pair("WEEKLY", 1),
            Regex("""\bweekends\b""") to Pair("WEEKLY", 1),
            Regex("""\bweekdays\b""") to Pair("WEEKLY", 1)
        )

        for ((regex, info) in patterns) {
            val match = regex.find(text)
            if (match != null) {
                var days = emptyList<Int>()
                if (match.value.contains("weekend")) days = listOf(Calendar.SATURDAY, Calendar.SUNDAY)
                if (match.value.contains("weekday")) days = listOf(Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY)
                
                return RecurrenceInfo(info.first, info.second, days) to match.range
            }
        }

        val daysOfWeek = mapOf(
            "monday" to Calendar.MONDAY, "tuesday" to Calendar.TUESDAY, "wednesday" to Calendar.WEDNESDAY,
            "thursday" to Calendar.THURSDAY, "friday" to Calendar.FRIDAY, "saturday" to Calendar.SATURDAY, "sunday" to Calendar.SUNDAY,
            "mon" to Calendar.MONDAY, "tue" to Calendar.TUESDAY, "wed" to Calendar.WEDNESDAY,
            "thu" to Calendar.THURSDAY, "fri" to Calendar.FRIDAY, "sat" to Calendar.SATURDAY, "sun" to Calendar.SUNDAY
        )

        for ((name, day) in daysOfWeek) {
            val reg = Regex("""\b(?:every|each)\s+$name\b""")
            val match = reg.find(text)
            if (match != null) {
                return RecurrenceInfo("WEEKLY", 1, listOf(day)) to match.range
            }
        }

        return null
    }

    private fun calculateRecurrenceBase(now: Long, rec: RecurrenceInfo): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        if (rec.daysOfWeek.isNotEmpty()) {
            val today = cal.get(Calendar.DAY_OF_WEEK)
            val sortedDays = rec.daysOfWeek.sorted()
            val nextDay = sortedDays.firstOrNull { it > today } ?: sortedDays.first()
            
            while (cal.get(Calendar.DAY_OF_WEEK) != nextDay) {
                cal.add(Calendar.DATE, 1)
            }
        } else {
            cal.add(Calendar.HOUR_OF_DAY, 1)
        }
        return cal.timeInMillis
    }

    fun calculateNextOccurrence(baseTimeMs: Long, dbString: String): Long? {
        val rec = RecurrenceInfo.fromDbString(dbString) ?: return null
        val cal = Calendar.getInstance().apply { timeInMillis = baseTimeMs }
        
        when (rec.type) {
            "HOURLY" -> cal.add(Calendar.HOUR_OF_DAY, rec.interval)
            "DAILY" -> cal.add(Calendar.DAY_OF_YEAR, rec.interval)
            "WEEKLY" -> {
                if (rec.daysOfWeek.isEmpty()) {
                    cal.add(Calendar.WEEK_OF_YEAR, rec.interval)
                } else {
                    val currentDay = cal.get(Calendar.DAY_OF_WEEK)
                    val nextDay = rec.daysOfWeek.sorted().firstOrNull { it > currentDay }
                    if (nextDay != null) {
                        while (cal.get(Calendar.DAY_OF_WEEK) != nextDay) {
                            cal.add(Calendar.DATE, 1)
                        }
                    } else {
                        cal.add(Calendar.WEEK_OF_YEAR, rec.interval)
                        val firstDay = rec.daysOfWeek.minOrNull()!!
                        cal.set(Calendar.DAY_OF_WEEK, firstDay)
                    }
                }
            }
            "MONTHLY" -> cal.add(Calendar.MONTH, rec.interval)
            "YEARLY" -> cal.add(Calendar.YEAR, rec.interval)
            else -> return null
        }
        return cal.timeInMillis
    }

    fun extractRecurrenceString(text: String): String {
        return findRecurrence(text.lowercase())?.first?.toDbString() ?: ""
    }
}
