package com.novaai.mobile

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Foreground, wake-phrase voice loop. Android's recognizer is asked to prefer
 * offline recognition; actual offline availability depends on the installed
 * speech service and downloaded language packs.
 */
class VoiceController(
    context: Context,
    private val onCommand: (String) -> Unit,
    private val onStatus: (String) -> Unit
) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    private var active = false
    private var awaitingCommand = false
    private var pausedForReply = false
    private var ttsReady = false

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            tts?.language = Locale.getDefault()
            tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { }
                override fun onDone(utteranceId: String?) { handler.post { pausedForReply = false; scheduleListen() } }
                @Deprecated("Deprecated by Android")
                override fun onError(utteranceId: String?) { handler.post { scheduleListen() } }
            })
        }
        if (!ttsReady) onStatus("Speech output is unavailable. Install a text-to-speech voice in Android settings.")
    }

    fun start() {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            onStatus("Speech recognition is unavailable on this phone.")
            return
        }
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).also { it.setRecognitionListener(listener) }
        }
        active = true
        pausedForReply = false
        awaitingCommand = false
        onStatus("Say “Hey NOVA” to wake me.")
        listen()
    }

    fun stop() {
        active = false
        pausedForReply = false
        awaitingCommand = false
        handler.removeCallbacksAndMessages(null)
        recognizer?.cancel()
        onStatus("Voice mode paused.")
    }

    fun speak(text: String) {
        if (!active || text.isBlank()) return
        recognizer?.cancel()
        pausedForReply = true
        if (ttsReady) {
            tts?.speak(text.take(3500), TextToSpeech.QUEUE_FLUSH, null, "nova_reply")
        } else {
            onStatus("Speech output is still initializing.")
            pausedForReply = false
            scheduleListen()
        }
    }

    fun shutdown() {
        stop()
        recognizer?.destroy()
        recognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    private fun listen() {
        if (!active || pausedForReply || tts?.isSpeaking == true) return
        val service = recognizer ?: return
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            service.startListening(intent)
        } catch (_: Exception) {
            scheduleListen()
        }
    }

    private fun scheduleListen() {
        if (active) handler.postDelayed({ listen() }, 650)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { onStatus(if (awaitingCommand) "Listening for your instruction…" else "Listening for “Hey NOVA”…") }
        override fun onBeginningOfSpeech() { }
        override fun onRmsChanged(rmsdB: Float) { }
        override fun onBufferReceived(buffer: ByteArray?) { }
        override fun onEndOfSpeech() { }
        override fun onError(error: Int) { scheduleListen() }
        override fun onPartialResults(partialResults: Bundle?) { }

        override fun onResults(results: Bundle?) {
            val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotBlank()) {
                val normalized = spoken.lowercase(Locale.ROOT)
                val wake = listOf("hey nova", "hey, nova", "nova")
                val matched = wake.firstOrNull { normalized.startsWith(it) }
                if (awaitingCommand) {
                    awaitingCommand = false
                    onCommand(spoken)
                } else if (matched != null) {
                    val command = spoken.drop(matched.length).trim().trimStart(',', '.', ' ')
                    if (command.isNotBlank()) onCommand(command)
                    else {
                        awaitingCommand = true
                        speak("I'm listening.")
                    }
                }
            }
            scheduleListen()
        }

        override fun onEvent(eventType: Int, params: Bundle?) { }
    }
}
