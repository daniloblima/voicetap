package com.voicetap

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.voicetap.adapters.HistoryAdapter
import com.voicetap.data.HistoryRepository
import com.voicetap.data.TranscriptionRecord
import com.voicetap.databinding.ActivityMainBinding
import com.voicetap.managers.AudioRecorder
import com.voicetap.managers.RecordingCallback
import com.voicetap.managers.TranscriptionManager
import com.voicetap.utils.Constants
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File

class MainActivity : AppCompatActivity(), RecordingCallback {

    private lateinit var binding: ActivityMainBinding
    private lateinit var audioRecorder: AudioRecorder
    private lateinit var transcriptionManager: TranscriptionManager
    private lateinit var historyRepository: HistoryRepository
    private lateinit var historyAdapter: HistoryAdapter

    private val prefs by lazy {
        getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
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
        binding.historyRecyclerView.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = historyAdapter
        }

        // Carregar API Key salva
        val savedApiKey = prefs.getString(Constants.KEY_API_KEY, "") ?: ""
        if (savedApiKey.isNotEmpty()) {
            binding.apiKeyEditText.setText(savedApiKey)
            Timber.d("API Key carregada do SharedPreferences")
        }

        // Carregar histórico
        loadHistory()

        // Configurar listeners
        setupListeners()

        updateUI(UIState.READY)
    }

    private fun setupListeners() {
        binding.testApiButton.setOnClickListener {
            testApiKey()
        }

        binding.recordButton.setOnClickListener {
            if (audioRecorder.isRecording()) {
                stopRecording()
            } else {
                checkPermissionAndRecord()
            }
        }
    }

    private fun testApiKey() {
        val apiKey = binding.apiKeyEditText.text.toString().trim()

        if (apiKey.isEmpty()) {
            showError("Por favor, insira a API Key")
            return
        }

        Timber.d("Testando API Key...")
        updateUI(UIState.PROCESSING)

        lifecycleScope.launch {
            val result = transcriptionManager.testApiKey(apiKey)

            result.onSuccess {
                Timber.d("API Key com formato válido")
                saveApiKey(apiKey)
                updateUI(UIState.READY)
                Toast.makeText(this@MainActivity, "✓ Formato válido", Toast.LENGTH_SHORT).show()
            }

            result.onFailure { error ->
                Timber.e(error, "API Key inválida")
                updateUI(UIState.READY)
                showError(error.message ?: "Erro ao testar API Key")
            }
        }
    }

    private fun saveApiKey(apiKey: String) {
        prefs.edit()
            .putString(Constants.KEY_API_KEY, apiKey)
            .apply()
        Timber.d("API Key salva")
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
        audioRecorder.startRecording()
    }

    private fun stopRecording() {
        Timber.d("Parando gravação...")
        audioRecorder.stopRecording()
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
        val apiKey = binding.apiKeyEditText.text.toString().trim()

        if (apiKey.isEmpty()) {
            showError("API Key não configurada")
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

        // Exibir texto
        binding.transcriptionTextView.text = text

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

        updateUI(UIState.READY)
        Toast.makeText(this, "Texto copiado!", Toast.LENGTH_SHORT).show()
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
        binding.statusTextView.text = "Erro: $message"
        binding.statusTextView.setTextColor(getColor(android.R.color.holo_red_dark))
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun updateUI(state: UIState) {
        when (state) {
            UIState.READY -> {
                binding.statusTextView.text = "Pronto"
                binding.statusTextView.setTextColor(getColor(android.R.color.darker_gray))
                binding.recordButton.text = "Gravar"
                binding.recordButton.isEnabled = true
                binding.testApiButton.isEnabled = true
                binding.apiKeyEditText.isEnabled = true
            }
            UIState.RECORDING -> {
                binding.statusTextView.text = "Gravando..."
                binding.statusTextView.setTextColor(getColor(android.R.color.holo_red_dark))
                binding.recordButton.text = "Parar"
                binding.recordButton.isEnabled = true
                binding.testApiButton.isEnabled = false
                binding.apiKeyEditText.isEnabled = false
            }
            UIState.PROCESSING -> {
                binding.statusTextView.text = "Processando..."
                binding.statusTextView.setTextColor(getColor(android.R.color.holo_orange_dark))
                binding.recordButton.text = "Gravar"
                binding.recordButton.isEnabled = false
                binding.testApiButton.isEnabled = false
                binding.apiKeyEditText.isEnabled = false
            }
        }
    }

    enum class UIState {
        READY, RECORDING, PROCESSING
    }
}
