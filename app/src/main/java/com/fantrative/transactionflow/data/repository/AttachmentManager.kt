package com.fantrative.transactionflow.data.repository

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manajemen lampiran (foto struk): berkas disalin ke penyimpanan internal
 * aplikasi (files/attachments) dan transaksi hanya menyimpan NAMA FILE.
 * Catatan: berkas lampiran bersifat lokal per perangkat; berkas backup
 * data (JSON terenkripsi) tidak menyertakan foto.
 */
@Singleton
class AttachmentManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    fun attachmentsDir(): File = File(context.filesDir, "attachments").apply { mkdirs() }

    /** Salin berkas dari Uri (photo picker / kamera) ke penyimpanan internal. */
    suspend fun import(uri: Uri): String = withContext(Dispatchers.IO) {
        val ext = when (
            context.contentResolver.getType(uri)?.substringAfterLast('/')
        ) {
            "png" -> "png"
            "webp" -> "webp"
            else -> "jpg"
        }
        val fileName = "att-${UUID.randomUUID()}.$ext"
        val target = File(attachmentsDir(), fileName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: error("Tidak dapat membaca berkas yang dipilih.")
        fileName
    }

    fun resolve(fileName: String): File? {
        if (fileName.isBlank()) return null
        val f = File(attachmentsDir(), fileName)
        return if (f.exists()) f else null
    }

    fun resolveUri(fileName: String): Uri? =
        resolve(fileName)?.let {
            androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                it,
            )
        }

    fun delete(fileName: String) {
        resolve(fileName)?.delete()
    }

    fun totalSizeBytes(): Long =
        attachmentsDir().listFiles()?.sumOf { it.length() } ?: 0L
}
