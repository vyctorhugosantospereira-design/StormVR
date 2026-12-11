package com.stormvr.app.vrroom

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.stormvr.app.core.VoiceCommands

/**
 * COMANDOS DE VOZ (português) com o celular preso na cabeça: ouve sem parar e chama [onCommand] quando reconhece
 * "recentralizar", "câmera", "menu", "botão A", "atirar"... (lista em core/VoiceCommands).
 * Usa o reconhecedor de voz do próprio Android (Google), de preferência OFFLINE (baixe "Português (Brasil)" em
 * Configurações > Google > Voz > Reconhecimento offline, para funcionar sem internet e mais rápido).
 * Precisa rodar na thread principal (regra do SpeechRecognizer).
 */
class VoiceControl(private val ctx: Context, private val onCommand: (VoiceCommands.Cmd, String) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private var rec: SpeechRecognizer? = null
    @Volatile var listening = false
        private set
    @Volatile var lastHeard = ""
        private set
    @Volatile var lastError = ""
        private set
    private var wanted = false
    private var firedThisUtterance = false
    private var errorsInRow = 0

    fun available(): Boolean = SpeechRecognizer.isRecognitionAvailable(ctx)

    fun start() {
        main.post {
            if (wanted) return@post
            wanted = true
            if (!available()) { lastError = "este celular não tem reconhecimento de voz"; wanted = false; return@post }
            rec = SpeechRecognizer.createSpeechRecognizer(ctx).also { it.setRecognitionListener(listener) }
            listen()
        }
    }

    fun stop() {
        main.post {
            wanted = false
            listening = false
            main.removeCallbacksAndMessages(null)
            try { rec?.cancel() } catch (_: Exception) {}
            try { rec?.destroy() } catch (_: Exception) {}
            rec = null
        }
    }

    private fun listen() {
        if (!wanted) return
        val r = rec ?: return
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)        // reage no meio da frase (comando curto = resposta rápida)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
        }
        firedThisUtterance = false
        try { r.startListening(i); listening = true } catch (e: Exception) { lastError = e.javaClass.simpleName; retry(1000) }
    }

    private fun retry(ms: Long) {
        listening = false
        if (wanted) main.postDelayed({ listen() }, ms)
    }

    private fun handle(texts: List<String>?) {
        if (texts.isNullOrEmpty() || firedThisUtterance) return
        for (t in texts) {
            val c = VoiceCommands.parse(t)
            if (c != VoiceCommands.Cmd.NONE) {
                firedThisUtterance = true               // um comando por frase (o parcial e o final repetem o texto)
                lastHeard = t
                onCommand(c, t)
                return
            }
        }
        lastHeard = texts[0]
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { errorsInRow = 0 }
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partial: Bundle?) { handle(partial?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)) }
        override fun onResults(results: Bundle?) {
            handle(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
            retry(50)                                   // volta a ouvir na hora
        }
        override fun onError(error: Int) {
            // "não entendi"/"silêncio" são normais quando ninguém fala: só recomeça. Erros de verdade esperam mais.
            val benign = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            if (!benign) { errorsInRow++; lastError = "erro $error" }
            val wait = if (benign) 100L else minOf(10_000L, 500L * errorsInRow)
            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT) {
                try { rec?.cancel() } catch (_: Exception) {}
            }
            retry(wait)
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
