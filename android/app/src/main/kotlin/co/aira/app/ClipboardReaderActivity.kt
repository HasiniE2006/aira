package co.aira.app

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.util.Log
import kotlinx.coroutines.*

class ClipboardReaderActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Failsafe: close the activity quickly if focus isn't gained
        window.decorView.postDelayed({ if (!isFinishing) finish() }, 1000)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            readClipboard()
            finish()
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
            } else {
                @Suppress("DEPRECATION") overridePendingTransition(0, 0)
            }
        }
    }

    private fun readClipboard() {
        try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            if (clipboard == null || !clipboard.hasPrimaryClip()) return

            val clip = clipboard.primaryClip
            if (clip != null && clip.itemCount > 0) {
                val item = clip.getItemAt(0)
                val text = item.coerceToText(this)?.toString()

                if (!text.isNullOrBlank()) {
                    // Safeguard against massive clipboard payload
                    val safeText =
                            if (text.length > 50_000) {
                                text.substring(0, 50_000) + "...\n[Truncated for size]"
                            } else text

                    CoroutineScope(Dispatchers.IO).launch {
                        AiraRepository.captureAsync(this@ClipboardReaderActivity, safeText.trim())
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("ClipboardReader", "Failed to read clipboard", e)
        }
    }
}
