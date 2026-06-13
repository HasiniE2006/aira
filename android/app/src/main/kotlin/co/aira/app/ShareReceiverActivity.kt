package co.aira.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import kotlinx.coroutines.*

class ShareReceiverActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Handle the incoming intent
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            handleSendText(intent)
        }

        // Always finish immediately to stay invisible
        finish()
    }

    private fun handleSendText(intent: Intent) {
        try {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!sharedText.isNullOrBlank()) {
                // Safeguard against massive text blocks (e.g. sharing an entire ebook)
                val safeText =
                        if (sharedText.length > 50_000) {
                            sharedText.substring(0, 50_000) + "...\n[Truncated for size]"
                        } else sharedText

                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        AiraRepository.captureAsync(this@ShareReceiverActivity, safeText.trim())
                    } catch (e: Exception) {
                        Log.e("ShareReceiver", "Background capture failed", e)
                    }
                }
            }
        } catch (e: Exception) {
            // Catches TransactionTooLargeException if payload is massive
            Log.e("ShareReceiver", "Failed to extract shared text", e)
        }
    }
}
