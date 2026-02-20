package com.voicetap

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.voicetap.databinding.ActivitySettingsBinding
import com.voicetap.managers.TranscriptionManager
import com.voicetap.utils.Constants
import kotlinx.coroutines.launch
import timber.log.Timber

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var transcriptionManager: TranscriptionManager

    private val prefs by lazy {
        getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Timber.d("=== SettingsActivity onCreate ===")

        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        transcriptionManager = TranscriptionManager()

        // Carregar API Key salva
        val savedApiKey = prefs.getString(Constants.KEY_API_KEY, "") ?: ""
        if (savedApiKey.isNotEmpty()) {
            binding.apiKeyEditText.setText(savedApiKey)
            Timber.d("API Key carregada")
        }

        setupListeners()
    }

    private fun setupListeners() {
        // Botão voltar
        binding.backButton.setOnClickListener {
            finish()
        }

        // Testar API
        binding.testApiButton.setOnClickListener {
            testApiKey()
        }
    }

    private fun testApiKey() {
        val apiKey = binding.apiKeyEditText.text.toString().trim()

        if (apiKey.isEmpty()) {
            Toast.makeText(this, "Por favor, insira a API Key", Toast.LENGTH_SHORT).show()
            return
        }

        Timber.d("Testando API Key...")
        binding.testApiButton.isEnabled = false
        binding.testApiButton.text = "Testando..."

        lifecycleScope.launch {
            val result = transcriptionManager.testApiKey(apiKey)

            result.onSuccess {
                Timber.d("API Key com formato válido")
                saveApiKey(apiKey)
                binding.testApiButton.isEnabled = true
                binding.testApiButton.text = "Testar API"
                Toast.makeText(this@SettingsActivity, "✓ Formato válido - API Key salva", Toast.LENGTH_SHORT).show()
            }

            result.onFailure { error ->
                Timber.e(error, "API Key inválida")
                binding.testApiButton.isEnabled = true
                binding.testApiButton.text = "Testar API"
                Toast.makeText(this@SettingsActivity, "Erro: ${error.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun saveApiKey(apiKey: String) {
        prefs.edit()
            .putString(Constants.KEY_API_KEY, apiKey)
            .apply()
        Timber.d("API Key salva")
    }

    override fun onPause() {
        super.onPause()
        // Salvar API Key automaticamente ao sair (se não estiver vazia)
        val apiKey = binding.apiKeyEditText.text.toString().trim()
        if (apiKey.isNotEmpty()) {
            saveApiKey(apiKey)
        }
    }
}
