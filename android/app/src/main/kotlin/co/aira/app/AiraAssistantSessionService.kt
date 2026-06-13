package co.aira.app

import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

/**
 * AiraAssistantSessionService
 *
 * Provides the session for the voice interaction.
 */
class AiraAssistantSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(bundle: Bundle?): VoiceInteractionSession {
        return AiraAssistantSession(this)
    }
}
