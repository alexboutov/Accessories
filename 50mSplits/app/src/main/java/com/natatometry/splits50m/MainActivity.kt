package com.natatometry.splits50m

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * The helper's screen. Top: file name, NEW SET. Middle: one large tap area with the
 * logo faintly behind its text. Bottom: UNDO and MISSED, with a free strip under them
 * for dragging the window's corner.
 * The window may be resized (pop-up view, split screen); texts and buttons scale with it.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var status: TextView
    private lateinit var newSet: Button
    private lateinit var area: FrameLayout
    private lateinit var big: TextView
    private lateinit var info: TextView
    private lateinit var small: List<Button>

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (session == null) session = SplitSession(applicationContext)

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            insets
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        status = TextView(this)
        newSet = Button(this).apply { text = "NEW SET\n(hold)" }
        top.addView(status, LinearLayout.LayoutParams(0, WRAP, 1f))
        top.addView(newSet, LinearLayout.LayoutParams(dp(96), dp(56)))
        root.addView(top, LinearLayout.LayoutParams(MATCH, WRAP))

        // The tap area: its colour, the logo over the whole of it, the text on top.
        area = FrameLayout(this)
        val mark = ImageView(this).apply {
            setImageResource(R.drawable.alex_aquatics_logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            alpha = LOGO_ALPHA
        }
        big = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        area.addView(mark, FrameLayout.LayoutParams(MATCH, MATCH))
        area.addView(big, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(area, LinearLayout.LayoutParams(MATCH, 0, 1f))

        info = TextView(this)
        root.addView(info, LinearLayout.LayoutParams(MATCH, WRAP))

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val undo = Button(this).apply { text = "UNDO" }
        val missed = Button(this).apply { text = "MISSED" }
        small = listOf(undo, missed)
        for (b in small) row.addView(b, LinearLayout.LayoutParams(0, dp(84), 1f))
        for (b in small + newSet) {
            b.minHeight = 0
            b.minimumHeight = 0
            b.setPadding(0, 0, 0, 0)
        }
        // Free strip under the buttons: room to drag the window's bottom corners.
        root.addView(row, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(20) })
        setContentView(root)

        // Sizes follow the window: set again whenever the window or the tap area changes size.
        root.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) root.post { scaleSmall(b - t) }
        }
        big.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) big.post { scaleBig(r - l, b - t) }
        }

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
        scaleSmall(resources.displayMetrics.heightPixels)
        refresh()
    }

    /** Top row, info line and the buttons: full size at 600 dp of window height. */
    private fun scaleSmall(heightPx: Int) {
        val k = (heightPx / (600f * resources.displayMetrics.density)).coerceIn(0.45f, 1f)
        val pad = (dp(8) * k).toInt()
        status.textSize = 16f * k
        status.setPadding(dp(12), pad, pad, pad)
        newSet.textSize = 12f * k
        newSet.layoutParams.width = (dp(96) * k).toInt()
        newSet.layoutParams.height = (dp(56) * k).toInt()
        newSet.requestLayout()
        info.textSize = 20f * k
        info.setPadding(dp(12), pad, dp(12), pad)
        for (b in small) {
            b.textSize = 14f * k
            b.layoutParams.height = (dp(84) * k).toInt()
            b.requestLayout()
        }
    }

    /** Two lines of up to seven characters have to fit the tap area. */
    private fun scaleBig(widthPx: Int, heightPx: Int) {
        val maxPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, 56f, resources.displayMetrics)
        val px = minOf(widthPx / 5f, heightPx / 3f, maxPx)
        big.setTextSize(TypedValue.COMPLEX_UNIT_PX, px)
    }

    private fun refresh() {
        val s = session!!
        status.text = "${s.file.name}\nentries: ${s.count}"
        big.text = "LAP ${s.nextLap}\n${s.nextLabel()}"
        area.setBackgroundColor(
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

        /** Opacity of the logo behind the tap area's text: 0.05f is 5 %. */
        private const val LOGO_ALPHA = 0.25f

        /** Kept outside the activity, so the set survives the screen being rebuilt. */
        private var session: SplitSession? = null
    }
}