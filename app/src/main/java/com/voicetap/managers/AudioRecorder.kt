package com.voicetap.managers

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import com.voicetap.utils.Constants
import timber.log.Timber
import java.io.File
import java.io.IOException

interface RecordingCallback {
    fun onRecordingStarted()
    fun onRecordingStopped(audioFile: File)
    fun onError(message: String)
}

class AudioRecorder(private val context: Context) {
    private var mediaRecorder: MediaRecorder? = null
    private var audioFile: File? = null
    private var callback: RecordingCallback? = null
    private var startTime: Long = 0

    fun setCallback(callback: RecordingCallback) {
        this.callback = callback
    }

    fun startRecording() {
        Timber.d("=== INICIANDO GRAVAÇÃO ===")

        try {
            // Criar arquivo de áudio
            val timestamp = System.currentTimeMillis()
            val fileName = "audio_$timestamp${Constants.AUDIO_FORMAT_M4A}"
            audioFile = File(context.filesDir, fileName)

            Timber.d("Arquivo: ${audioFile?.absolutePath}")

            // Configurar MediaRecorder
            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(128000)
                setAudioSamplingRate(44100)
                setOutputFile(audioFile?.absolutePath)
                setMaxDuration(Constants.MAX_RECORDING_DURATION.toInt())

                setOnInfoListener { _, what, _ ->
                    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                        Timber.d("Tempo máximo atingido, parando gravação")
                        stopRecording()
                    }
                }

                prepare()
                start()
            }

            startTime = System.currentTimeMillis()
            Timber.d("Gravação iniciada com sucesso")
            callback?.onRecordingStarted()

        } catch (e: IOException) {
            Timber.e(e, "Erro ao iniciar gravação")
            callback?.onError("Erro ao iniciar gravação: ${e.message}")
            release()
        } catch (e: IllegalStateException) {
            Timber.e(e, "Estado inválido ao iniciar gravação")
            callback?.onError("Erro ao iniciar gravação: ${e.message}")
            release()
        }
    }

    fun stopRecording() {
        Timber.d("=== PARANDO GRAVAÇÃO ===")

        try {
            mediaRecorder?.apply {
                stop()
                release()
            }
            mediaRecorder = null

            val duration = System.currentTimeMillis() - startTime
            Timber.d("Duração: ${duration / 1000.0}s")

            audioFile?.let { file ->
                if (file.exists()) {
                    Timber.d("Tamanho: ${file.length()} bytes")

                    if (duration < Constants.MIN_RECORDING_DURATION) {
                        Timber.w("Gravação muito curta: ${duration}ms")
                        file.delete()
                        callback?.onError("Gravação muito curta. Fale por pelo menos 1 segundo.")
                        return
                    }

                    if (file.length() == 0L) {
                        Timber.e("Arquivo de áudio vazio!")
                        file.delete()
                        callback?.onError("Arquivo de áudio vazio. Tente novamente.")
                        return
                    }

                    Timber.d("Gravação concluída com sucesso")
                    callback?.onRecordingStopped(file)
                } else {
                    Timber.e("Arquivo de áudio não encontrado!")
                    callback?.onError("Arquivo de áudio não foi criado.")
                }
            } ?: run {
                Timber.e("audioFile é null!")
                callback?.onError("Erro ao salvar áudio.")
            }

        } catch (e: IllegalStateException) {
            Timber.e(e, "Erro ao parar gravação")
            callback?.onError("Erro ao parar gravação: ${e.message}")
        } finally {
            release()
        }
    }

    fun isRecording(): Boolean {
        return mediaRecorder != null
    }

    private fun release() {
        try {
            mediaRecorder?.release()
        } catch (e: Exception) {
            Timber.e(e, "Erro ao liberar MediaRecorder")
        }
        mediaRecorder = null
    }
}
