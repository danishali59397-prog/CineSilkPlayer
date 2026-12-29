package com.example.crash

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import com.example.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

/**
 * Installs a global uncaught exception handler that captures the exact stack trace
 * into app-private storage and launches [CrashActivity] in a separate `:crash` process
 * so users always see diagnostics instead of a silent "keeps stopping" dialog.
 */
object CrashReporter {

    private const val CRASH_FILE_NAME = "last_crash.txt"
    private const val PREF_NAME = "cinesilk_crash_guard"
    private const val KEY_LAST_CRASH_MS = "last_crash_ms"
    private const val CRASH_LOOP_WINDOW_MS = 2_500L

    const val EXTRA_CRASH_REPORT = "extra_crash_report"
    const val EXTRA_CRASH_TITLE = "extra_crash_title"

    private val handlingCrash = AtomicBoolean(false)

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (!handlingCrash.compareAndSet(false, true)) {
                previousHandler?.uncaughtException(thread, throwable)
                return@setDefaultUncaughtExceptionHandler
            }

            try {
                val report = formatReport(thread, throwable)
                saveReport(appContext, report)

                val now = System.currentTimeMillis()
                val prefs = appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                val lastCrashMs = prefs.getLong(KEY_LAST_CRASH_MS, 0L)
                prefs.edit().putLong(KEY_LAST_CRASH_MS, now).commit()

                // Avoid infinite crash-launch loop if CrashActivity itself crashes immediately
                if (now - lastCrashMs > CRASH_LOOP_WINDOW_MS) {
                    val title = throwable.javaClass.simpleName.ifBlank { "Fatal Error" } +
                        (throwable.message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")
                    val intent = Intent(appContext, CrashActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TASK or
                                Intent.FLAG_ACTIVITY_NO_ANIMATION
                        )
                        putExtra(EXTRA_CRASH_TITLE, title.take(240))
                        putExtra(EXTRA_CRASH_REPORT, report.take(24_000))
                    }
                    appContext.startActivity(intent)
                } else {
                    previousHandler?.uncaughtException(thread, throwable)
                    return@setDefaultUncaughtExceptionHandler
                }
            } catch (_: Throwable) {
                try {
                    previousHandler?.uncaughtException(thread, throwable)
                } catch (_: Throwable) {
                }
                return@setDefaultUncaughtExceptionHandler
            }

            try {
                Process.killProcess(Process.myPid())
            } catch (_: Throwable) {
            }
            exitProcess(10)
        }
    }

    fun formatReport(thread: Thread, throwable: Throwable): String {
        val sw = StringWriter()
        val pw = PrintWriter(sw)
        throwable.printStackTrace(pw)
        pw.flush()

        val timestamp = try {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date())
        } catch (_: Throwable) {
            System.currentTimeMillis().toString()
        }

        return buildString {
            appendLine("CineSilk Player Crash Report")
            appendLine("Time: $timestamp")
            appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Thread: ${thread.name}")
            appendLine("Exception: ${throwable.javaClass.name}: ${throwable.message ?: "(no message)"}")
            appendLine()
            appendLine(sw.toString())
        }
    }

    fun crashFile(context: Context): File = File(context.filesDir, CRASH_FILE_NAME)

    private fun saveReport(context: Context, report: String) {
        try {
            crashFile(context).writeText(report, Charsets.UTF_8)
        } catch (_: Throwable) {
        }
    }

    fun readLastReport(context: Context): String {
        return try {
            val file = crashFile(context)
            if (file.exists()) file.readText(Charsets.UTF_8) else ""
        } catch (_: Throwable) {
            ""
        }
    }
}
