package com.example.drawer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object StickyNoteHost {
    private const val DEFAULT_WIDTH_DP = 308
    private const val DEFAULT_HEIGHT_DP = 236
    private const val MIN_WIDTH_DP = 200
    private const val MIN_HEIGHT_DP = 148
    private const val HANDLE_DP = 32

    private val mainHandler = Handler(Looper.getMainLooper())
    private var noteView: NoteCard? = null
    private var windowManager: WindowManager? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var draft: String = ""
    private var lastWidth = 0
    private var lastHeight = 0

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
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
            addView(dismiss)
        }
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            addView(
                editor,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.MATCH_PARENT
                )
            )
        }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(16))
            addView(header)
            addView(
                body,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            )
        }
        val handle = ResizeHandle(context)
        val screen = screenSize(context, wm)
        val minWidth = min(dp(MIN_WIDTH_DP), screen.x)
        val minHeight = min(dp(MIN_HEIGHT_DP), screen.y)
        val cardWidth = fittedSize(lastWidth, dp(DEFAULT_WIDTH_DP), minWidth, screen.x)
        val cardHeight = fittedSize(lastHeight, dp(DEFAULT_HEIGHT_DP), minHeight, screen.y)
        val card = NoteCard(
            context,
            dismissTarget = dismiss,
            resizeTarget = handle,
            onDragStart = { hideKeyboard(context, editor) },
            onDragBy = { dx, dy -> moveBy(dx, dy) },
            onResizeStart = { hideKeyboard(context, editor) },
            onResizeTo = { width, height -> resizeTo(width, height) }
        ).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FFFFF3A0"))
                cornerRadius = dp(16).toFloat()
            }
            addView(
                content,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            addView(
                handle,
                FrameLayout.LayoutParams(dp(HANDLE_DP), dp(HANDLE_DP), Gravity.BOTTOM or Gravity.END)
            )
        }
        val params = WindowManager.LayoutParams(
            cardWidth,
            cardHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = ((screen.x - cardWidth) / 2).coerceAtLeast(0)
            y = dp(96).coerceAtMost(max(0, screen.y - cardHeight))
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        clampToScreen(params, screen, minWidth, minHeight)
        val added = runCatching { wm.addView(card, params) }.isSuccess
        if (!added) {
            DrawerActions.toast(context, "Could not put the sticky note on screen")
            return
        }
        windowManager = wm
        noteView = card
        layoutParams = params
        lastWidth = params.width
        lastHeight = params.height
        editor.requestFocus()
    }

    private fun moveBy(dx: Int, dy: Int) {
        val view = noteView ?: return
        val params = layoutParams ?: return
        val wm = windowManager ?: return
        val screen = screenSize(view.context, wm)
        val width = currentWidth(view, params)
        val height = currentHeight(view, params)
        params.x = (params.x + dx).coerceIn(0, max(0, screen.x - width))
        params.y = (params.y + dy).coerceIn(0, max(0, screen.y - height))
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun resizeTo(width: Int, height: Int) {
        val view = noteView ?: return
        val params = layoutParams ?: return
        val wm = windowManager ?: return
        val density = view.context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val screen = screenSize(view.context, wm)
        val minWidth = min(dp(MIN_WIDTH_DP), screen.x)
        val minHeight = min(dp(MIN_HEIGHT_DP), screen.y)
        params.width = width.coerceIn(minWidth, max(minWidth, screen.x - params.x))
        params.height = height.coerceIn(minHeight, max(minHeight, screen.y - params.y))
        clampToScreen(params, screen, minWidth, minHeight)
        lastWidth = params.width
        lastHeight = params.height
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun clampToScreen(
        params: WindowManager.LayoutParams,
        screen: Point,
        minWidth: Int,
        minHeight: Int
    ) {
        params.width = params.width.coerceIn(minWidth, max(minWidth, screen.x))
        params.height = params.height.coerceIn(minHeight, max(minHeight, screen.y))
        params.x = params.x.coerceIn(0, max(0, screen.x - params.width))
        params.y = params.y.coerceIn(0, max(0, screen.y - params.height))
    }

    private fun currentWidth(view: View, params: WindowManager.LayoutParams): Int {
        return if (view.width > 0) view.width else params.width
    }

    private fun currentHeight(view: View, params: WindowManager.LayoutParams): Int {
        return if (view.height > 0) view.height else params.height
    }

    private fun fittedSize(saved: Int, fallback: Int, minSize: Int, maxSize: Int): Int {
        val size = if (saved > 0) saved else fallback
        return size.coerceIn(minSize, max(minSize, maxSize))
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
        layoutParams?.let { params ->
            if (params.width > 0) lastWidth = params.width
            if (params.height > 0) lastHeight = params.height
        }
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

    private class ResizeHandle(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF1C1C1E")
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 2f * context.resources.displayMetrics.density
        }

        init {
            contentDescription = "Resize"
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        }

        override fun onDraw(canvas: Canvas) {
            val inset = width * 0.28f
            val endX = width - inset
            val endY = height - inset
            canvas.drawLine(endX - width * 0.38f, endY, endX, endY - height * 0.38f, paint)
            canvas.drawLine(endX - width * 0.22f, endY, endX, endY - height * 0.22f, paint)
        }
    }

    private class NoteCard(
        context: Context,
        private val dismissTarget: View,
        private val resizeTarget: View,
        private val onDragStart: () -> Unit,
        private val onDragBy: (dx: Int, dy: Int) -> Unit,
        private val onResizeStart: () -> Unit,
        private val onResizeTo: (width: Int, height: Int) -> Unit
    ) : FrameLayout(context) {
        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()
        private var downRawX = 0f
        private var downRawY = 0f
        private var lastRawX = 0f
        private var lastRawY = 0f
        private var startWidth = 0
        private var startHeight = 0
        private var tracking = false
        private var dragging = false
        private var resizing = false
        private var ignoreGesture = false
        private val startDrag = Runnable {
            if (!tracking || ignoreGesture || dragging || resizing) return@Runnable
            dragging = true
            parent?.requestDisallowInterceptTouchEvent(true)
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            cancelChildTouches()
            onDragStart()
        }

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val onResize = hits(resizeTarget, ev.rawX, ev.rawY)
                    ignoreGesture = hits(dismissTarget, ev.rawX, ev.rawY)
                    resizing = onResize && !ignoreGesture
                    tracking = !ignoreGesture && !resizing
                    dragging = false
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    lastRawX = ev.rawX
                    lastRawY = ev.rawY
                    startWidth = width
                    startHeight = height
                    removeCallbacks(startDrag)
                    if (resizing) {
                        parent?.requestDisallowInterceptTouchEvent(true)
                        onResizeStart()
                        return true
                    }
                    if (tracking) postDelayed(startDrag, longPressTimeout)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (resizing) {
                        onResizeTo(
                            startWidth + (ev.rawX - downRawX).toInt(),
                            startHeight + (ev.rawY - downRawY).toInt()
                        )
                        lastRawX = ev.rawX
                        lastRawY = ev.rawY
                        return true
                    }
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
                    val wasBusy = dragging || resizing
                    tracking = false
                    dragging = false
                    resizing = false
                    ignoreGesture = false
                    if (wasBusy) return true
                }
            }
            if (dragging || resizing) return true
            return super.dispatchTouchEvent(ev)
        }

        override fun onDetachedFromWindow() {
            removeCallbacks(startDrag)
            super.onDetachedFromWindow()
        }

        private fun movedBeyondSlop(rawX: Float, rawY: Float): Boolean {
            return abs(rawX - downRawX) > touchSlop || abs(rawY - downRawY) > touchSlop
        }

        private fun hits(target: View, rawX: Float, rawY: Float): Boolean {
            val loc = IntArray(2)
            target.getLocationOnScreen(loc)
            return rawX >= loc[0] &&
                rawX < loc[0] + target.width &&
                rawY >= loc[1] &&
                rawY < loc[1] + target.height
        }

        private fun cancelChildTouches() {
            val now = SystemClock.uptimeMillis()
            val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
        }
    }
}
