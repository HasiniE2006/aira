package co.aira.app

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.Toast
import android.graphics.Rect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.text.Editable
import android.text.TextWatcher
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import com.google.mlkit.nl.entityextraction.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import android.graphics.Color

class QuickCaptureActivity : Activity() {

    private lateinit var editText: EditText
    private var extractor: EntityExtractor? = null
    private var highlightJob: Job? = null
    private var isHighlighting = false // Prevention flag

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_quick_capture)

        editText = findViewById(R.id.et_quick_reminder)
        val card = findViewById<android.view.View>(R.id.quick_capture_card)
        val root = findViewById<android.view.View>(R.id.quick_capture_root)

        // Close when tapping outside the card (on the dim background)
        root.setOnClickListener {
            finish()
        }
        
        // Draggable logic for the card
        var dX = 0f
        var dY = 0f
        card.setOnTouchListener { view, event ->
            when (event.action) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    dX = view.x - event.rawX
                    dY = view.y - event.rawY
                    true
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    view.animate()
                        .x(event.rawX + dX)
                        .y(event.rawY + dY)
                        .setDuration(0)
                        .start()
                    true
                }
                else -> false
            }
        }

        // Close if keyboard is dismissed (using layout height heuristic)
        root.viewTreeObserver.addOnGlobalLayoutListener {
            val r = android.graphics.Rect()
            root.getWindowVisibleDisplayFrame(r)
            val screenHeight = root.rootView.height
            val keypadHeight = screenHeight - r.bottom
            
            // If keypad is less than 15% of screen height, it's likely closed
            if (keypadHeight < screenHeight * 0.15) {
                // Short delay to allow focus logic / IME flickers to settle
                root.postDelayed({
                    val renewedR = android.graphics.Rect()
                    root.getWindowVisibleDisplayFrame(renewedR)
                    if (screenHeight - renewedR.bottom < screenHeight * 0.15) {
                        if (!isFinishing) finish()
                    }
                }, 300)
            }
        }

        // Focus and show keyboard immediately
        editText.requestFocus()
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(editText, InputMethodManager.SHOW_IMPLICIT)

        initHighlighter()
        setupTextWatcher()

        editText.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_DONE || 
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)) {
                submitReminder()
                true
            } else {
                false
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // If focus is specifically lost to another activity/shade, close it
        if (!hasFocus && !isFinishing) {
             rootView().postDelayed({
                 if (!hasWindowFocus() && !isFinishing) finish()
             }, 200)
        }
    }


    private fun rootView(): android.view.View = findViewById(R.id.quick_capture_root)

    private fun initHighlighter() {
        val modelIdentifier = EntityExtractorOptions.ENGLISH
        extractor = EntityExtraction.getClient(
            EntityExtractorOptions.Builder(modelIdentifier).build()
        )
        extractor?.downloadModelIfNeeded()
    }

    private fun setupTextWatcher() {
        editText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (isHighlighting) return
                
                highlightJob?.cancel()
                highlightJob = CoroutineScope(Dispatchers.Main).launch {
                    delay(400) // Debounce for battery efficiency
                    performHighlighting(s.toString())
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun performHighlighting(text: String) {
        if (text.isEmpty() || extractor == null) return

        val params = EntityExtractionParams.Builder(text)
            .setReferenceTime(System.currentTimeMillis())
            .build()

        extractor?.annotate(params)?.addOnSuccessListener { entities ->
            if (isFinishing || isHighlighting) return@addOnSuccessListener
            
            val spannable = SpannableString(text)
            var hasEntities = false

            for (entity in entities) {
                // Determine color based on dominant entity type
                val types = entity.entities.map { it.type }
                val color = when {
                    // Note: Entity types are constants in com.google.mlkit.nl.entityextraction.Entity
                    types.contains(Entity.TYPE_ADDRESS) -> 0xFF3A77B3.toInt() // Aira Blue
                    types.contains(Entity.TYPE_DATE_TIME) -> 0xFF8E44AD.toInt() // Aira Purple
                    // Fallback for names if supported, or other useful entities (Green)
                    types.contains(Entity.TYPE_EMAIL) || types.contains(Entity.TYPE_URL) || 
                    types.contains(Entity.TYPE_PHONE) -> 0xFF2D8B4E.toInt() // Aira Green
                    else -> null
                }

                if (color != null) {
                    spannable.setSpan(
                        ForegroundColorSpan(color),
                        entity.start,
                        entity.end,
                        SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    hasEntities = true
                }
            }

            if (hasEntities) {
                isHighlighting = true
                val selection = editText.selectionStart
                editText.setText(spannable)
                // Restore cursor position
                if (selection <= spannable.length) {
                    editText.setSelection(selection)
                }
                isHighlighting = false
            }
        }
    }

    override fun onDestroy() {
        extractor?.close()
        super.onDestroy()
    }
    
    private fun submitReminder() {
        val text = editText.text.toString().trim()
        if (text.isEmpty()) {
            finish()
            return
        }

        // Disable input while processing
        editText.isEnabled = false
        
        val appContext = applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                // standardized way to capture
                AiraRepository.captureAsync(appContext, text)

                HapticManager.successFeedback(appContext)
                
                withContext(Dispatchers.Main) {
                    Toast.makeText(appContext, "Captured", Toast.LENGTH_SHORT).show()
                    finish()
                }

            } catch (e: Exception) {
                android.util.Log.e("QuickCapture", "Failed to save reminder", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(appContext, "Failed to capture: ${e.localizedMessage ?: "Unknown error"}", Toast.LENGTH_LONG).show()
                    editText.isEnabled = true
                    editText.requestFocus()
                }
            }
        }
    }
    
    override fun onPause() {
        super.onPause()
        // If user leaves (home button etc), just close the overlay
        if (!isFinishing) finish()
    }
}
