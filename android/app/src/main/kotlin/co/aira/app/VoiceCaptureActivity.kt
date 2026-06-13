package co.aira.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.View
import android.view.animation.OvershootInterpolator
import android.util.Log
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.*
import java.util.Locale

class VoiceCaptureActivity : Activity() {

    private var speechRecognizer: SpeechRecognizer? = null
    private val RECORD_AUDIO_REQUEST_CODE = 400
    private val handler = Handler(Looper.getMainLooper())

    // Waveform bars
    private lateinit var bars: List<View>
    private lateinit var statusText: TextView
    private lateinit var transcriptText: TextView

    // RMS smoothing
    private val barHeightsMin = floatArrayOf(12f, 20f, 32f, 20f, 12f)
    private val rmsHistory = FloatArray(5) { 0f }
    private var rmsIndex = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(resources.getIdentifier("activity_voice_capture", "layout", packageName))

        // Find views by resource identifier
        val barIds = listOf("bar_1", "bar_2", "bar_3", "bar_4", "bar_5")
        bars =
                barIds.map { name ->
                    findViewById<View>(resources.getIdentifier(name, "id", packageName))
                }
        statusText = findViewById(resources.getIdentifier("voice_status", "id", packageName))
        transcriptText =
                findViewById(resources.getIdentifier("voice_transcript", "id", packageName))

        // Tap outside to cancel
        findViewById<View>(resources.getIdentifier("voice_root", "id", packageName))
                .setOnClickListener { finishActivityCleanly() }

        // Fade in
        val root = findViewById<View>(resources.getIdentifier("voice_root", "id", packageName))
        root.alpha = 0f
        root.animate().alpha(1f).setDuration(250).start()

        // Signal widget into listening state
        AiraVoiceWidgetProvider.updateWidgetState(this, true)

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
        ) {
            startListening()
        } else {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), RECORD_AUDIO_REQUEST_CODE)
        }
    }

    override fun onRequestPermissionsResult(
            requestCode: Int,
            permissions: Array<out String>,
            grantResults: IntArray
    ) {
        if (requestCode == RECORD_AUDIO_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startListening()
            } else {
                Toast.makeText(
                                this,
                                "Microphone permission required for voice notes",
                                Toast.LENGTH_SHORT
                        )
                        .show()
                finishActivityCleanly()
            }
        } else {
            super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        }
    }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(
                            this,
                            "Speech recognition not available on this device",
                            Toast.LENGTH_SHORT
                    )
                    .show()
            finishActivityCleanly()
            return
        }

        HapticManager.successFeedback(this)
        startIdleAnimation()

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)

        val intent =
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(
                            RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                            1500L
                    )
                    putExtra(
                            RecognizerIntent
                                    .EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                            1500L
                    )
                }

        speechRecognizer?.setRecognitionListener(
                object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        statusText.text = "Listening…"
                    }

                    override fun onBeginningOfSpeech() {
                        statusText.text = "Hearing you…"
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        animateBarsFromRms(rmsdB)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        statusText.text = "Processing…"
                        stopIdleAnimation()
                        // Shrink bars to minimum
                        bars.forEachIndexed { i, bar ->
                            val dp = barHeightsMin[i]
                            bar.animate().scaleY(dp / barHeightsMin[2]).setDuration(300).start()
                        }
                    }

                    override fun onError(error: Int) {
                        val message = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                            SpeechRecognizer.ERROR_CLIENT -> "Client side error"
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permission denied"
                            SpeechRecognizer.ERROR_NETWORK -> "Network error"
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
                            SpeechRecognizer.ERROR_NO_MATCH -> "No speech heard"
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognizer busy"
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard"
                            else -> "Speech recognition failed"
                        }
                        
                        // Don't show toast for "No match" if user just didn't speak
                        if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                            Toast.makeText(this@VoiceCaptureActivity, message, Toast.LENGTH_SHORT).show()
                        }
                        
                        HapticManager.successFeedback(this@VoiceCaptureActivity)
                        handler.postDelayed({ HapticManager.successFeedback(this@VoiceCaptureActivity) }, 150)
                        
                        finishActivityCleanly()
                    }

                    override fun onResults(results: Bundle?) {
                        val matches =
                                results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!matches.isNullOrEmpty()) {
                            val text = matches[0]
                            if (text.isNotBlank()) {
                                transcriptText.text = text
                                statusText.text = "Saved ✓"

                                val appContext = applicationContext
                                CoroutineScope(Dispatchers.IO).launch {
                                    try {
                                        AiraRepository.captureAsync(appContext, text.trim())
                                        HapticManager.successFeedback(appContext)
                                        withContext(Dispatchers.Main) {
                                            // Brief pause to show "Saved" then close
                                            handler.postDelayed({ finishActivityCleanly() }, 600)
                                        }
                                    } catch (e: Exception) {
                                        Log.e("VoiceCapture", "Persistence failed", e)
                                        withContext(Dispatchers.Main) {
                                            Toast.makeText(appContext, "Failed to save reminder", Toast.LENGTH_LONG).show()
                                            finishActivityCleanly()
                                        }
                                    }
                                }
                                return
                            }
                        }
                        finishActivityCleanly()
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial =
                                partialResults?.getStringArrayList(
                                        SpeechRecognizer.RESULTS_RECOGNITION
                                )
                        if (!partial.isNullOrEmpty() && partial[0].isNotBlank()) {
                            transcriptText.text = partial[0]
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                }
        )

        speechRecognizer?.startListening(intent)
    }

    // ── Waveform animation ──

    private fun animateBarsFromRms(rmsdB: Float) {
        // Normalize RMS: typically -2 to 10, map to 0.0–1.0
        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)

        // Push into circular history for smoothing
        rmsHistory[rmsIndex % 5] = normalized
        rmsIndex++

        // Each bar gets slightly different energy
        val offsets = floatArrayOf(0.6f, 0.8f, 1.0f, 0.8f, 0.6f)

        bars.forEachIndexed { i, bar ->
            val energy = normalized * offsets[i]
            // Scale from min height to 80dp max
            val minH = barHeightsMin[i]
            val maxH = 64f
            val targetH = minH + (maxH - minH) * energy
            val scale = targetH / barHeightsMin[2]

            bar.animate()
                    .scaleY(scale)
                    .setDuration(100)
                    .setInterpolator(OvershootInterpolator(0.5f))
                    .start()
        }
    }

    // Subtle idle breathing animation when waiting for speech
    private val idleRunnable =
            object : Runnable {
                private var phase = 0f
                override fun run() {
                    phase += 0.15f
                    bars.forEachIndexed { i, bar ->
                        val offset = i * 0.5f
                        val breathe =
                                0.4f + 0.3f * kotlin.math.sin((phase + offset).toDouble()).toFloat()
                        bar.animate().scaleY(breathe).setDuration(200).start()
                    }
                    handler.postDelayed(this, 200)
                }
            }

    private fun startIdleAnimation() {
        handler.post(idleRunnable)
    }

    private fun stopIdleAnimation() {
        handler.removeCallbacks(idleRunnable)
    }

    // ── Lifecycle ──

    private fun finishActivityCleanly() {
        stopIdleAnimation()
        speechRecognizer?.destroy()
        speechRecognizer = null
        AiraVoiceWidgetProvider.updateWidgetState(this, false)

        // Fade out then finish
        val root = findViewById<View>(resources.getIdentifier("voice_root", "id", packageName))
        root.animate()
                .alpha(0f)
                .setDuration(200)
                .withEndAction {
                    finish()
                    @Suppress("DEPRECATION") overridePendingTransition(0, 0)
                }
                .start()
    }

    override fun onStop() {
        super.onStop()
        // Safety: ensure recognition stops if app goes to background
        if (!isFinishing) finishActivityCleanly()
    }

    override fun onDestroy() {
        super.onDestroy()
        cleanup()
    }

    private fun cleanup() {
        handler.removeCallbacksAndMessages(null)
        speechRecognizer?.let {
            it.stopListening()
            it.cancel()
            it.destroy()
        }
        speechRecognizer = null
        AiraVoiceWidgetProvider.updateWidgetState(this, false)
    }
}
