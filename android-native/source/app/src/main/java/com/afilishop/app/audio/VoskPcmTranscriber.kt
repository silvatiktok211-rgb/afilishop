package com.afilishop.app.audio

import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.InputStream

/**
 * Speech to text for mono signed PCM16 16 kHz. Runs wholly on-device.
 *
 * The model is NOT bundled. It must be explicitly installed and verified under
 * app-private storage before this is invoked; never download it from an arbitrary URL.
 * Call on Dispatchers.IO and bound the input duration.
 */
class VoskPcmTranscriber(private val modelDirectory: File) {
    fun transcribe(pcm16Mono16000: InputStream, maxSeconds: Int = 90): String {
        require(maxSeconds in 1..180)
        require(modelDirectory.isDirectory) { "Modelo português Vosk não instalado" }
        Model(modelDirectory.absolutePath).use { model ->
            Recognizer(model, 16_000f).use { recognizer ->
                val buffer = ByteArray(4_096)
                var remaining = maxSeconds * 16_000L * 2L
                val chunks = mutableListOf<String>()
                while (remaining > 0) {
                    val count = pcm16Mono16000.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                    if (count < 0) break
                    if (count == 0) continue
                    remaining -= count
                    if (recognizer.acceptWaveForm(buffer, count)) {
                        JSONObject(recognizer.result).optString("text").takeIf { it.isNotBlank() }?.let(chunks::add)
                    }
                }
                JSONObject(recognizer.finalResult).optString("text")
                    .takeIf { it.isNotBlank() }?.let(chunks::add)
                return chunks.joinToString(" ").trim()
            }
        }
    }
}
