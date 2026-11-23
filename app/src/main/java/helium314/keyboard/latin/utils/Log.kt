package helium314.keyboard.latin.utils

import android.os.Build
import java.time.LocalDateTime
import java.util.Date

/**
 * Frost Keyboard: rule 3 (nothing typed is ever logged). d, i and v do nothing, and R8 removes their call sites together with the strings they
 * build (see proguard-rules.pro). Only warnings, errors and wtf are kept, and they must never carry typed text. frost/scripts/gate.sh types a
 * sentinel word on the emulator and fails when it shows up in logcat.
 *
 * Logger that does the android logging, but also allows reading the log in the app.
 */
object Log {
    @JvmStatic
    fun wtf(tag: String?, message: String) {
        log(LogLine('F', tag, message))
        android.util.Log.wtf(tag, message)
    }

    @JvmStatic
    fun e(tag: String?, message: String, e: Throwable?) {
        log(LogLine('E', tag, "$message\n${e?.stackTraceToString()}"))
        android.util.Log.e(tag, message, e)
    }

    @JvmStatic
    fun e(tag: String?, message: String) {
        log(LogLine('E', tag, message))
        android.util.Log.e(tag, message)
    }

    @JvmStatic
    fun w(tag: String?, message: String, e: Throwable?) {
        log(LogLine('W', tag, "$message\n${e?.stackTraceToString()}"))
        android.util.Log.w(tag, message, e)
    }

    @JvmStatic
    fun w(tag: String?, message: String) {
        log(LogLine('W', tag, message))
        android.util.Log.w(tag, message)
    }

    @Suppress("UNUSED_PARAMETER")
    @JvmStatic
    fun i(tag: String?, message: String, e: Throwable?) {
        // dropped on purpose
    }

    @Suppress("UNUSED_PARAMETER")
    @JvmStatic
    fun i(tag: String?, message: String) {
        // dropped on purpose
    }

    @Suppress("UNUSED_PARAMETER")
    @JvmStatic
    fun d(tag: String?, message: String, e: Throwable?) {
        // dropped on purpose
    }

    @Suppress("UNUSED_PARAMETER")
    @JvmStatic
    fun d(tag: String?, message: String) {
        // dropped on purpose
    }

    @Suppress("UNUSED_PARAMETER")
    @JvmStatic
    fun v(tag: String?, message: String) {
        // dropped on purpose
    }

    private fun log(line: LogLine) {
        synchronized(logLines) {
            if (logLines.size > 12000) // clear oldest entries if list gets too long
                logLines.subList(0, 2000).clear()
            logLines.add(line)
        }
    }

    private val logLines: MutableList<LogLine> = ArrayList(2000)

    /** returns a copy of [logLines] */
    fun getLog(maxLines: Int = logLines.size) = synchronized(logLines) { logLines.takeLast(maxLines) }
}

data class LogLine(val level: Char, val tag: String?, val message: String) {

    // time can be Date or LocalDateTime, doesn't matter because but it's used for toString only
    private val time = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        LocalDateTime.now()
    } else {
        Date(System.currentTimeMillis())
    }

    override fun toString(): String = // should look like a normal android log line, at least for api26+
        "${time.toString().replace('T', ' ')} $level $tag: $message"
}
