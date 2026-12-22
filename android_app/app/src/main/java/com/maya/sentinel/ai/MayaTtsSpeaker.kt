package com.maya.sentinel.ai

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

class MayaTtsSpeaker(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    @Volatile
    private var ready = false

    fun speak(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (tts == null) {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale.US
                    ready = true
                    tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "maya_brief")
                }
            }
            return
        }
        if (ready) {
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "maya_brief")
        }
    }

    fun shutdown() {
        ready = false
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }
}
