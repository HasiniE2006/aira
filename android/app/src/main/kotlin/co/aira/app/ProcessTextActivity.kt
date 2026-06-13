package co.aira.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import kotlinx.coroutines.*

/**
 * Invisible handler for ACTION_PROCESS_TEXT intents. Receives selected text from other apps.
 * MAGICAL FILTERING: Only saves as a reminder if date/time information is detected.
 */
class ProcessTextActivity : Activity() {
    
    private lateinit var taskText: android.widget.TextView
    private lateinit var timeText: android.widget.TextView
    private var detectedTask: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleProcessText()
    }

    private fun handleProcessText() {
        val intent = intent
        if (intent?.action != Intent.ACTION_PROCESS_TEXT) {
            finish()
            return
        }

        val text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
        if (text.isNullOrBlank()) {
            finish()
            return
        }

        val trimmedText = text.trim()
        val safeText = if (trimmedText.length > 500) trimmedText.take(500) else trimmedText

        val appContext = applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                // Check if text has temporal intent via ML Kit Engine
                val result = ReminderTimingEngine.calculateWithResult(appContext, safeText)
                
                if (result.intent != ReminderTimingEngine.Intent.DEFAULT) {
                    detectedTask = result.cleanedTask
                    
                    withContext(Dispatchers.Main) {
                        try {
                            setContentView(resources.getIdentifier("activity_process_text", "layout", packageName))
                            
                            taskText = findViewById(resources.getIdentifier("tv_process_task", "id", packageName))
                            timeText = findViewById(resources.getIdentifier("tv_process_time", "id", packageName))
                            val btnSave = findViewById<android.widget.TextView>(resources.getIdentifier("btn_process_save", "id", packageName))
                            val btnCancel = findViewById<android.widget.TextView>(resources.getIdentifier("btn_process_cancel", "id", packageName))
                            val root = findViewById<android.view.View>(resources.getIdentifier("process_text_root", "id", packageName))

                            // Use cleaned task name for better UX, or fallback
                            val taskDisplay = if (result.cleanedTask.isNotBlank()) {
                                result.cleanedTask
                            } else {
                                "New Reminder"
                            }
                            taskText.text = taskDisplay.replaceFirstChar { it.uppercase() }
                            
                            // Format time for the chip
                            val sdf = java.text.SimpleDateFormat("EEE, MMM d, h:mm a", java.util.Locale.getDefault())
                            timeText.text = sdf.format(java.util.Date(result.timeMs))

                            btnSave.setOnClickListener {
                                CoroutineScope(Dispatchers.IO).launch {
                                    AiraRepository.captureAsync(appContext, safeText)
                                    withContext(Dispatchers.Main) {
                                        HapticManager.successFeedback(appContext)
                                        finish()
                                    }
                                }
                            }

                            btnCancel.setOnClickListener { finish() }
                            root.setOnClickListener { finish() }

                        } catch (e: Exception) {
                            // Fallback to silent capture if UI fails
                            AiraRepository.captureAsync(appContext, safeText)
                            finish()
                        }
                    }
                } else {
                    // No date/time found, exit silently
                    withContext(Dispatchers.Main) {
                        finish()
                    }
                }
            } catch (e: Exception) {
                Log.e("ProcessTextActivity", "Failed to process text", e)
                withContext(Dispatchers.Main) {
                    finish()
                }
            }
        }
    }
}
