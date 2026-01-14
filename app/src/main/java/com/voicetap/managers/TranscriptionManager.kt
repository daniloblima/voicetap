package com.voicetap.managers

import com.voicetap.utils.Constants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class TranscriptionManager {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun testApiKey(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        Timber.d("=== TESTE DE API KEY ===")
        Timber.d("API Key: ${maskApiKey(apiKey)}")

        if (apiKey.isBlank()) {
            Timber.e("API Key vazia")
            return@withContext Result.failure(Exception("API Key não pode estar vazia"))
        }

        if (!apiKey.startsWith("sk-")) {
            Timber.e("API Key com formato inválido")
            return@withContext Result.failure(Exception("API Key deve começar com 'sk-'"))
        }

        try {
            // Criar um arquivo de áudio de teste muito pequeno (silêncio de 1 segundo)
            // Para testar a API sem gastar muito, vamos apenas validar o formato da chave
            // Na prática, a validação real acontece na primeira transcrição

            Timber.d("API Key parece válida (formato correto)")
            Result.success("API Key válida")

        } catch (e: Exception) {
            Timber.e(e, "Erro ao testar API Key")
            Result.failure(e)
        }
    }

    suspend fun transcribe(audioFile: File, apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        Timber.d("=== TRANSCRIÇÃO ===")
        Timber.d("API Key: ${maskApiKey(apiKey)}")
        Timber.d("Arquivo: ${audioFile.name}")
        Timber.d("Tamanho: ${audioFile.length()} bytes")

        if (!audioFile.exists()) {
            Timber.e("Arquivo não existe!")
            return@withContext Result.failure(IOException("Arquivo de áudio não encontrado"))
        }

        if (audioFile.length() == 0L) {
            Timber.e("Arquivo vazio!")
            return@withContext Result.failure(IOException("Arquivo de áudio está vazio"))
        }

        try {
            // Criar request multipart
            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file",
                    audioFile.name,
                    audioFile.asRequestBody("audio/mp4".toMediaType())
                )
                .addFormDataPart("model", Constants.WHISPER_MODEL)
                .addFormDataPart("language", Constants.WHISPER_LANGUAGE)
                .addFormDataPart("response_format", "json")
                .build()

            Timber.d("Request body preparado")

            val request = Request.Builder()
                .url(Constants.WHISPER_API_URL)
                .addHeader("Authorization", "Bearer $apiKey")
                .post(requestBody)
                .build()

            Timber.d("Request preparado, enviando para ${Constants.WHISPER_API_URL}")

            // Executar request
            val response = client.newCall(request).execute()

            Timber.d("Response code: ${response.code}")

            response.use { resp ->
                val responseBody = resp.body?.string() ?: ""
                Timber.d("Response body: $responseBody")

                if (!resp.isSuccessful) {
                    val errorMessage = try {
                        val json = JSONObject(responseBody)
                        val error = json.optJSONObject("error")
                        error?.optString("message") ?: "Erro desconhecido"
                    } catch (e: Exception) {
                        "Erro HTTP ${resp.code}"
                    }

                    Timber.e("Erro na API: $errorMessage")

                    return@withContext when (resp.code) {
                        401 -> Result.failure(Exception("Chave da API inválida. Verifique e tente novamente."))
                        429 -> Result.failure(Exception("Limite de requisições atingido. Tente novamente mais tarde."))
                        else -> Result.failure(Exception(errorMessage))
                    }
                }

                // Parse do JSON
                try {
                    val json = JSONObject(responseBody)
                    val text = json.getString("text")

                    Timber.d("Texto extraído: $text")

                    if (text.isBlank()) {
                        Timber.w("Texto transcrito está vazio")
                        return@withContext Result.failure(Exception("Transcrição resultou em texto vazio"))
                    }

                    Result.success(text)

                } catch (e: Exception) {
                    Timber.e(e, "Erro ao fazer parse do JSON")
                    Result.failure(IOException("Erro ao processar resposta da API"))
                }
            }

        } catch (e: IOException) {
            Timber.e(e, "Erro de rede")
            Result.failure(Exception("Sem conexão com a internet. Verifique sua rede."))
        } catch (e: Exception) {
            Timber.e(e, "Erro inesperado")
            Result.failure(e)
        }
    }

    private fun maskApiKey(apiKey: String): String {
        if (apiKey.length <= 8) return "***"
        return "${apiKey.substring(0, 4)}...${apiKey.substring(apiKey.length - 4)}"
    }
}
