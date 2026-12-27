package com.example.localpilot

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object ModelDownloader {
    fun modelFile(context: Context) = File(context.filesDir, "gemma-4-E2B-it.litertlm")

    suspend fun ensureModel(context: Context): String = withContext(Dispatchers.IO) {
        val target = modelFile(context)
        if (!target.exists() || target.length() == 0L) {
            context.assets.open("gemma-4-E2B-it.litertlm").use { input ->
                target.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        }
        target.absolutePath
    }
}