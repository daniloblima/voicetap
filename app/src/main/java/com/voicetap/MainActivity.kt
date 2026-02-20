package com.voicetap

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.View
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.voicetap.adapters.HistoryAdapter
import com.voicetap.adapters.HistoryItemListener
import com.voicetap.data.HistoryRepository
import com.voicetap.data.TranscriptionRecord
import com.voicetap.databinding.ActivityMainBinding
import com.voicetap.managers.AudioRecorder
import com.voicetap.managers.RecordingCallback
import com.voicetap.managers.TranscriptionManager
import com.voicetap.service.VoiceTapService
import com.voicetap.utils.Constants
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File

class MainActivity : AppCompatActivity(), RecordingCallback, HistoryItemListener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var audioRecorder: AudioRecorder
    private lateinit var transcriptionManager: TranscriptionManager
    private lateinit var historyRepository: HistoryRepository
    private lateinit var historyAdapter: HistoryAdapter

    // Timer
    private val timerHandler = Handler(Looper.getMainLooper())
    private var recordingStartTime: Long = 0
    private var hasVibratedWarning = false

    // Media Player for audio playback
    private var mediaPlayer: MediaPlayer? = null

    // Floating mode state
    private var isFloatingModeActive = false

    private val prefs by lazy {
        getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val vibrator by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            Timber.d("Permissão de áudio concedida")
            startRecording()
        } else {
            Timber.w("Permissão de áudio negada")
            showError("Permissão de microfone negada. Toque para configurar.")
        }
    }

    // Launcher para permissão de notificações (Android 13+)
    private val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            Timber.d("Permissão de notificação concedida")
            checkOverlayPermissionAndStartService()
        } else {
            Timber.w("Permissão de notificação negada")
            Toast.makeText(this, "Permissão de notificação necessária para modo flutuante", Toast.LENGTH_LONG).show()
        }
    }

    // Launcher para tela de configurações de overlay
    private val overlaySettingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (Settings.canDrawOverlays(this)) {
            Timber.d("Permissão de overlay concedida")
            startFloatingService()
        } else {
            Timber.w("Permissão de overlay negada")
            Toast.makeText(this, "Permissão de sobreposição necessária", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Timber.d("=== MainActivity onCreate ===")

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Inicializar componentes
        audioRecorder = AudioRecorder(this).apply {
            setCallback(this@MainActivity)
        }
        transcriptionManager = TranscriptionManager()
        historyRepository = HistoryRepository(this)

        // Configurar RecyclerView
        historyAdapter = HistoryAdapter(emptyList())
        historyAdapter.setListener(this)
        binding.historyRecyclerView.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = historyAdapter
        }

        // Carregar histórico
        loadHistory()

        // Configurar listeners
        setupListeners()

        updateUI(UIState.READY)
        updateFloatingModeUI()
    }

    override fun onResume() {
        super.onResume()
        // Atualizar histórico caso tenha sido modificado pelo serviço
        loadHistory()
    }

    private fun setupListeners() {
        // Botão de configurações
        binding.settingsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.recordButton.setOnClickListener {
            if (audioRecorder.isRecording()) {
                stopRecording()
            } else {
                checkPermissionAndRecord()
            }
        }

        // Botão de modo flutuante
        binding.floatingModeButton.setOnClickListener {
            if (isFloatingModeActive) {
                stopFloatingService()
            } else {
                checkPermissionsAndStartFloatingMode()
            }
        }
    }

    // ==================== FLOATING MODE ====================

    private fun checkPermissionsAndStartFloatingMode() {
        // Verificar permissão de áudio primeiro
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Permissão de microfone necessária", Toast.LENGTH_SHORT).show()
            requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }

        // Verificar permissão de notificação (Android 13+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }

        checkOverlayPermissionAndStartService()
    }

    private fun checkOverlayPermissionAndStartService() {
        if (!Settings.canDrawOverlays(this)) {
            // Mostrar dialog explicando a permissão
            AlertDialog.Builder(this)
                .setTitle("Permissão necessária")
                .setMessage("Para usar o modo flutuante, é necessário permitir que o VoiceTap apareça sobre outros apps.\n\nVocê será redirecionado para as configurações.")
                .setPositiveButton("Ir para configurações") { _, _ ->
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    overlaySettingsLauncher.launch(intent)
                }
                .setNegativeButton("Cancelar", null)
                .show()
            return
        }

        startFloatingService()
    }

    private fun startFloatingService() {
        Timber.d("Iniciando VoiceTapService")

        val intent = Intent(this, VoiceTapService::class.java).apply {
            action = VoiceTapService.ACTION_START_SERVICE
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }

        isFloatingModeActive = true
        updateFloatingModeUI()
        Toast.makeText(this, "Modo flutuante ativado", Toast.LENGTH_SHORT).show()
    }

    private fun stopFloatingService() {
        Timber.d("Parando VoiceTapService")

        val intent = Intent(this, VoiceTapService::class.java).apply {
            action = VoiceTapService.ACTION_STOP_SERVICE
        }
        startService(intent)

        isFloatingModeActive = false
        updateFloatingModeUI()
        Toast.makeText(this, "Modo flutuante desativado", Toast.LENGTH_SHORT).show()
    }

    private fun updateFloatingModeUI() {
        if (isFloatingModeActive) {
            binding.floatingModeButton.text = "Desativar"
            binding.floatingModeStatus.text = "Ativado - botão flutuante visível"
            binding.floatingModeStatus.setTextColor(getColor(android.R.color.holo_green_dark))
        } else {
            binding.floatingModeButton.text = "Ativar"
            binding.floatingModeStatus.text = "Desativado"
            binding.floatingModeStatus.setTextColor(getColor(android.R.color.darker_gray))
        }
    }

    private fun checkPermissionAndRecord() {
        when {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED -> {
                startRecording()
            }
            else -> {
                requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    private fun startRecording() {
        Timber.d("Iniciando gravação...")
        updateUI(UIState.RECORDING)
        vibrate(50) // Vibração curta ao iniciar
        recordingStartTime = System.currentTimeMillis()
        hasVibratedWarning = false
        startTimer()
        audioRecorder.startRecording()
    }

    private fun stopRecording() {
        Timber.d("Parando gravação...")
        stopTimer()
        vibrate(50) // Vibração curta ao parar
        audioRecorder.stopRecording()
    }

    // Timer para contador de tempo
    private val timerRunnable = object : Runnable {
        override fun run() {
            val elapsedMs = System.currentTimeMillis() - recordingStartTime
            val elapsedSeconds = (elapsedMs / 1000).toInt()
            val remainingSeconds = 60 - elapsedSeconds

            // Atualizar texto do timer
            val minutes = elapsedSeconds / 60
            val seconds = elapsedSeconds % 60
            binding.timerTextView.text = String.format("%02d:%02d / 01:00", minutes, seconds)

            // Últimos 10 segundos: vermelho piscante
            if (remainingSeconds <= 10 && remainingSeconds > 0) {
                binding.timerTextView.setTextColor(getColor(android.R.color.holo_red_dark))

                // Vibração de aviso apenas uma vez
                if (!hasVibratedWarning) {
                    hasVibratedWarning = true
                    vibrate(100) // Vibração mais forte de aviso
                    Timber.d("Aviso: faltam 10 segundos!")
                }

                // Efeito piscante
                if (elapsedSeconds % 2 == 0) {
                    binding.timerTextView.alpha = 1.0f
                } else {
                    binding.timerTextView.alpha = 0.5f
                }
            } else {
                binding.timerTextView.setTextColor(getColor(android.R.color.darker_gray))
                binding.timerTextView.alpha = 1.0f
            }

            timerHandler.postDelayed(this, 500) // Atualiza a cada 500ms para efeito piscante
        }
    }

    private fun startTimer() {
        binding.timerTextView.visibility = View.VISIBLE
        binding.timerTextView.text = "00:00 / 01:00"
        binding.timerTextView.setTextColor(getColor(android.R.color.darker_gray))
        binding.timerTextView.alpha = 1.0f
        timerHandler.post(timerRunnable)
    }

    private fun stopTimer() {
        timerHandler.removeCallbacks(timerRunnable)
        binding.timerTextView.visibility = View.GONE
    }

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

    // RecordingCallback
    override fun onRecordingStarted() {
        Timber.d("Callback: Gravação iniciada")
        runOnUiThread {
            updateUI(UIState.RECORDING)
        }
    }

    override fun onRecordingStopped(audioFile: File) {
        Timber.d("Callback: Gravação parada, arquivo: ${audioFile.name}")
        runOnUiThread {
            stopTimer() // Para o timer quando gravação para automaticamente
            updateUI(UIState.PROCESSING)
            transcribeAudio(audioFile)
        }
    }

    override fun onError(message: String) {
        Timber.e("Callback: Erro - $message")
        runOnUiThread {
            updateUI(UIState.READY)
            showError(message)
        }
    }

    private fun transcribeAudio(audioFile: File) {
        val apiKey = prefs.getString(Constants.KEY_API_KEY, "") ?: ""

        if (apiKey.isEmpty()) {
            showError("API Key não configurada. Toque em ⚙️ para configurar.")
            updateUI(UIState.READY)
            return
        }

        Timber.d("Transcrevendo áudio...")

        lifecycleScope.launch {
            val result = transcriptionManager.transcribe(audioFile, apiKey)

            result.onSuccess { text ->
                Timber.d("Transcrição bem-sucedida")
                handleTranscriptionSuccess(text, audioFile)
            }

            result.onFailure { error ->
                Timber.e(error, "Erro na transcrição")
                updateUI(UIState.READY)
                showError(error.message ?: "Falha na transcrição")
                // Áudio é preservado mesmo com erro
            }
        }
    }

    private fun handleTranscriptionSuccess(text: String, audioFile: File) {
        Timber.d("=== TRANSCRIÇÃO CONCLUÍDA ===")
        Timber.d("Texto: $text")

        // Copiar para clipboard
        copyToClipboard(text)

        // Salvar no histórico
        val record = TranscriptionRecord(
            timestamp = System.currentTimeMillis(),
            text = text,
            audioPath = audioFile.absolutePath
        )
        historyRepository.save(record)
        loadHistory()

        // Vibração dupla quando transcrição termina
        vibrateDouble()

        updateUI(UIState.READY)
        Toast.makeText(this, "Texto copiado!", Toast.LENGTH_SHORT).show()
    }

    private fun vibrateDouble() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val pattern = longArrayOf(0, 50, 100, 50) // pausa, vibra, pausa, vibra
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0, 50, 100, 50), -1)
            }
        } catch (e: Exception) {
            Timber.e(e, "Erro ao vibrar duplo")
        }
    }

    private fun copyToClipboard(text: String) {
        Timber.d("=== COPIANDO PARA CLIPBOARD ===")
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("VoiceTap Transcription", text)
        clipboard.setPrimaryClip(clip)
        Timber.d("Texto copiado com sucesso")
    }

    private fun loadHistory() {
        val history = historyRepository.getAll()
        Timber.d("Carregando histórico: ${history.size} itens")
        historyAdapter.updateData(history)

        binding.historyEmptyTextView.visibility = if (history.isEmpty()) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    private fun showError(message: String) {
        binding.statusTextView.visibility = View.VISIBLE
        binding.statusTextView.text = "Erro: $message"
        binding.statusTextView.setTextColor(getColor(android.R.color.holo_red_dark))
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun updateUI(state: UIState) {
        when (state) {
            UIState.READY -> {
                binding.statusTextView.visibility = View.GONE
                binding.recordButton.text = "Gravar"
                binding.recordButton.isEnabled = true
                binding.settingsButton.isEnabled = true
            }
            UIState.RECORDING -> {
                binding.statusTextView.visibility = View.VISIBLE
                binding.statusTextView.text = "Gravando..."
                binding.statusTextView.setTextColor(getColor(android.R.color.holo_red_dark))
                binding.recordButton.text = "Parar"
                binding.recordButton.isEnabled = true
                binding.settingsButton.isEnabled = false
            }
            UIState.PROCESSING -> {
                binding.statusTextView.visibility = View.VISIBLE
                binding.statusTextView.text = "Processando..."
                binding.statusTextView.setTextColor(getColor(android.R.color.holo_orange_dark))
                binding.recordButton.text = "Gravar"
                binding.recordButton.isEnabled = false
                binding.settingsButton.isEnabled = false
            }
        }
    }

    // HistoryItemListener implementation
    override fun onItemClick(record: TranscriptionRecord) {
        Timber.d("Item clicado: ${record.getPreviewText()}")
        copyToClipboard(record.text)
        Toast.makeText(this, "Texto copiado!", Toast.LENGTH_SHORT).show()
    }

    override fun onItemLongClick(record: TranscriptionRecord) {
        Timber.d("Long press em item: ${record.getPreviewText()}")
        showHistoryItemMenu(record)
    }

    override fun onDeleteClick(record: TranscriptionRecord) {
        Timber.d("Deletar item: ${record.getPreviewText()}")
        showDeleteConfirmation(record)
    }

    private fun showHistoryItemMenu(record: TranscriptionRecord) {
        // Encontrar a view do item (usamos uma abordagem diferente)
        val popup = PopupMenu(this, binding.historyRecyclerView)
        popup.menu.add(0, 1, 0, "Reproduzir áudio")
        popup.menu.add(0, 2, 1, "Refazer transcrição")
        popup.menu.add(0, 3, 2, "Baixar/Compartilhar áudio")

        popup.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                1 -> playAudio(record)
                2 -> retranscribeAudio(record)
                3 -> shareAudio(record)
            }
            true
        }

        popup.show()
    }

    // Dialog de controle de áudio
    private var audioControlDialog: AlertDialog? = null

    private fun playAudio(record: TranscriptionRecord) {
        Timber.d("Reproduzindo áudio: ${record.audioPath}")

        val audioFile = File(record.audioPath)
        if (!audioFile.exists()) {
            Toast.makeText(this, "Arquivo de áudio não encontrado", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            // Parar qualquer reprodução anterior
            stopAudioPlayback()

            mediaPlayer = MediaPlayer().apply {
                setDataSource(audioFile.absolutePath)
                prepare()
                start()
            }

            // Mostrar dialog com controle
            showAudioControlDialog()

            mediaPlayer?.setOnCompletionListener {
                dismissAudioControlDialog()
                Toast.makeText(this, "Reprodução concluída", Toast.LENGTH_SHORT).show()
                it.release()
                mediaPlayer = null
            }

        } catch (e: Exception) {
            Timber.e(e, "Erro ao reproduzir áudio")
            Toast.makeText(this, "Erro ao reproduzir: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAudioControlDialog() {
        audioControlDialog = AlertDialog.Builder(this)
            .setTitle("Reproduzindo áudio")
            .setMessage("Áudio em reprodução...")
            .setNegativeButton("Parar") { _, _ ->
                stopAudioPlayback()
            }
            .setCancelable(false)
            .show()
    }

    private fun dismissAudioControlDialog() {
        audioControlDialog?.dismiss()
        audioControlDialog = null
    }

    private fun stopAudioPlayback() {
        mediaPlayer?.let {
            if (it.isPlaying) {
                it.stop()
            }
            it.release()
        }
        mediaPlayer = null
        dismissAudioControlDialog()
    }

    private fun retranscribeAudio(record: TranscriptionRecord) {
        Timber.d("Refazendo transcrição: ${record.audioPath}")

        val audioFile = File(record.audioPath)
        if (!audioFile.exists()) {
            Toast.makeText(this, "Arquivo de áudio não encontrado", Toast.LENGTH_SHORT).show()
            return
        }

        updateUI(UIState.PROCESSING)
        Toast.makeText(this, "Refazendo transcrição...", Toast.LENGTH_SHORT).show()

        // Deletar registro antigo
        historyRepository.delete(record)

        // Transcrever novamente
        transcribeAudio(audioFile)
    }

    private fun shareAudio(record: TranscriptionRecord) {
        Timber.d("Compartilhando áudio: ${record.audioPath}")

        val audioFile = File(record.audioPath)
        if (!audioFile.exists()) {
            Toast.makeText(this, "Arquivo de áudio não encontrado", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val uri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                audioFile
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "audio/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            startActivity(Intent.createChooser(shareIntent, "Compartilhar áudio"))

        } catch (e: Exception) {
            Timber.e(e, "Erro ao compartilhar áudio")
            Toast.makeText(this, "Erro ao compartilhar: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showDeleteConfirmation(record: TranscriptionRecord) {
        AlertDialog.Builder(this)
            .setTitle("Deletar gravação")
            .setMessage("Deseja deletar esta gravação?\n\n\"${record.getPreviewText(50)}\"")
            .setPositiveButton("Deletar") { _, _ ->
                deleteRecord(record)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun deleteRecord(record: TranscriptionRecord) {
        Timber.d("Deletando registro: ${record.getPreviewText()}")

        // Deletar arquivo de áudio
        val audioFile = File(record.audioPath)
        if (audioFile.exists()) {
            audioFile.delete()
            Timber.d("Arquivo de áudio deletado")
        }

        // Deletar do histórico
        historyRepository.delete(record)
        loadHistory()

        Toast.makeText(this, "Gravação deletada", Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        timerHandler.removeCallbacks(timerRunnable)
        stopAudioPlayback()
    }

    enum class UIState {
        READY, RECORDING, PROCESSING
    }
}
