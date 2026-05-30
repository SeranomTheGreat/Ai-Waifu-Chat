package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.util.Base64
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.MessageEntity
import com.example.data.MessageRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import java.io.InputStream
import kotlin.random.Random

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getDatabase(application)
    private val repository = MessageRepository(database.messageDao())

    val messages: StateFlow<List<MessageEntity>> = repository.allMessages
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _isTyping = MutableStateFlow(false)
    val isTyping: StateFlow<Boolean> = _isTyping.asStateFlow()

    private val _activePlayingVoiceId = MutableStateFlow<Long?>(null)
    val activePlayingVoiceId: StateFlow<Long?> = _activePlayingVoiceId.asStateFlow()

    // Map of messageId -> playback progress (0.0f to 1.0f)
    private val _voiceProgress = MutableStateFlow<Map<Long, Float>>(emptyMap())
    val voiceProgress: StateFlow<Map<Long, Float>> = _voiceProgress.asStateFlow()

    // Cache of loaded Bitmaps decoded from the base64 assets
    private val _bitmapCache = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val bitmapCache: StateFlow<Map<String, Bitmap>> = _bitmapCache.asStateFlow()

    private var playbackJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null

    private val prefs = application.getSharedPreferences("pocket_pal_prefs", android.content.Context.MODE_PRIVATE)

    // PocketPal style model configuration and connection states
    private val _uploadedLlmModelName = MutableStateFlow<String?>(prefs.getString("uploaded_llm", null))
    val uploadedLlmModelName: StateFlow<String?> = _uploadedLlmModelName.asStateFlow()

    private val _uploadedVoiceModelName = MutableStateFlow<String?>(prefs.getString("uploaded_voice", null))
    val uploadedVoiceModelName: StateFlow<String?> = _uploadedVoiceModelName.asStateFlow()

    private val _isLlmToVoiceConnecting = MutableStateFlow(prefs.getBoolean("llm_to_voice", true)) // Connected by default to show immediate functionality!
    val isLlmToVoiceConnecting: StateFlow<Boolean> = _isLlmToVoiceConnecting.asStateFlow()

    // Dynamic customization states
    private val _systemPromptState = MutableStateFlow<String>(prefs.getString("system_prompt", "You are a smart, supportive offline voice assistant.") ?: "You are a smart, supportive offline voice assistant.")
    val systemPromptState: StateFlow<String> = _systemPromptState.asStateFlow()

    private val _customGalleryPhotos = MutableStateFlow<List<String>>(prefs.getStringSet("custom_gallery_photos", emptySet())?.toList() ?: emptyList())
    val customGalleryPhotos: StateFlow<List<String>> = _customGalleryPhotos.asStateFlow()

    private val _personaName = MutableStateFlow<String>(prefs.getString("persona_name", "Offline AI") ?: "Offline AI")
    val personaName: StateFlow<String> = _personaName.asStateFlow()

    private val _personaProfileImageUri = MutableStateFlow<String?>(prefs.getString("persona_profile_image", null))
    val personaProfileImageUri: StateFlow<String?> = _personaProfileImageUri.asStateFlow()

    private val _isDarkTheme = MutableStateFlow<Boolean>(prefs.getBoolean("is_dark_theme", false))
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    fun toggleDarkTheme() {
        val nextMode = !_isDarkTheme.value
        _isDarkTheme.value = nextMode
        prefs.edit().putBoolean("is_dark_theme", nextMode).apply()
    }

    fun updateSystemPrompt(newPrompt: String) {
        _systemPromptState.value = newPrompt
        prefs.edit().putString("system_prompt", newPrompt).apply()
    }

    fun updateOutputPersonaName(newName: String) {
        _personaName.value = newName
        prefs.edit().putString("persona_name", newName).apply()
    }

    fun updateOutputPersonaProfileImage(uri: String?) {
        _personaProfileImageUri.value = uri
        prefs.edit().putString("persona_profile_image", uri).apply()
    }

    fun uploadGalleryPhotos(uris: List<String>) {
        val updatedList = _customGalleryPhotos.value + uris
        _customGalleryPhotos.value = updatedList
        prefs.edit().putStringSet("custom_gallery_photos", updatedList.toSet()).apply()
    }

    fun setLlmModel(name: String?) {
        _uploadedLlmModelName.value = name
        prefs.edit().putString("uploaded_llm", name).apply()
    }

    fun setVoiceModel(name: String?) {
        _uploadedVoiceModelName.value = name
        prefs.edit().putString("uploaded_voice", name).apply()
    }

    fun setLlmToVoiceConnecting(enabled: Boolean) {
        _isLlmToVoiceConnecting.value = enabled
        prefs.edit().putBoolean("llm_to_voice", enabled).apply()
    }

    init {
        // Clear templates - active blank database state expected on launch!
    }

    private fun decodeUriScaled(context: android.content.Context, uri: android.net.Uri, maxDim: Int): Bitmap? {
        return try {
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }

            val srcWidth = options.outWidth
            val srcHeight = options.outHeight

            var inSampleSize = 1
            if (srcWidth > maxDim || srcHeight > maxDim) {
                val halfWidth = srcWidth / 2
                val halfHeight = srcHeight / 2
                while (halfWidth / inSampleSize >= maxDim && halfHeight / inSampleSize >= maxDim) {
                    inSampleSize *= 2
                }
            }

            val decodeOptions = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
            }

            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            }
        } catch (t: Throwable) {
            Log.e("ChatViewModel", "Error decoding scaled uri $uri", t)
            null
        }
    }

    private fun decodeByteArrayScaled(data: ByteArray, maxDim: Int): Bitmap? {
        return try {
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeByteArray(data, 0, data.size, options)

            val srcWidth = options.outWidth
            val srcHeight = options.outHeight

            var inSampleSize = 1
            if (srcWidth > maxDim || srcHeight > maxDim) {
                val halfWidth = srcWidth / 2
                val halfHeight = srcHeight / 2
                while (halfWidth / inSampleSize >= maxDim && halfHeight / inSampleSize >= maxDim) {
                    inSampleSize *= 2
                }
            }

            val decodeOptions = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
            }
            BitmapFactory.decodeByteArray(data, 0, data.size, decodeOptions)
        } catch (t: Throwable) {
            Log.e("ChatViewModel", "Error decoding scaled bytearray", t)
            null
        }
    }

    /**
     * Reads a base64 from the selfies folder inside assets on-the-fly,
     * decodes it to a Bitmap, and caches it to prevent disk-read thrashing.
     */
    fun getOrLoadSelfieBitmap(assetPath: String): Bitmap? {
        val currentCache = _bitmapCache.value
        if (currentCache.containsKey(assetPath)) {
            return currentCache[assetPath]
        }

        return try {
            val context = getApplication<Application>()
            val decodedBitmap = if (assetPath.startsWith("content://") || assetPath.startsWith("file://")) {
                val uri = android.net.Uri.parse(assetPath)
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (pe: Exception) {
                    // Ignore if permission take is not supported or already available
                }
                decodeUriScaled(context, uri, 800)
            } else {
                // Ensure full assets/selfies prefixing is normalized
                val assetFileName = if (assetPath.startsWith("selfies/")) assetPath else "selfies/$assetPath"
                val stream: InputStream = context.assets.open(assetFileName)
                val base64String = stream.bufferedReader().use { it.readText() }.trim()
                val bytePayload = Base64.decode(base64String, Base64.DEFAULT)
                decodeByteArrayScaled(bytePayload, 800)
            }
            if (decodedBitmap != null) {
                _bitmapCache.value = currentCache + (assetPath to decodedBitmap)
                decodedBitmap
            } else {
                null
            }
        } catch (t: Throwable) {
            Log.e("ChatViewModel", "Throwable loading asset bitmap for $assetPath", t)
            null
        }
    }

    fun sendTextMessage(text: String) {
        val trimmedText = text.trim()
        if (trimmedText.isEmpty()) return

        viewModelScope.launch {
            // Write User Text message to SQLite
            repository.insertMessage(
                MessageEntity(
                    content = trimmedText,
                    isSender = true,
                    type = "TEXT"
                )
            )

            // Trigger "typing..." status indicator
            _isTyping.value = true

            // Prompt GGUF simulation response (which has our llama.cpp integrations hooks)
            var responseText = repository.generateOfflineAiResponse(trimmedText, _systemPromptState.value, _personaName.value)

            // If a custom LLM is uploaded/configured, prepend it
            val activeLlmName = _uploadedLlmModelName.value
            val displayText = if (activeLlmName != null) {
                "[$activeLlmName]\n$responseText"
            } else {
                responseText
            }

            // Asset dispatch logic: check for GGUF send selfie response tag
            if (responseText.contains("[SEND_SELFIE]")) {
                val cleanedText = responseText.replace("[SEND_SELFIE]", "").trim()
                val displayCleanedText = if (activeLlmName != null) {
                    "[$activeLlmName]\n$cleanedText"
                } else {
                    cleanedText
                }
                if (cleanedText.isNotEmpty()) {
                    repository.insertMessage(
                        MessageEntity(
                            content = displayCleanedText,
                            isSender = false,
                            type = "TEXT"
                        )
                    )
                }

                // Retrieve a random selfie asset filename from 'assets/selfies'
                val randomSelfieAsset = getRandomSelfieAsset()
                repository.insertMessage(
                    MessageEntity(
                        content = "Selfie Attachment 📸",
                        isSender = false,
                        type = "IMAGE",
                        extraPath = randomSelfieAsset
                    )
                )
            } else {
                // Insert the LLM generated response
                repository.insertMessage(
                    MessageEntity(
                        content = displayText,
                        isSender = false,
                        type = "TEXT"
                    )
                )

                // LLM ➡️ VOICE Direct pipeline connection check
                if (_isLlmToVoiceConnecting.value) {
                    val activeVoiceName = _uploadedVoiceModelName.value ?: "Synthetic Default Voice"
                    
                    // Offline TTS Speech synthesis using the LLM output text!
                    val ttsPath = repository.generateOfflineTts(responseText, getApplication())
                    if (ttsPath != null) {
                        repository.insertMessage(
                            MessageEntity(
                                content = "Auto-synthesized voice via $activeVoiceName",
                                isSender = false,
                                type = "VOICE",
                                extraPath = ttsPath,
                                voiceDuration = Random.nextInt(4, 11)
                            )
                        )
                    }
                } else {
                    // Check if they specifically asked for voice in standard mode
                    if (trimmedText.lowercase().contains("voice") || trimmedText.lowercase().contains("speak") ||
                        trimmedText.lowercase().contains("talk") || trimmedText.lowercase().contains("audio") ||
                        trimmedText.lowercase().contains("sing")) {
                        
                        val ttsPath = repository.generateOfflineTts("Synthesizing voice note capture...", getApplication())
                        if (ttsPath != null) {
                            repository.insertMessage(
                               MessageEntity(
                                    content = "Voice Message reply generated offline by Sherpa-ONNX",
                                    isSender = false,
                                    type = "VOICE",
                                    extraPath = ttsPath,
                                    voiceDuration = Random.nextInt(4, 15)
                                )
                            )
                        }
                    }
                }
            }

            _isTyping.value = false
        }
    }

    fun sendVoiceMessage(durationSeconds: Int) {
        viewModelScope.launch {
            // Write local user voice record
            val userVoicePath = File(getApplication<Application>().cacheDir, "user_voice_recording.wav").absolutePath
            repository.insertMessage(
                MessageEntity(
                    content = "User Recorded Note",
                    isSender = true,
                    type = "VOICE",
                    extraPath = userVoicePath,
                    voiceDuration = durationSeconds
                )
            )

            // Trigger AI processing state
            _isTyping.value = true
            delay(1200)

            val systemResponseText = "I received your voice note! Here is my synthesized audio response."
            repository.insertMessage(
                MessageEntity(
                    content = systemResponseText,
                    isSender = false,
                    type = "TEXT"
                )
            )

            // Sythesise response
            val replyVoicePath = repository.generateOfflineTts(systemResponseText, getApplication())
            repository.insertMessage(
                MessageEntity(
                    content = "Synthesized reply voice note",
                    isSender = false,
                    type = "VOICE",
                    extraPath = replyVoicePath,
                    voiceDuration = Random.nextInt(3, 8)
                )
            )

            _isTyping.value = false
        }
    }

    fun sendUserSelfie() {
        viewModelScope.launch {
            val randomSelfieAsset = getRandomSelfieAsset()
            repository.insertMessage(
                MessageEntity(
                    content = "My Selfie Preview 🤳",
                    isSender = true,
                    type = "IMAGE",
                    extraPath = randomSelfieAsset
                )
            )
        }
    }

    private fun getRandomSelfieAsset(): String {
        val customPhotos = _customGalleryPhotos.value
        if (customPhotos.isNotEmpty()) {
            return customPhotos[Random.nextInt(customPhotos.size)]
        }
        return try {
            val context = getApplication<Application>()
            val assetFiles = context.assets.list("selfies")
            if (!assetFiles.isNullOrEmpty()) {
                val chosenFile = assetFiles[Random.nextInt(assetFiles.size)]
                "selfies/$chosenFile"
            } else {
                "selfies/selfie1.webp"
            }
        } catch (e: Exception) {
            Log.e("ChatViewModel", "Error fetching from assets: ${e.message}")
            "selfies/selfie1.webp"
        }
    }

    fun togglePlayVoiceMessage(messageId: Long, durationSeconds: Int) {
        if (_activePlayingVoiceId.value == messageId) {
            stopVoicePlayback()
        } else {
            stopVoicePlayback()
            startVoicePlayback(messageId, durationSeconds)
        }
    }

    private fun startVoicePlayback(messageId: Long, durationSeconds: Int) {
        _activePlayingVoiceId.value = messageId
        val fixedDuration = if (durationSeconds <= 0) 5 else durationSeconds

        playbackJob = viewModelScope.launch(Dispatchers.Main) {
            val totalTicks = fixedDuration * 10
            var tickIndex = 0
            
            while (tickIndex <= totalTicks) {
                val completionPercent = tickIndex.toFloat() / totalTicks.toFloat()
                _voiceProgress.value = _voiceProgress.value + (messageId to completionPercent)
                delay(100)
                tickIndex++
            }
            
            // Clean state when finished successfully
            _voiceProgress.value = _voiceProgress.value + (messageId to 0.0f)
            _activePlayingVoiceId.value = null
        }
    }

    private fun stopVoicePlayback() {
        playbackJob?.cancel()
        playbackJob = null
        val activeId = _activePlayingVoiceId.value
        if (activeId != null) {
            _voiceProgress.value = _voiceProgress.value + (activeId to 0.0f)
        }
        _activePlayingVoiceId.value = null
        
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (e: Exception) {
            // No action needed
        }
        mediaPlayer = null
    }

    fun deleteMessage(message: MessageEntity) {
        viewModelScope.launch {
            repository.deleteMessage(message)
        }
    }

    fun clearChat() {
        viewModelScope.launch {
            stopVoicePlayback()
            repository.clearChat()
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopVoicePlayback()
    }
}
