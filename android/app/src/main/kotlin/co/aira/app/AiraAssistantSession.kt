package co.aira.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionSession

/**
 * AiraAssistantSession
 * 
 * Handles the assistant triggering event.
 * Launches VoiceCaptureActivity to provide immediate assistant functionality.
 */
class AiraAssistantSession(context: Context) : VoiceInteractionSession(context) {

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        
        // When assistant is triggered, launch AIRA's voice capture UI
        val intent = Intent(context, VoiceCaptureActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        context.startActivity(intent)
        
        // Close the session UI immediately as we are using a separate Activity
        finish()
    }
}
