package com.voicetap.utils

object Constants {
    // SharedPreferences
    const val PREFS_NAME = "VoiceTapPrefs"
    const val KEY_API_KEY = "api_key"
    const val KEY_MAX_DURATION = "max_duration"
    const val KEY_HISTORY = "history_json"

    // OpenAI Whisper API
    const val WHISPER_API_URL = "https://api.openai.com/v1/audio/transcriptions"
    const val WHISPER_MODEL = "whisper-1"
    const val WHISPER_LANGUAGE = "pt"

    // Gravação
    const val MAX_RECORDING_DURATION = 60_000L // 60 segundos
    const val MIN_RECORDING_DURATION = 1_000L  // 1 segundo

    // Histórico
    const val MAX_HISTORY_SIZE = 10

    // Formatos de áudio
    const val AUDIO_FORMAT_M4A = ".m4a"
    const val AUDIO_MIME_TYPE = "audio/mp4a-latm"
}
