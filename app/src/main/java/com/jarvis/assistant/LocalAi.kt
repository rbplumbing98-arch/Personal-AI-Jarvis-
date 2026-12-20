package com.jarvis.assistant

import android.app.DownloadManager
import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.net.Uri
import dev.ffmpegkit.llama.Llama
import dev.ffmpegkit.llama.LlamaConfig
import dev.ffmpegkit.llama.LlamaModel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/** Private on-device GGUF model storage and llama.cpp inference. */
object LocalAi {
    const val MODEL_FILE_NAME = "qwen2.5-3b-instruct-q4_k_m.gguf"
    const val MODEL_SIZE_LABEL = "approximately 1.93 GB"
    private const val MODEL_URL = "https://huggingface.co/Qwen/Qwen2.5-3B-Instruct-GGUF/resolve/main/qwen2.5-3b-instruct-q4_k_m.gguf?download=true"
    private val mutex = Mutex()
    private var loadedModel: LlamaModel? = null
    @Volatile private var lastModelLoadMs: Long = 0L
    @Volatile private var lastInferenceMs: Long = 0L

    fun performanceSnapshot(): Pair<Long, Long> = lastModelLoadMs to lastInferenceMs

    private const val PREFS = "jarvis_local_model"
    private const val KEY_DOWNLOAD_ID = "download_id"

    private fun clearDownloadId(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_DOWNLOAD_ID).apply()
    }

    fun isLoaded(): Boolean = loadedModel != null

    /** True while a model download we started is still running or failed, so a half-written file is never trusted. */
    private fun downloadIncomplete(context: Context): Boolean {
        val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_DOWNLOAD_ID, -1L)
        if (id < 0) return false
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        return try {
            dm.query(DownloadManager.Query().setFilterById(id)).use { c ->
                if (!c.moveToFirst()) false
                else c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) != DownloadManager.STATUS_SUCCESSFUL
            }
        } catch (_: Exception) { false }
    }

    fun modelFile(context: Context): File {
        val dir = context.getExternalFilesDir("models") ?: File(context.filesDir, "models")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, MODEL_FILE_NAME)
    }

    fun modelStatus(context: Context): String {
        val file = modelFile(context)
        if (!file.isFile) return "FILE MISSING"
        val size = file.length()
        if (downloadIncomplete(context)) return "DOWNLOAD INCOMPLETE • ${size / 1_000_000} MB"
        if (size < 1_500_000_000L) return "FILE TOO SMALL • ${size / 1_000_000} MB"
        val valid = try {
            val magic = ByteArray(4)
            file.inputStream().use { it.read(magic) == 4 && String(magic, Charsets.US_ASCII) == "GGUF" }
        } catch (_: Exception) { false }
        return if (valid) "GGUF VERIFIED • ${size / 1_000_000} MB" else "INVALID GGUF HEADER"
    }

    fun hasModel(context: Context): Boolean = modelStatus(context).startsWith("GGUF VERIFIED")

    fun startDownload(context: Context): Long {
        val request = DownloadManager.Request(Uri.parse(MODEL_URL))
            .setTitle("J.A.R.V.I.S. offline brain")
            .setDescription("Downloading Qwen2.5 3B Q4_K_M GGUF model ($MODEL_SIZE_LABEL)")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalFilesDir(context, "models", MODEL_FILE_NAME)
        val id = (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_DOWNLOAD_ID, id).apply()
        return id
    }

    fun importModel(context: Context, source: Uri) {
        val target = modelFile(context)
        val partial = File(target.parentFile, MODEL_FILE_NAME + ".part")
        try {
            context.contentResolver.openInputStream(source)?.use { input ->
                partial.outputStream().use { output -> input.copyTo(output, 1024 * 1024) }
            } ?: throw IllegalStateException("Could not open the selected model file.")
            val valid = partial.inputStream().use {
                val magic = ByteArray(4)
                it.read(magic) == 4 && String(magic, Charsets.US_ASCII) == "GGUF"
            }
            if (!valid || partial.length() < 1_500_000_000L) {
                throw IllegalArgumentException("This is not a complete GGUF language model.")
            }
            // Preserve a working model until the replacement has been moved into place.
            val backup = File(target.parentFile, MODEL_FILE_NAME + ".backup")
            if (backup.exists()) backup.delete()
            val hadTarget = target.exists()
            if (hadTarget && !target.renameTo(backup)) {
                throw IllegalStateException("Could not protect the existing model before replacement.")
            }
            if (!partial.renameTo(target)) {
                if (hadTarget) backup.renameTo(target)
                throw IllegalStateException("Could not save the imported model. The previous model was preserved.")
            }
            backup.delete()
            clearDownloadId(context)
        } catch (e: Exception) {
            partial.delete()
            throw e
        }
    }

    suspend fun answer(context: Context, prompt: String, systemPrompt: String): String = mutex.withLock {
        val file = modelFile(context)
        if (!hasModel(context)) throw IllegalStateException("No offline model is installed. Open MODELS to download or import one.")
        val model = loadedModel ?: run {
            val loadStarted = SystemClock.elapsedRealtime()
            Log.i("JarvisPerf", "event=model_load_start file_bytes=${file.length()}")
            Llama.loadModel(
                modelPath = file.absolutePath,
                config = LlamaConfig(
                    // Keep the memory-conscious context until device benchmarks justify changing it.
                    contextSize = 1280,
                    threads = minOf(4, Runtime.getRuntime().availableProcessors().coerceAtLeast(2)),
                    gpuLayers = 0
                )
            ).also {
                loadedModel = it
                lastModelLoadMs = SystemClock.elapsedRealtime() - loadStarted
                Log.i("JarvisPerf", "event=model_load_complete elapsed_ms=$lastModelLoadMs")
            }
        }
        val inferenceStarted = SystemClock.elapsedRealtime()
        val answer = Llama.complete(model, prompt, systemPrompt = systemPrompt, maxTokens = 96)
            .text.trim().ifBlank { "The offline model returned an empty answer." }
        lastInferenceMs = SystemClock.elapsedRealtime() - inferenceStarted
        Log.i("JarvisPerf", "event=inference_complete elapsed_ms=$lastInferenceMs")
        answer
    }

    /** Release native memory after a failed inference so the next request can reload cleanly. */
    suspend fun releaseAfterFailure() = mutex.withLock {
        loadedModel?.let { model ->
            try { Llama.releaseModel(model) } catch (e: Exception) {
                Log.w("JarvisPerf", "event=model_release_failure type=${e.javaClass.simpleName}")
            }
        }
        loadedModel = null
    }

    suspend fun removeModel(context: Context) = mutex.withLock {
        loadedModel?.let { Llama.releaseModel(it) }
        loadedModel = null
        modelFile(context).delete()
        clearDownloadId(context)
    }
}
