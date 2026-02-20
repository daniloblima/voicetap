package com.voicetap.data

import org.json.JSONObject

data class TranscriptionRecord(
    val timestamp: Long,
    val text: String,
    val audioPath: String
) {
    fun toJson(): JSONObject {
        return JSONObject().apply {
            put("timestamp", timestamp)
            put("text", text)
            put("audioPath", audioPath)
        }
    }

    companion object {
        fun fromJson(json: JSONObject): TranscriptionRecord {
            return TranscriptionRecord(
                timestamp = json.getLong("timestamp"),
                text = json.getString("text"),
                audioPath = json.getString("audioPath")
            )
        }
    }

    fun getFormattedDate(): String {
        // Formato compacto: "14/01 14:35" (sem ano)
        val sdf = java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.getDefault())
        return sdf.format(java.util.Date(timestamp))
    }

    fun getPreviewText(maxLength: Int = 50): String {
        return if (text.length <= maxLength) {
            text
        } else {
            text.substring(0, maxLength) + "..."
        }
    }
}
