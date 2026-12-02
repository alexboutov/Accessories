package com.natatometry.splits50m

import android.content.Context
import android.os.Build
import android.os.SystemClock
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One set: the order of the taps (START, 10, 20, 30, 40, FINISH per lap)
 * and the CSV file they are written to. The file is rewritten after every
 * change, so it is complete on the phone at any moment.
 */
class SplitSession(context: Context) {

    data class Tap(val lap: Int, val markM: Int, val elapsedNs: Long, val missed: Boolean)

    private val taps = ArrayList<Tap>()

    // Wall clock read once; every tap is placed from it by the monotonic clock.
    private val anchorWallMs = System.currentTimeMillis()
    private val anchorElapsedNs = SystemClock.elapsedRealtimeNanos()

    val file: File

    init {
        val dir = File(context.getExternalFilesDir(null), "splits")
        dir.mkdirs()
        val name = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date(anchorWallMs))
        file = File(dir, "splits_$name.csv")
        write()
    }

    val count: Int get() = taps.size
    val nextLap: Int get() = taps.size / MARKS.size + 1
    val nextMark: Int get() = MARKS[taps.size % MARKS.size]

    fun nextLabel(): String = label(nextMark)

    /** A tap of the big button; elapsedNs is taken at the finger's touch. */
    fun tap(elapsedNs: Long) {
        taps.add(Tap(nextLap, nextMark, elapsedNs, false))
        write()
    }

    /** The expected mark was not caught: recorded as missed, the order moves on. */
    fun missed() {
        taps.add(Tap(nextLap, nextMark, 0L, true))
        write()
    }

    /** Removes the last entry. False when there is nothing to remove. */
    fun undo(): Boolean {
        if (taps.isEmpty()) return false
        taps.removeAt(taps.size - 1)
        write()
        return true
    }

    /** One line about the last entry, for the screen. */
    fun lastInfo(): String {
        val x = taps.lastOrNull() ?: return "no taps yet"
        val head = "lap ${x.lap}, ${label(x.markM)}"
        if (x.missed) return "$head: missed"
        val inLap = taps.filter { it.lap == x.lap && !it.missed }
        val prev = inLap.getOrNull(inLap.size - 2)
        val sb = StringBuilder(head)
        if (prev != null) {
            sb.append(String.format(Locale.US, ": %.2f s from %s",
                (x.elapsedNs - prev.elapsedNs) / 1e9, label(prev.markM)))
        }
        val start = inLap.firstOrNull { it.markM == 0 }
        if (x.markM == 50 && start != null) {
            sb.append(String.format(Locale.US, "; lap %.2f s", (x.elapsedNs - start.elapsedNs) / 1e9))
        }
        return sb.toString()
    }

    private fun label(markM: Int): String = when (markM) {
        0 -> "START"
        50 -> "FINISH"
        else -> "$markM m"
    }

    private fun write() {
        val sb = StringBuilder()
        val head = SimpleDateFormat("yyyy-MM-dd  HH:mm:ss", Locale.US).format(Date(anchorWallMs))
        sb.append(head).append(",50mSplits,").append(Build.MODEL).append('\n')
        sb.append("lap,mark_m,epochMs,t,note\n")
        val first = taps.firstOrNull { !it.missed }?.elapsedNs ?: 0L
        for (x in taps) {
            if (x.missed) {
                sb.append("${x.lap},${x.markM},,,missed\n")
            } else {
                val epochMs = anchorWallMs - EPOCH_2020_MS +
                    (x.elapsedNs - anchorElapsedNs) / 1_000_000L
                val t = (x.elapsedNs - first) / 1e9
                sb.append(String.format(Locale.US, "%d,%d,%d,%.3f,ok\n", x.lap, x.markM, epochMs, t))
            }
        }
        file.writeText(sb.toString())
    }

    companion object {
        val MARKS = intArrayOf(0, 10, 20, 30, 40, 50)

        /** 2020-01-01 00:00:00 UTC in ms since 1970. */
        const val EPOCH_2020_MS = 1_577_836_800_000L
    }
}
