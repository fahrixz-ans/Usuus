package com.fantrative.transactionflow.core

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Perekam jejak crash ke berkas lokal (files/crash_logs) untuk memudahkan
 * diagnosis "aplikasi terus berhenti". Ini TIDAK menyembunyikan crash:
 * penangan bawaan sistem tetap dipanggil sehingga proses tetap berhenti
 * dan log tetap muncul di Logcat.
 */
object CrashReporter {

    private const val DIR_NAME = "crash_logs"
    private const val MAX_FILES = 10

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { writeCrashLog(appContext, thread, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun writeCrashLog(context: Context, thread: Thread, throwable: Throwable) {
        val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val file = File(dir, "crash-$stamp.txt")
        file.writeText(
            buildString {
                appendLine("time: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())}")
                appendLine("thread: ${thread.name}")
                appendLine("exception: ${throwable.javaClass.name}: ${throwable.message}")
                appendLine()
                appendLine(throwable.stackTraceToString())
                appendLine()
                appendLine("device: Android ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})")
                appendLine("app: ${context.packageName}")
            },
        )
        // Pertahankan hanya 10 berkas terbaru agar tidak memenuhi penyimpanan.
        dir.listFiles()
            ?.sortedByDescending { it.name }
            ?.drop(MAX_FILES)
            ?.forEach { it.delete() }
    }

    /** Daftar berkas crash tersimpan (untuk dibagikan saat diagnosis). */
    fun crashFiles(context: Context): List<File> =
        File(context.filesDir, DIR_NAME).listFiles()?.sortedByDescending { it.name }.orEmpty()
}
