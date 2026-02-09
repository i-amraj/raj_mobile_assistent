package com.example.mobileassistant.llm

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * ModelDownloader - Downloads LLM models to app-specific directory
 * 
 * Models are stored in app's internal storage, so they get deleted
 * when the app is uninstalled.
 */
class ModelDownloader(private val context: Context) {

    companion object {
        private const val TAG = "ModelDownloader"
        
        // Small, fast model options (GGUF format for llama.cpp)
        // Using TinyLlama as it's small (~600MB) and fast
        const val MODEL_URL = "https://huggingface.co/TheBloke/TinyLlama-1.1B-Chat-v1.0-GGUF/resolve/main/tinyllama-1.1b-chat-v1.0.Q4_K_M.gguf"
        const val MODEL_FILENAME = "tinyllama-1.1b-chat.gguf"
        
        // Smaller alternative: Phi-2 quantized
        const val PHI2_MODEL_URL = "https://huggingface.co/TheBloke/phi-2-GGUF/resolve/main/phi-2.Q4_K_M.gguf"
        const val PHI2_MODEL_FILENAME = "phi-2.gguf"
    }

    interface DownloadCallback {
        fun onProgress(bytesDownloaded: Long, totalBytes: Long, percentage: Int)
        fun onComplete(modelPath: String)
        fun onError(error: String)
    }

    /**
     * Get the models directory (app-private, deleted on uninstall)
     */
    fun getModelsDir(): File {
        val modelsDir = File(context.filesDir, "models")
        if (!modelsDir.exists()) {
            modelsDir.mkdirs()
        }
        return modelsDir
    }

    /**
     * Check if model is already downloaded
     */
    fun isModelDownloaded(filename: String = MODEL_FILENAME): Boolean {
        val modelFile = File(getModelsDir(), filename)
        return modelFile.exists() && modelFile.length() > 0
    }

    /**
     * Get the path to the downloaded model
     */
    fun getModelPath(filename: String = MODEL_FILENAME): String? {
        val modelFile = File(getModelsDir(), filename)
        return if (modelFile.exists()) modelFile.absolutePath else null
    }

    /**
     * Download model from URL to app directory
     */
    suspend fun downloadModel(
        url: String = MODEL_URL,
        filename: String = MODEL_FILENAME,
        callback: DownloadCallback
    ) = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Starting download: $url")
            
            val modelFile = File(getModelsDir(), filename)
            
            // If already exists, skip
            if (modelFile.exists() && modelFile.length() > 0) {
                Log.d(TAG, "Model already exists: ${modelFile.absolutePath}")
                withContext(Dispatchers.Main) {
                    callback.onComplete(modelFile.absolutePath)
                }
                return@withContext
            }
            
            // Create temp file for download
            val tempFile = File(getModelsDir(), "$filename.tmp")
            
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 30000
            connection.readTimeout = 60000
            connection.setRequestProperty("User-Agent", "MobileAssistant/1.0")
            
            val responseCode = connection.responseCode
            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw Exception("HTTP error: $responseCode")
            }
            
            val totalBytes = connection.contentLengthLong
            var downloadedBytes = 0L
            
            Log.d(TAG, "Downloading ${totalBytes / 1024 / 1024} MB")
            
            connection.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(8192)
                    var bytesRead: Int
                    var lastReportedProgress = 0
                    
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        downloadedBytes += bytesRead
                        
                        val progress = if (totalBytes > 0) {
                            ((downloadedBytes * 100) / totalBytes).toInt()
                        } else {
                            0
                        }
                        
                        // Report progress every 5%
                        if (progress >= lastReportedProgress + 5) {
                            lastReportedProgress = progress
                            withContext(Dispatchers.Main) {
                                callback.onProgress(downloadedBytes, totalBytes, progress)
                            }
                        }
                    }
                }
            }
            
            // Rename temp to final
            tempFile.renameTo(modelFile)
            
            Log.d(TAG, "Download complete: ${modelFile.absolutePath}")
            withContext(Dispatchers.Main) {
                callback.onComplete(modelFile.absolutePath)
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Download failed", e)
            withContext(Dispatchers.Main) {
                callback.onError("Download failed: ${e.message}")
            }
        }
    }

    /**
     * Delete downloaded model
     */
    fun deleteModel(filename: String = MODEL_FILENAME): Boolean {
        val modelFile = File(getModelsDir(), filename)
        return if (modelFile.exists()) {
            modelFile.delete()
        } else {
            true
        }
    }

    /**
     * Get size of downloaded model in MB
     */
    fun getModelSizeMB(filename: String = MODEL_FILENAME): Long {
        val modelFile = File(getModelsDir(), filename)
        return if (modelFile.exists()) {
            modelFile.length() / 1024 / 1024
        } else {
            0
        }
    }
}
