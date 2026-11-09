package com.example.fursatrestaurants.data.repo

import android.content.Context
import android.net.Uri
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class ImageStore(private val context: Context) {
    suspend fun store(uri: Uri): String = withContext(Dispatchers.IO) {
        if (FirebaseGate.ready) {
            val uploaded = runCatching { upload(uri) }.getOrNull()
            if (uploaded != null) return@withContext uploaded
        }
        copyLocal(uri)
    }

    private suspend fun upload(uri: Uri): String {
        val ref = FirebaseStorage.getInstance().reference.child("food/${UUID.randomUUID()}.jpg")
        ref.putFile(uri).remote(UPLOAD_TIMEOUT_MS)
        return ref.downloadUrl.remote().toString()
    }

    private fun copyLocal(uri: Uri): String {
        val dir = File(context.filesDir, "food").apply { mkdirs() }
        val file = File(dir, "${UUID.randomUUID()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        } ?: error("Could not read that image")
        return file.absolutePath
    }

    private companion object {
        const val UPLOAD_TIMEOUT_MS = 60_000L
    }
}
