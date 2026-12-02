package com.natatometry.splits50m

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/** The helper's screen: one large tap area, and UNDO, MISSED, NEW SET below it. */
class MainActivity : AppCompatActivity() {

    private lateinit var status: TextView
    private lateinit var big: TextView
    private lateinit var info: TextView

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        if (session == null) session = SplitSession(applicationContext)

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            insets
        }

        status = TextView(this).apply { textSize = 16f; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        root.addView(status, LinearLayout.LayoutParams(MATCH, WRAP))

        big = TextView(this).apply {
            textSize = 56f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        root.addView(big, LinearLayout.LayoutParams(MATCH, 0, 1f))

        info = TextView(this).apply { textSize = 20f; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        root.addView(info, LinearLayout.LayoutParams(MATCH, WRAP))

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val undo = Button(this).apply { text = "UNDO" }
        val missed = Button(this).apply { text = "MISSED" }
        val newSet = Button(this).apply { text = "NEW SET\n(hold)" }
        for (b in listOf(undo, missed, newSet)) {
            row.addView(b, LinearLayout.LayoutParams(0, dp(84), 1f))
        }
        root.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
        setContentView(root)

        // The time is the moment the finger touched the screen, not the moment of handling.
        big.setOnTouchListener { v, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                val lateMs = SystemClock.uptimeMillis() - e.eventTime
                val touchNs = SystemClock.elapsedRealtimeNanos() - lateMs * 1_000_000L
                session!!.tap(touchNs)
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                refresh()
            }
            true
        }
        undo.setOnClickListener {
            if (!session!!.undo()) toast("Nothing to undo")
            refresh()
        }
        missed.setOnClickListener {
            session!!.missed()
            refresh()
        }
        newSet.setOnClickListener { toast("Hold to start a new set") }
        newSet.setOnLongClickListener {
            session = SplitSession(applicationContext)
            toast("New set: ${session!!.file.name}")
            refresh()
            true
        }
        refresh()
    }

    private fun refresh() {
        val s = session!!
        status.text = "${s.file.name}\nentries: ${s.count}"
        big.text = "LAP ${s.nextLap}\n${s.nextLabel()}"
        big.setBackgroundColor(
            when (s.nextMark) {
                0 -> Color.rgb(0, 120, 60)      // START
                50 -> Color.rgb(170, 30, 30)    // FINISH
                else -> Color.rgb(20, 70, 150)  // 10, 20, 30, 40 m
            }
        )
        info.text = s.lastInfo()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT

        /** Kept outside the activity, so the set survives the screen being rebuilt. */
        private var session: SplitSession? = null
    }
}