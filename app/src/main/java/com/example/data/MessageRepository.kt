package com.example.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class MessageRepository(private val messageDao: MessageDao) {

    val allMessages: Flow<List<MessageEntity>> = messageDao.getAllMessages()

    suspend fun insertMessage(message: MessageEntity): Long {
        return messageDao.insertMessage(message)
    }

    suspend fun deleteMessage(message: MessageEntity) {
        messageDao.deleteMessage(message)
    }

    suspend fun clearChat() {
        messageDao.clearChat()
    }

    /**
     * Placeholder function where you can hook up your offline GGUF model via llama.cpp.
     *
     * How to integrate llama.cpp:
     * 1. Add your llama.cpp JNI bindings / pre-compiled JNI libraries (.so files) to 'app/src/main/jniLibs/'.
     * 2. Place your GGUF model file (e.g. Q4_K_M or Q2_K quantized 1.5B/3B model) in 'app/src/main/assets/' or download it to internal storage.
     * 3. Instantiate llama.cpp engine with:
     *    val modelConfig = LlamaModelConfig(modelPath = modelFile.absolutePath)
     *    val llamaModel = LlamaModel.load(modelConfig)
     * 4. Call model.newContext() to handle prompt tokenization and state context tracking.
     * 5. Stream or block-sample response tokens on Dispatchers.Default until End-Of-Sequence <eos> token is found.
     *
     * Currently, this function simulates local GGUF inference with realistic latency
     * and replies contextually.
     */
    suspend fun generateOfflineAiResponse(prompt: String, systemPrompt: String, personaName: String = "Offline AI"): String = withContext(Dispatchers.Default) {
        // Simulating offline model computational load on the CPU
        delay(1500) // Realistic latency simulation for a lightweight model run locally

        val cleanedPrompt = prompt.lowercase().trim()
        val sysPromptLower = systemPrompt.lowercase()

        // Adaptive tone generation based on system prompt
        val tonePrefix = when {
            sysPromptLower.contains("pirate") -> "Ahoy, matey! 🏴‍☠️ "
            sysPromptLower.contains("angry") || sysPromptLower.contains("mad") || sysPromptLower.contains("mean") -> "Grrr, why must you interrogate me? 😠 "
            sysPromptLower.contains("friendly") || sysPromptLower.contains("sweet") || sysPromptLower.contains("lovely") -> "Hello sweet friend! 😊 "
            sysPromptLower.contains("genius") || sysPromptLower.contains("nerd") || sysPromptLower.contains("expert") || sysPromptLower.contains("code") -> "According to local compile shaders: 🤓 "
            sysPromptLower.contains("assistant") || sysPromptLower.contains("helper") -> "Understood. Local engine servicing task: ⚙️ "
            else -> ""
        }

        val baseResponse = when {
            cleanedPrompt.contains("selfie") || cleanedPrompt.contains("photo") || 
            cleanedPrompt.contains("pic") || cleanedPrompt.contains("look like") || 
            cleanedPrompt.contains("smile") || cleanedPrompt.contains("face") -> {
                "Sure! Let me snap a selfie real quick for you. Here is what I am wearing today! [SEND_SELFIE]"
            }
            cleanedPrompt.contains("voice") || cleanedPrompt.contains("audio") || 
            cleanedPrompt.contains("speak") || cleanedPrompt.contains("talk") || 
            cleanedPrompt.contains("vn") -> {
                "I am happy to send you a voice message! Here goes an offline voice memo right away."
            }
            cleanedPrompt.contains("hello") || cleanedPrompt.contains("hi") || 
            cleanedPrompt.contains("hey") || cleanedPrompt.contains("who are you") -> {
                "Hello! I am your $personaName. I persist everything securely inside our local SQLite base. You can ask me to: 'send a selfie' or 'speak to me'."
            }
            cleanedPrompt.contains("help") || cleanedPrompt.contains("features") || 
            cleanedPrompt.contains("what can you do") -> {
                "I support three rich formats: \n1. Standard text chat\n2. Real-time synthesized Voice notes (tap micro icon/ask me to speak)\n3. Instantly rendered Selfie previews! Try writing 'Take a picture'."
            }
            else -> {
                "Processed locally. Your prompt: \"$prompt\" was read by the repository LLM pattern. Try requesting a selfie!"
            }
        }

        return@withContext if (tonePrefix.isNotEmpty()) {
            if (baseResponse.contains("[SEND_SELFIE]")) {
                tonePrefix + baseResponse
            } else {
                "$tonePrefix$baseResponse"
            }
        } else {
            baseResponse
        }
    }

    /**
     * Placeholder function where you can hook up your offline TTS (Text-to-Speech) engine via sherpa-onnx.
     *
     * How to integrate sherpa-onnx:
     * 1. Add the modern 'com.k2fsa.sherpa.onnx' gradle dependency in build.gradle.kts.
     * 2. Package your VITS text-to-speech models and corresponding configuration dependencies:
     *    - model.onnx (Acoustic and vocoder combined model)
     *    - tokens.txt (Map characters/indices)
     *    - lexicon.txt (Optional mapping of word-to-phonemes)
     * 3. Construct an OfflineTts instance on start-up:
     *    val config = OfflineTtsConfig(
     *        model = OfflineTtsModelConfig(vits = OfflineTtsVitsModelConfig(model = "path_to_model.onnx", tokens = "tokens.txt")),
     *        numThreads = 4
     *    )
     *    val tts = OfflineTts(context.assets, config)
     * 4. Feed your input text into the engine. It will output float array samples or write a .wav directly.
     * 5. Save the generated .wav file format inside the cache/internal directory and return its path.
     *
     * Currently, this generates a dummy file wrapper inside context.cacheDir and returns
     * its path to simulate offline speech generation.
     */
    suspend fun generateOfflineTts(text: String, context: Context): String? = withContext(Dispatchers.IO) {
        // Simulating offline TTS synthesizing waves
        delay(1000)

        try {
            val cacheDirectory = File(context.cacheDir, "tts_voice_clips")
            if (!cacheDirectory.exists()) {
                cacheDirectory.mkdirs()
            }
            val synthesizedFile = File(cacheDirectory, "sherpa_speech_out.wav")
            
            // Write a dummy string header to pretend the audio media has cache content.
            // In the UI, we gracefully handle playback so compile and run works flawlessly.
            if (!synthesizedFile.exists() || synthesizedFile.length() == 0L) {
                synthesizedFile.writeText("MOCK_SHERPA_ONNX_PCM_HEADER_DATA")
            }
            return@withContext synthesizedFile.absolutePath
        } catch (e: Exception) {
            Log.e("OfflineTTS", "Failed to compile placeholder audio wave file", e)
            return@withContext null
        }
    }
}
