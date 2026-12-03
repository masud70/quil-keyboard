package com.masud.keyboard.ime

import android.os.SystemClock
import android.util.Log
import com.masud.keyboard.BuildConfig

/**
 * Timings for the Phase 1 performance baseline (NFR-01 to NFR-03), logged in debug and profile
 * builds only. Read them with `adb logcat -s KeyboardPerf`. Main thread only, except [log].
 */
object PerfLog {
    private const val TAG = "KeyboardPerf"

    enum class Metric(val label: String) {
        /** NFR-01: touch down until the keyboard has drawn the pressed key. */
        KEY_DOWN_TO_DRAW("keyDownToDraw"),

        /** NFR-03: keyboard asked to show until it has drawn. */
        START_INPUT_TO_DRAW("startInputToDraw"),

        /**
         * NFR-03 cold start: the keyboard view being created (first show after the process
         * starts, or after a configuration change) until its first draw. Includes building the
         * view and loading the layout. The service itself is created when the keyboard is
         * selected, possibly long before it is shown, so that moment is not a useful start.
         */
        CREATE_INPUT_VIEW_TO_DRAW("createInputViewToDraw"),
    }

    private val startedAt = LongArray(Metric.entries.size)

    /**
     * Logs a duration measured elsewhere, from any thread: `keyToSuggestions` (NFR-02, a letter
     * typed until its suggestions are in the strip) and `loadSuggestions` (reading a language's
     * suggestion data).
     */
    fun log(label: String, sinceUptimeMillis: Long) {
        if (BuildConfig.PERF_LOGGING) Log.i(TAG, "$label=${SystemClock.uptimeMillis() - sinceUptimeMillis}ms")
    }

    fun begin(metric: Metric, atUptimeMillis: Long = SystemClock.uptimeMillis()) {
        if (BuildConfig.PERF_LOGGING) startedAt[metric.ordinal] = atUptimeMillis
    }

    /** Called after each draw: logs and clears every metric that was waiting for it. */
    fun onDrawn() {
        if (!BuildConfig.PERF_LOGGING) return
        val now = SystemClock.uptimeMillis()
        for (metric in Metric.entries) {
            val start = startedAt[metric.ordinal]
            if (start != 0L) {
                Log.i(TAG, "${metric.label}=${now - start}ms")
                startedAt[metric.ordinal] = 0L
            }
        }
    }
}
