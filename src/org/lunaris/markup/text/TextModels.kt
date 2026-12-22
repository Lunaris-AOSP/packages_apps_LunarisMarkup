/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.markup.text

import android.content.Context
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.lunaris.markup.R

class TextModels(private val context: Context) {

    private class Part(val name: String, val bytes: Long, val sha256: String)

    private val folder = File(context.filesDir, "text")

    val detector = File(folder, DETECTOR.name)
    val recognizer = File(folder, RECOGNIZER.name)
    val characters = File(folder, CHARACTERS.name)

    val ready: Boolean
        get() = PARTS.all { it.isStored }

    private val Part.isStored: Boolean
        get() = File(folder, name).length() == bytes

    suspend fun download(onProgress: (Float) -> Unit) =
        withContext(Dispatchers.IO) {
            folder.mkdirs()
            folder.listFiles()?.filter { file -> PARTS.none { it.name == file.name } }
                ?.forEach { it.delete() }
            var done = 0L
            for (part in PARTS) {
                if (!part.isStored) {
                    fetch(part) { count ->
                        ensureActive()
                        onProgress((done + count) / TOTAL_BYTES.toFloat())
                    }
                }
                done += part.bytes
            }
        }

    private fun fetch(part: Part, onCount: (Long) -> Unit) {
        val source = context.getString(R.string.text_model_base_url).trimEnd('/')
        val temporary = File.createTempFile(part.name, null, folder)
        val connection = URL("$source/${part.name}").openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            val digest = MessageDigest.getInstance("SHA-256")
            var count = 0L
            connection.inputStream.use { input ->
                temporary.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        count += read
                        if (count > part.bytes) throw IOException("${part.name} is too large")
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                        onCount(count)
                    }
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            if (hash != part.sha256) throw IOException("${part.name} failed verification")
            if (!temporary.renameTo(File(folder, part.name))) throw IOException("Can't store model")
        } finally {
            connection.disconnect()
            temporary.delete()
        }
    }

    companion object {
        private const val TIMEOUT_MS = 20_000
        private const val BUFFER_BYTES = 64 * 1024

        private val DETECTOR =
            Part(
                "text_detection_ppocrv6_tiny.tflite",
                960_272L,
                "56dc5c1ed92af28fd778b498a077c550f1de516245371058192d5c34926f2218",
            )
        private val RECOGNIZER =
            Part(
                "text_recognition_ppocrv6_tiny.tflite",
                2_257_428L,
                "b9193aeb8aee1a5da035ac5f8271f64940c05edd3e4f7b506d98266a47423cf9",
            )
        private val CHARACTERS =
            Part(
                "text_recognition_ppocrv6_tiny.txt",
                27_156L,
                "c5cbe34ef40c29c4df07ed012bf96569cb69a2d2a01a07027e9f13cb832bd9cd",
            )
        private val PARTS = listOf(DETECTOR, RECOGNIZER, CHARACTERS)

        val TOTAL_BYTES = PARTS.sumOf { it.bytes }
    }
}
