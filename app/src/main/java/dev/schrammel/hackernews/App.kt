package dev.schrammel.hackernews

import android.app.Application
import android.content.Context
import android.os.Environment
import android.util.Log
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.text.SimpleDateFormat
import java.util.Date

class App : Application() {

    companion object {
        private const val TAG = "HackerNewsApp"
        private const val CRASH_LOG_FILE = "crash_log.txt"
        private const val CRASH_FALLBACK_FILE = "crash_fallback.log"
        private const val APP_START_MARKER = "APP_START"
        private val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.US)
        @Volatile
        var lastCrashOnPreviousRun: String? = null

        fun readCrashLog(context: Context): String? {
            val file = File(context.getFilesDir(), CRASH_LOG_FILE)
            return if (file.exists()) file.readText() else null
        }
    }

    override fun onCreate() {
        super.onCreate()
        lastCrashOnPreviousRun = readPreviousCrash()
        writeAppStartMarker()
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, exc ->
            try {
                logUncaughtException(exc)
            } finally {
                previousHandler?.uncaughtException(thread, exc)
            }
        }
    }

    private fun readPreviousCrash(): String? {
        val logFile = getCrashLogFile()
        if (!logFile.exists()) return null
        val content = logFile.readText()
        val lastStart = content.lastIndexOf(APP_START_MARKER)
        val lastCrash = content.lastIndexOf("[UNCAUGHT_EXCEPTION]")
        if (lastCrash > lastStart) {
            val crashLineStart = content.lastIndexOf('\n', lastCrash - 1) + 1
            val crashLineEnd = content.indexOf('\n', crashLineStart)
            val end = if (crashLineEnd >= 0) crashLineEnd else content.length
            return content.substring(crashLineStart, end).trim()
        }
        return null
    }

    private fun getCrashLogFile(): File {
        return File(getFilesDir(), CRASH_LOG_FILE)
    }

    private fun getCrashFallbackFile(): File {
        return File(getFilesDir(), CRASH_FALLBACK_FILE)
    }

    private fun writeAppStartMarker() {
        try {
            val writer = FileWriter(getCrashLogFile(), true)
            try {
                writer.append("\n$APP_START_MARKER - ${formatter.format(Date())}\n")
            } finally {
                writer.close()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write APP_START marker into crash log", e)
        }
    }

    fun logUncaughtException(exc: Throwable) {
        val timestamp = formatter.format(Date())
        val stackTrace = exc.stackTraceToString()
        val text = buildString {
            append("\n[$timestamp] [UNCAUGHT_EXCEPTION] ")
            append(exc::class.simpleName).append(":\n")
            append(exc).append("\n")
            append(stackTrace).append("\n")
        }
        try {
            appendToFile(getCrashLogFile(), text)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write to crash log file", e)
            try {
                appendToFile(getCrashFallbackFile(), text)
            } catch (e2: Exception) {
                Log.e(TAG, "Failed to write to crash fallback file", e2)
            }
        }
    }

    private fun appendToFile(file: File, text: String) {
        val writer = FileWriter(file, true)
        try {
            writer.append(text)
        } finally {
            writer.close()
        }
    }
}