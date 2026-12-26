package com.example.drawer

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.max

object StickyNoteHost {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var noteView: LinearLayout? = null
    private var windowManager: WindowManager? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var draft: String = ""

    fun showing(): Boolean = noteView != null

    fun show(context: Context) {
        val app = context.applicationContext
        val work = Runnable { showNow(app) }
        if (Looper.myLooper() == Looper.getMainLooper()) work.run() else mainHandler.post(work)
    }

    fun dismiss() {
        val work = Runnable { dismissNow() }
        if (Looper.myLooper() == Looper.getMainLooper()) work.run() else mainHandler.post(work)
    }

    private fun showNow(context: Context) {
        if (!Settings.canDrawOverlays(context)) {
            DrawerActions.toast(context, "Turn on overlay permission for sticky notes")
            return
        }
        if (noteView != null) return
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val editor = EditText(context).apply {
            hint = "Write a note"
            setText(draft)
            setTextColor(Color.parseColor("#FF1C1C1E"))
            setHintTextColor(Color.parseColor("#FF8E8E93"))
            textSize = 16f
            minLines = 4
            maxLines = 8
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            gravity = Gravity.TOP or Gravity.START
            background = null
            isLongClickable = false
            setPadding(0, dp(8), 0, 0)
        }
        val dismiss = TextView(context).apply {
            text = "Dismiss"
            textSize = 14f
            setTextColor(Color.parseColor("#FF1C1C1E"))
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener {
                draft = editor.text?.toString().orEmpty()
                dismissNow()
            }
        }
        val title = TextView(context).apply {
            text = "Sticky note"
            textSize = 14f
            setTextColor(Color.parseColor("#FF1C1C1E"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(title)
            addView(dismiss)
        }
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            addView(
                editor,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        val cardWidth = dp(308)
        val card = NoteCard(
            context,
            dismissTarget = dismiss,
            onDragStart = { hideKeyboard(context, editor) },
            onDragBy = { dx, dy -> moveBy(dx, dy) }
        ).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FFFFF3A0"))
                cornerRadius = dp(16).toFloat()
            }
            setPadding(dp(20), dp(14), dp(20), dp(16))
            addView(header)
            addView(
                body,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        val screen = screenSize(context, wm)
        val params = WindowManager.LayoutParams(
            cardWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = ((screen.x - cardWidth) / 2).coerceAtLeast(0)
            y = dp(96)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        val added = runCatching { wm.addView(card, params) }.isSuccess
        if (!added) {
            DrawerActions.toast(context, "Could not put the sticky note on screen")
            return
        }
        windowManager = wm
        noteView = card
        layoutParams = params
        editor.requestFocus()
    }

    private fun moveBy(dx: Int, dy: Int) {
        val view = noteView ?: return
        val params = layoutParams ?: return
        val wm = windowManager ?: return
        val screen = screenSize(view.context, wm)
        val width = if (view.width > 0) view.width else params.width
        val height = if (view.height > 0) view.height else view.measuredHeight
        params.x = (params.x + dx).coerceIn(0, max(0, screen.x - width))
        params.y = (params.y + dy).coerceIn(0, max(0, screen.y - height))
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun hideKeyboard(context: Context, editor: EditText) {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(editor.windowToken, 0)
    }

    private fun screenSize(context: Context, wm: WindowManager): Point {
        return if (Build.VERSION.SDK_INT >= 30) {
            val bounds = wm.currentWindowMetrics.bounds
            Point(bounds.width(), bounds.height())
        } else {
            val size = Point()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealSize(size)
            if (size.x > 0 && size.y > 0) size
            else Point(context.resources.displayMetrics.widthPixels, context.resources.displayMetrics.heightPixels)
        }
    }

    private fun dismissNow() {
        val view = noteView ?: return
        val editor = findEditor(view)
        if (editor != null) draft = editor.text?.toString().orEmpty()
        windowManager?.let { wm -> runCatching { wm.removeView(view) } }
        noteView = null
        windowManager = null
        layoutParams = null
    }

    private fun findEditor(view: View): EditText? {
        if (view is EditText) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                findEditor(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private class NoteCard(
        context: Context,
        private val dismissTarget: View,
        private val onDragStart: () -> Unit,
        private val onDragBy: (dx: Int, dy: Int) -> Unit
    ) : LinearLayout(context) {
        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()
        private var downRawX = 0f
        private var downRawY = 0f
        private var lastRawX = 0f
        private var lastRawY = 0f
        private var tracking = false
        private var dragging = false
        private var ignoreGesture = false
        private val startDrag = Runnable {
            if (!tracking || ignoreGesture || dragging) return@Runnable
            dragging = true
            parent?.requestDisallowInterceptTouchEvent(true)
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            cancelChildTouches()
            onDragStart()
        }

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    ignoreGesture = hitsDismiss(ev.rawX, ev.rawY)
                    tracking = !ignoreGesture
                    dragging = false
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    lastRawX = ev.rawX
                    lastRawY = ev.rawY
                    removeCallbacks(startDrag)
                    if (tracking) postDelayed(startDrag, longPressTimeout)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (dragging) {
                        val dx = (ev.rawX - lastRawX).toInt()
                        val dy = (ev.rawY - lastRawY).toInt()
                        lastRawX = ev.rawX
                        lastRawY = ev.rawY
                        if (dx != 0 || dy != 0) onDragBy(dx, dy)
                        return true
                    }
                    lastRawX = ev.rawX
                    lastRawY = ev.rawY
                    if (tracking && movedBeyondSlop(ev.rawX, ev.rawY)) {
                        tracking = false
                        removeCallbacks(startDrag)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    removeCallbacks(startDrag)
                    val wasDragging = dragging
                    tracking = false
                    dragging = false
                    ignoreGesture = false
                    if (wasDragging) return true
                }
            }
            if (dragging) return true
            return super.dispatchTouchEvent(ev)
        }

        override fun onDetachedFromWindow() {
            removeCallbacks(startDrag)
            super.onDetachedFromWindow()
        }

        private fun movedBeyondSlop(rawX: Float, rawY: Float): Boolean {
            return abs(rawX - downRawX) > touchSlop || abs(rawY - downRawY) > touchSlop
        }

        private fun hitsDismiss(rawX: Float, rawY: Float): Boolean {
            val loc = IntArray(2)
            dismissTarget.getLocationOnScreen(loc)
            return rawX >= loc[0] &&
                rawX < loc[0] + dismissTarget.width &&
                rawY >= loc[1] &&
                rawY < loc[1] + dismissTarget.height
        }

        private fun cancelChildTouches() {
            val now = SystemClock.uptimeMillis()
            val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
        }
    }
}
