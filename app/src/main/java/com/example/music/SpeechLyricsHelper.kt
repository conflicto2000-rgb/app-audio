package com.example.music

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.data.music.LrcDocument
import com.example.data.music.LrcLine
import com.example.data.music.LrcParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class SpeechLyricsHelper(private val context: Context) {

    companion object {
        const val DISCLAIMER =
            "Aviso de precisión: El reconocimiento de voz del sistema está diseñado para voz hablada. Con música cantada e instrumental, la precisión es limitada. La transcripción se catalogará como 'Provisional (IA)' y requerirá verificación manual."
    }

    private var speechRecognizer: SpeechRecognizer? = null
    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _capturedLines = MutableStateFlow<List<LrcLine>>(emptyList())
    val capturedLines: StateFlow<List<LrcLine>> = _capturedLines.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun isAvailable(): Boolean {
        return SpeechRecognizer.isRecognitionAvailable(context)
    }

    fun startListeningAtTimestamp(currentTimestampMs: Long, onResult: (LrcLine) -> Unit) {
        if (!isAvailable()) {
            _statusMessage.value = "El reconocimiento de voz de Android no está disponible en este dispositivo."
            return
        }

        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                        _statusMessage.value = "Escuchando voz..."
                    }

                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        _isListening.value = false
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        val errorText = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH -> "No se detectó voz clara en este fragmento."
                            SpeechRecognizer.ERROR_NETWORK -> "Error de red: El reconocimiento requiere conexión."
                            SpeechRecognizer.ERROR_AUDIO -> "Error al capturar audio."
                            else -> "Reconocimiento no disponible o cancelado (código: $error)."
                        }
                        _statusMessage.value = errorText
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val bestMatch = matches?.firstOrNull()?.trim()
                        if (!bestMatch.isNullOrBlank()) {
                            val line = LrcLine(currentTimestampMs, bestMatch)
                            val currentList = _capturedLines.value.toMutableList()
                            currentList.add(line)
                            currentList.sortBy { it.timestampMs }
                            _capturedLines.value = currentList
                            _statusMessage.value = "Fragmento capturado: \"$bestMatch\""
                            onResult(line)
                        } else {
                            _statusMessage.value = "No se reconocieron palabras claras."
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            _isListening.value = false
            _statusMessage.value = "No se pudo iniciar el reconocedor: ${e.message}"
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {}
        _isListening.value = false
    }

    fun clearCaptured() {
        _capturedLines.value = emptyList()
        _statusMessage.value = null
    }

    /**
     * Builds provisional draft LRC document from current captured lines or initial time markers.
     */
    fun buildProvisionalDocument(
        title: String,
        artist: String,
        lines: List<LrcLine>
    ): LrcDocument {
        return LrcDocument(
            title = title,
            artist = artist,
            album = "Transcripción provisional",
            fileOffsetMs = 0L,
            lines = lines.sortedBy { it.timestampMs }
        )
    }

    fun release() {
        stopListening()
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
    }
}
