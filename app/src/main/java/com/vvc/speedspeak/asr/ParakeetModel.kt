package com.vvc.speedspeak.asr

import android.content.Context
import android.content.res.AssetManager
import android.net.Uri
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

internal class ParakeetModel(private val context: Context) {
    private val directory = File(context.noBackupFilesDir, "asr")
    val file get() = File(directory, FILE_NAME)
    val installed get() = file.isFile && file.length() == SIZE

    suspend fun install(uri: Uri) = install {
        context.contentResolver.openInputStream(uri) ?: throw IOException()
    }

    suspend fun installBundled() = install {
        context.assets.open(FILE_NAME, AssetManager.ACCESS_STREAMING)
    }

    private suspend fun install(openModel: () -> InputStream) = installLock.withLock {
        if (installed) return@withLock
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException()
        val staging = File(directory, "pending-model")
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            var total = 0L
            openModel().use { source ->
                staging.outputStream().use { output ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = source.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > SIZE) throw InvalidModel()
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                    }
                    output.fd.sync()
                }
            }
            if (total != SIZE || !digest.digest().contentEquals(expectedDigest)) throw InvalidModel()
            if (!staging.renameTo(file)) throw IOException()
        } finally {
            staging.delete()
        }
    }

    class InvalidModel : IOException()

    companion object {
        const val FILE_NAME = "parakeet_tdt_0.6b_v3_5s_i8_stateful.litertlm"
        const val SIZE = 614_588_752L
        const val SHA256 = "66c5a74cf6c2c1d2b990901f6cece5bb53e3214dbceafa0989900a6f0eeb3504"
        private val expectedDigest = SHA256.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        private val installLock = Mutex()
    }
}
