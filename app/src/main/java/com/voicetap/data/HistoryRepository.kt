package com.voicetap.data

import android.content.Context
import android.content.SharedPreferences
import com.voicetap.utils.Constants
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber

class HistoryRepository(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(
        Constants.PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun save(record: TranscriptionRecord) {
        Timber.d("=== SALVANDO NO HISTÓRICO ===")
        Timber.d("Texto: ${record.getPreviewText()}")
        Timber.d("Audio: ${record.audioPath}")

        val history = getAll().toMutableList()
        history.add(0, record) // Adiciona no início

        // Limitar a 10 itens
        if (history.size > Constants.MAX_HISTORY_SIZE) {
            val removed = history.removeAt(history.size - 1)
            Timber.d("Histórico cheio. Removido item mais antigo: ${removed.getFormattedDate()}")
        }

        // Salvar como JSON
        val jsonArray = JSONArray()
        history.forEach { jsonArray.put(it.toJson()) }

        prefs.edit()
            .putString(Constants.KEY_HISTORY, jsonArray.toString())
            .apply()

        Timber.d("Total de registros no histórico: ${history.size}")
    }

    fun getAll(): List<TranscriptionRecord> {
        val jsonString = prefs.getString(Constants.KEY_HISTORY, null)
        if (jsonString == null) {
            Timber.d("Histórico vazio")
            return emptyList()
        }

        val records = mutableListOf<TranscriptionRecord>()
        try {
            val jsonArray = JSONArray(jsonString)
            for (i in 0 until jsonArray.length()) {
                val json = jsonArray.getJSONObject(i)
                records.add(TranscriptionRecord.fromJson(json))
            }
            Timber.d("Histórico carregado: ${records.size} itens")
        } catch (e: Exception) {
            Timber.e(e, "Erro ao carregar histórico")
        }

        return records
    }

    fun delete(record: TranscriptionRecord) {
        Timber.d("=== DELETANDO DO HISTÓRICO ===")
        Timber.d("Texto: ${record.getPreviewText()}")

        val history = getAll().toMutableList()
        history.removeAll { it.timestamp == record.timestamp }

        val jsonArray = JSONArray()
        history.forEach { jsonArray.put(it.toJson()) }

        prefs.edit()
            .putString(Constants.KEY_HISTORY, jsonArray.toString())
            .apply()

        Timber.d("Total de registros após deleção: ${history.size}")
    }

    fun clear() {
        Timber.d("=== LIMPANDO TODO O HISTÓRICO ===")
        prefs.edit()
            .remove(Constants.KEY_HISTORY)
            .apply()
    }
}
