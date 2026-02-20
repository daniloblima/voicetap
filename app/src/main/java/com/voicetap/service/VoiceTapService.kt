package com.voicetap.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.voicetap.MainActivity
import com.voicetap.R
import com.voicetap.data.HistoryRepository
import com.voicetap.data.TranscriptionRecord
import com.voicetap.managers.TranscriptionManager
import com.voicetap.utils.Constants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File

class VoiceTapService : Service() {

    companion object {
        // v2: Novo ID força recriação do canal com IMPORTANCE_MIN
        const val CHANNEL_ID = "VoiceTapServiceChannel_v2"
        const val NOTIFICATION_ID = 1
        // TRANSCRIPTION_NOTIFICATION_ID removida - não usamos mais notificação de transcrição

        const val ACTION_START_SERVICE = "START_SERVICE"
        const val ACTION_STOP_SERVICE = "STOP_SERVICE"
        const val ACTION_TOGGLE_RECORDING = "TOGGLE_RECORDING"

        // Estados do botão flutuante
        const val STATE_IDLE = 0
        const val STATE_RECORDING = 1
        const val STATE_PROCESSING = 2
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var windowManager: WindowManager? = null
    private var floatingButton: View? = null
    private var floatingButtonIcon: ImageView? = null

    private var mediaRecorder: MediaRecorder? = null
    private var audioFile: File? = null
    private var recordingStartTime: Long = 0

    private var currentState = STATE_IDLE

    private lateinit var transcriptionManager: TranscriptionManager
    private lateinit var historyRepository: HistoryRepository

    // Timer para limite de 60 segundos
    private val timerHandler = Handler(Looper.getMainLooper())
    private var hasVibratedWarning = false

    private val vibrator by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    override fun onCreate() {
        super.onCreate()
        Timber.d("=== VoiceTapService onCreate ===")

        transcriptionManager = TranscriptionManager()
        historyRepository = HistoryRepository(this)

        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Timber.d("onStartCommand: ${intent?.action}")

        when (intent?.action) {
            ACTION_START_SERVICE -> {
                startForegroundService()
                createFloatingButton()
            }
            ACTION_STOP_SERVICE -> {
                stopFloatingButton()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            ACTION_TOGGLE_RECORDING -> {
                toggleRecording()
            }
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        Timber.d("=== VoiceTapService onDestroy ===")
        stopFloatingButton()
        stopRecordingInternal()
        timerHandler.removeCallbacksAndMessages(null)
        serviceScope.cancel()
    }

    // ==================== NOTIFICATION ====================

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "VoiceTap Service",
                NotificationManager.IMPORTANCE_MIN  // Mínima prioridade - não aparece na barra de status
            ).apply {
                description = "Mantém o botão flutuante ativo"
                setShowBadge(false)
                setSound(null, null)  // Sem som
                enableVibration(false)  // Sem vibração do canal
                enableLights(false)  // Sem LED
            }

            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun startForegroundService() {
        val notification = createServiceNotification("VoiceTap ativo", "Toque no botão flutuante para gravar")
        startForeground(NOTIFICATION_ID, notification)
    }

    private fun createServiceNotification(title: String, text: String): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, VoiceTapService::class.java).apply {
            action = ACTION_STOP_SERVICE
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_mic)  // Ícone simples para notificação
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Parar", stopPendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(title: String, text: String) {
        val notification = createServiceNotification(title, text)
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    // showTranscriptionNotification() removida - feedback agora é via Toast + vibração

    // ==================== FLOATING BUTTON ====================

    private fun createFloatingButton() {
        if (floatingButton != null) return

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 100
            y = 300
        }

        floatingButton = LayoutInflater.from(this).inflate(R.layout.floating_button, null)
        floatingButtonIcon = floatingButton?.findViewById(R.id.floatingButtonIcon)

        setupFloatingButtonTouch(layoutParams)

        try {
            windowManager?.addView(floatingButton, layoutParams)
            Timber.d("Botão flutuante criado com sucesso")
        } catch (e: Exception) {
            Timber.e(e, "Erro ao criar botão flutuante")
        }
    }

    private fun setupFloatingButtonTouch(layoutParams: WindowManager.LayoutParams) {
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isClick = true

        floatingButton?.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isClick = true
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY

                    // Se moveu mais de 10 pixels, não é click
                    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                        isClick = false
                    }

                    layoutParams.x = initialX + dx.toInt()
                    layoutParams.y = initialY + dy.toInt()
                    windowManager?.updateViewLayout(floatingButton, layoutParams)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (isClick) {
                        toggleRecording()
                    }
                    true
                }
                else -> false
            }
        }

        // Long press para abrir app
        floatingButton?.setOnLongClickListener {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(intent)
            true
        }
    }

    private fun stopFloatingButton() {
        floatingButton?.let {
            try {
                windowManager?.removeView(it)
            } catch (e: Exception) {
                Timber.e(e, "Erro ao remover botão flutuante")
            }
        }
        floatingButton = null
        floatingButtonIcon = null
    }

    private fun updateFloatingButtonState(state: Int) {
        currentState = state
        floatingButtonIcon?.let { icon ->
            when (state) {
                STATE_IDLE -> {
                    icon.setImageResource(R.drawable.ic_mic)
                    // Cinza 70% opaco para contraste com fundo branco transparente
                    icon.setColorFilter(android.graphics.Color.parseColor("#B3757575"))
                    floatingButton?.setBackgroundResource(R.drawable.floating_button_background)
                }
                STATE_RECORDING -> {
                    icon.setImageResource(R.drawable.ic_stop)
                    icon.setColorFilter(getColor(android.R.color.white))
                    floatingButton?.setBackgroundResource(R.drawable.floating_button_recording)
                }
                STATE_PROCESSING -> {
                    icon.setImageResource(R.drawable.ic_hourglass)
                    icon.setColorFilter(getColor(android.R.color.white))
                    floatingButton?.setBackgroundResource(R.drawable.floating_button_processing)
                }
            }
        }
    }

    // ==================== RECORDING ====================

    private fun toggleRecording() {
        when (currentState) {
            STATE_IDLE -> startRecording()
            STATE_RECORDING -> stopRecording()
            STATE_PROCESSING -> {
                // Ignorar durante processamento
                Toast.makeText(this, "Aguarde o processamento...", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun startRecording() {
        Timber.d("=== SERVICE: Iniciando gravação ===")

        try {
            val timestamp = System.currentTimeMillis()
            val fileName = "audio_$timestamp${Constants.AUDIO_FORMAT_M4A}"
            audioFile = File(filesDir, fileName)

            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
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
                        Timber.d("Tempo máximo atingido")
                        stopRecording()
                    }
                }

                prepare()
                start()
            }

            recordingStartTime = System.currentTimeMillis()
            hasVibratedWarning = false
            startRecordingTimer()

            updateFloatingButtonState(STATE_RECORDING)
            updateNotification("Gravando...", "Toque no botão para parar")
            vibrate(50)

            Timber.d("Gravação iniciada com sucesso")

        } catch (e: Exception) {
            Timber.e(e, "Erro ao iniciar gravação")
            Toast.makeText(this, "Erro ao iniciar gravação", Toast.LENGTH_SHORT).show()
            updateFloatingButtonState(STATE_IDLE)
        }
    }

    private fun stopRecording() {
        Timber.d("=== SERVICE: Parando gravação ===")
        stopRecordingTimer()
        vibrate(50)

        try {
            mediaRecorder?.apply {
                stop()
                release()
            }
            mediaRecorder = null

            val duration = System.currentTimeMillis() - recordingStartTime
            Timber.d("Duração: ${duration / 1000.0}s")

            audioFile?.let { file ->
                if (file.exists() && file.length() > 0 && duration >= Constants.MIN_RECORDING_DURATION) {
                    updateFloatingButtonState(STATE_PROCESSING)
                    updateNotification("Processando...", "Transcrevendo áudio...")
                    transcribeAudio(file)
                } else {
                    Timber.w("Gravação muito curta ou arquivo vazio")
                    Toast.makeText(this, "Gravação muito curta", Toast.LENGTH_SHORT).show()
                    file.delete()
                    updateFloatingButtonState(STATE_IDLE)
                    updateNotification("VoiceTap ativo", "Toque no botão flutuante para gravar")
                }
            }

        } catch (e: Exception) {
            Timber.e(e, "Erro ao parar gravação")
            updateFloatingButtonState(STATE_IDLE)
            updateNotification("VoiceTap ativo", "Toque no botão flutuante para gravar")
        }
    }

    private fun stopRecordingInternal() {
        try {
            mediaRecorder?.apply {
                stop()
                release()
            }
        } catch (e: Exception) {
            Timber.e(e, "Erro ao parar gravação interna")
        }
        mediaRecorder = null
    }

    // ==================== TRANSCRIPTION ====================

    private fun transcribeAudio(file: File) {
        val prefs = getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
        val apiKey = prefs.getString(Constants.KEY_API_KEY, "") ?: ""

        if (apiKey.isEmpty()) {
            Toast.makeText(this, "API Key não configurada", Toast.LENGTH_SHORT).show()
            updateFloatingButtonState(STATE_IDLE)
            updateNotification("VoiceTap ativo", "Configure a API Key no app")
            return
        }

        serviceScope.launch {
            val result = transcriptionManager.transcribe(file, apiKey)

            result.onSuccess { text ->
                Timber.d("Transcrição bem-sucedida: $text")

                // Copiar para clipboard
                copyToClipboard(text)

                // Salvar no histórico
                val record = TranscriptionRecord(
                    timestamp = System.currentTimeMillis(),
                    text = text,
                    audioPath = file.absolutePath
                )
                historyRepository.save(record)

                // Vibração dupla (feedback principal - substitui notificação)
                vibrateDouble()

                // Feedback via Toast (notificação removida para menos intrusividade)
                Toast.makeText(this@VoiceTapService, "Texto copiado!", Toast.LENGTH_SHORT).show()

                updateFloatingButtonState(STATE_IDLE)
                updateNotification("VoiceTap ativo", "Transcrição copiada!")
            }

            result.onFailure { error ->
                Timber.e(error, "Erro na transcrição")
                Toast.makeText(this@VoiceTapService, "Erro: ${error.message}", Toast.LENGTH_SHORT).show()

                updateFloatingButtonState(STATE_IDLE)
                updateNotification("VoiceTap ativo", "Erro na transcrição")
            }
        }
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("VoiceTap Transcription", text)
        clipboard.setPrimaryClip(clip)
        Timber.d("Texto copiado para clipboard")
    }

    // ==================== TIMER ====================

    private val timerRunnable = object : Runnable {
        override fun run() {
            val elapsedMs = System.currentTimeMillis() - recordingStartTime
            val remainingSeconds = 60 - (elapsedMs / 1000).toInt()

            // Vibração de aviso nos últimos 10 segundos
            if (remainingSeconds <= 10 && !hasVibratedWarning) {
                hasVibratedWarning = true
                vibrate(100)
                Timber.d("Aviso: faltam 10 segundos!")
            }

            timerHandler.postDelayed(this, 1000)
        }
    }

    private fun startRecordingTimer() {
        timerHandler.post(timerRunnable)
    }

    private fun stopRecordingTimer() {
        timerHandler.removeCallbacks(timerRunnable)
    }

    // ==================== VIBRATION ====================

    private fun vibrate(durationMs: Long) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
        } catch (e: Exception) {
            Timber.e(e, "Erro ao vibrar")
        }
    }

    private fun vibrateDouble() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val pattern = longArrayOf(0, 50, 100, 50)
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0, 50, 100, 50), -1)
            }
        } catch (e: Exception) {
            Timber.e(e, "Erro ao vibrar duplo")
        }
    }
}
